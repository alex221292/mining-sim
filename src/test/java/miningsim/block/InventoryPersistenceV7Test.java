package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import miningsim.item.*;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class InventoryPersistenceV7Test {
    @Test void sparseSlotsCapacityAllocatorAndBulkRoundTrip() throws Exception {
        var stack = new ItemDefinition(new ItemId("test:stack"), "stack", ItemCategory.TOOL, 100, 200,
                StoragePolicy.STACKABLE, 10, OptionalInt.empty(), OptionalLong.empty());
        var lamp = new ItemDefinition(new ItemId("test:lamp"), "lamp", ItemCategory.TOOL, 500, 600,
                StoragePolicy.INDIVIDUAL, 1, OptionalInt.of(10), OptionalLong.of(20));
        var registry = new ItemRegistry(List.of(stack, lamp));
        var cap = InventoryCapacity.limited(20_000_000, 20_000_000, 10);
        var empty = new Inventory(cap, registry);
        empty.addBulk(Material.GRANITE_GRIT, OreComposition.EMPTY, 2);
        var item = new ItemInstance(registry, 1, lamp.id(), new ItemState(List.of(new DurabilityState(3),new ChargeState(7))));
        var slots = List.of(new Inventory.Slot(2, new ItemStack(registry,stack.id(),2),null),
                new Inventory.Slot(4, new ItemStack(registry,stack.id(),3),null), new Inventory.Slot(5,null,item));
        var inv = Inventory.restore(cap, registry, empty.snapshot().bulk(), slots);
        var session = FixedBlockSession.restore(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inv,9);
        var out = new ByteArrayOutputStream(); FixedSessionIO.write(session,out);
        var loaded = FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray()),registry).fixed();
        assertEquals(inv.snapshot(),loaded.inventory().snapshot());
        assertEquals(9,loaded.allocateItemId());
    }
    @Test void sessionRequiresIssuedIdAndDoesNotReuseAllocator() {
        var lamp = new ItemDefinition(new ItemId("test:lamp"), "lamp", ItemCategory.TOOL, 500, 600,
                StoragePolicy.INDIVIDUAL, 1, OptionalInt.of(10), OptionalLong.empty());
        var registry = new ItemRegistry(List.of(lamp));
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
        var session = new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inv);
        var item = new ItemInstance(registry,1,lamp.id(),lamp.initialState());
        assertEquals(Inventory.Status.INVALID_REQUEST, inv.addInstance(item).status());
        assertEquals(1,session.allocateItemId());
        assertEquals(Inventory.Status.SUCCESS,inv.addInstance(item).status());
        assertEquals(Inventory.Status.ID_CONFLICT,inv.addInstance(item).status());
        inv.removeInstance(0);
        assertEquals(2,session.allocateItemId());
        assertThrows(IllegalStateException.class, () -> new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inv));
        var unbound = new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
        assertThrows(IllegalArgumentException.class, () -> new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,3,unbound));
        assertNotNull(new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,unbound));
    }
    @Test void invalidCapacityAndAllocatorWithValidChecksumAreRejected() throws Exception {
        var session = new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4);
        var output = new ByteArrayOutputStream(); FixedSessionIO.write(session,output);
        byte[] original = output.toByteArray();
        // Header, 72 world cells, and three empty ore sections precede capacity.
        int capacityOffset = 36 + 72 + 12;
        for (int kind=0; kind<3; kind++) {
            byte[] bytes = original.clone();
            if (kind==0) bytes[capacityOffset]=2;
            if (kind==1) ByteBuffer.wrap(bytes).putLong(capacityOffset+1,-1);
            if (kind==2) ByteBuffer.wrap(bytes).putLong(capacityOffset+21+4,-1);
            var crc=new CRC32(); crc.update(bytes,0,bytes.length-4);
            ByteBuffer.wrap(bytes).putInt(bytes.length-4,(int)crc.getValue());
            assertThrows(IOException.class, () -> FixedSessionIO.read(new ByteArrayInputStream(bytes)));
        }
        var badVersion=original.clone(); ByteBuffer.wrap(badVersion).putInt(4,99);
        assertThrows(IOException.class, () -> FixedSessionIO.read(new ByteArrayInputStream(badVersion)));
        assertEquals(0,session.inventory().count());
    }
    @Test void malformedItemRecordsWithValidChecksumAreRejected() throws Exception {
        var def = new ItemDefinition(new ItemId("test:stack"), "stack", ItemCategory.TOOL, 100, 200,
                StoragePolicy.STACKABLE, 10, OptionalInt.empty(), OptionalLong.empty());
        var registry = new ItemRegistry(List.of(def));
        var inv = new Inventory(InventoryCapacity.limited(10000,10000,8),registry);
        inv.addStack(def,2);
        var session = new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inv);
        var out = new ByteArrayOutputStream(); FixedSessionIO.write(session,out);
        var original=out.toByteArray();
        // Empty 8x9 world, no blocks, no bulk: slot starts after fixed header and allocator.
        int slot=36+72+12+21+4+8+4;
        for(int variant=0;variant<5;variant++) {
            byte[] data=original.clone();
            if(variant==0) ByteBuffer.wrap(data).putInt(slot,-1);
            if(variant==1) ByteBuffer.wrap(data).putInt(slot,8);
            if(variant==2) data[slot+4]=3;
            if(variant==3) data[slot+7]='x';
            if(variant==4) ByteBuffer.wrap(data).putInt(slot+7+"test:stack".length(),11);
            var crc=new CRC32(); crc.update(data,0,data.length-4);
            ByteBuffer.wrap(data).putInt(data.length-4,(int)crc.getValue());
            assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(data),registry),"variant "+variant);
        }
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(original)));
        assertEquals(2,session.inventory().snapshot().slots().getFirst().stack().quantity());
    }
    @Test void duplicateInstancesAndInvalidComponentAreRejected() throws Exception {
        var def = new ItemDefinition(new ItemId("test:lamp"), "lamp", ItemCategory.TOOL, 100, 200,
                StoragePolicy.INDIVIDUAL, 1, OptionalInt.of(10), OptionalLong.empty());
        var registry = new ItemRegistry(List.of(def));
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
        var session = new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inv);
        for(int i=0;i<2;i++) {
            long id=session.allocateItemId();
            assertEquals(Inventory.Status.SUCCESS,inv.addInstance(new ItemInstance(registry,id,def.id(),def.initialState())).status());
        }
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(session,out);
        byte[] original=out.toByteArray();
        int first=36+72+12+21+4+8+4;
        int record=4+1+2+"test:lamp".length()+8+1+1+4;
        int second=first+record;
        int idOffset=4+1+2+"test:lamp".length();
        for(int variant=0;variant<4;variant++) {
            byte[] data=original.clone();
            if(variant==0) ByteBuffer.wrap(data).putInt(second,0);
            if(variant==1) ByteBuffer.wrap(data).putLong(second+idOffset,1);
            if(variant==2) data[first+idOffset+8+1]=99;
            if(variant==3) ByteBuffer.wrap(data).putInt(first+idOffset+8+2,11);
            var crc=new CRC32(); crc.update(data,0,data.length-4);
            ByteBuffer.wrap(data).putInt(data.length-4,(int)crc.getValue());
            assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(data),registry),"variant "+variant);
        }
        assertEquals(2,session.inventory().snapshot().slots().size());
    }
}
