package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import miningsim.item.BuiltInItemCatalog;
import miningsim.item.ItemId;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class ItemSpawnTest {
    private static ItemId id(String name) { return new ItemId("miningsim:" + name); }
    private static FixedBlockSession session(InventoryCapacity capacity, long allocator) {
        return FixedBlockSession.restore(new World(8, 9, World.Mode.BEDROCK_ENABLED), 1, 4,
                new Inventory(capacity, BuiltInItemCatalog.registry()), allocator);
    }
    @Test void allDefinitionsAndStackSplitting() {
        var s = session(InventoryCapacity.unlimitedCapacity(), 1);
        for (String name : List.of("iron_pickaxe", "iron_shovel", "headlamp", "respirator")) {
            assertEquals(2, s.spawnItem(id(name), 2).added());
        }
        assertEquals(25, s.spawnItem(id("steel_plate"), 25).added());
        assertEquals(23, s.spawnItem(id("wooden_beam"), 23).added());
        var slots = s.inventory().snapshot().slots();
        assertEquals(List.of(20, 5, 10, 10, 3), slots.stream().filter(x -> x.stack() != null).map(x -> x.stack().quantity()).toList());
        assertEquals(2, s.spawnItem(id("steel_plate"), 2).added());
        assertEquals(7, s.inventory().snapshot().slots().get(9).stack().quantity());
        assertEquals(8, slots.stream().filter(x -> x.instance() != null).map(x -> x.instance().instanceId()).distinct().count());
        for (var slot : slots) if (slot.instance() != null)
            assertEquals(slot.instance().definition().initialState(), slot.instance().state());
        assertEquals(0, s.cellularTicks());
    }
    @Test void limitsAndExhaustionDoNotConsumeRejectedIds() {
        var s = session(InventoryCapacity.limited(5_000_000, 20_000_000, 3), 1);
        var result = s.spawnItem(id("iron_pickaxe"), 5);
        assertEquals(2, result.added()); assertEquals(ItemSpawn.Reason.NO_MASS, result.reason());
        var before = s.inventory().snapshot();
        assertEquals(0, s.spawnItem(id("iron_pickaxe"), 1).added());
        assertEquals(before, s.inventory().snapshot()); assertEquals(3, s.itemAllocatorState());
        var exhausted = session(InventoryCapacity.unlimitedCapacity(), Long.MAX_VALUE);
        var last = exhausted.spawnItem(id("headlamp"), 2);
        assertEquals(1, last.added()); assertEquals(ItemSpawn.Reason.ID_EXHAUSTED, last.reason());
        assertEquals(0, exhausted.itemAllocatorState());
        assertEquals(ItemSpawn.Reason.UNKNOWN_ITEM, exhausted.spawnItem(id("unknown"), 1).reason());
        assertEquals(ItemSpawn.Reason.INVALID_REQUEST, exhausted.spawnItem(id("headlamp"), 1001).reason());
    }
    @Test void independentCapacityReasons() {
        var volume = session(InventoryCapacity.limited(100_000_000, 3_000_000, 10), 1);
        assertEquals(ItemSpawn.Reason.NO_VOLUME, volume.spawnItem(id("iron_pickaxe"), 2).reason());
        var slots = session(InventoryCapacity.limited(100_000_000, 100_000_000, 1), 1);
        assertEquals(ItemSpawn.Reason.NO_SLOTS, slots.spawnItem(id("iron_pickaxe"), 2).reason());
        var stacks = session(InventoryCapacity.limited(1_000_000_000, 1_000_000_000, 1), 1);
        var result=stacks.spawnItem(id("steel_plate"), 25);
        assertEquals(20,result.added()); assertEquals(ItemSpawn.Reason.NO_SLOTS,result.reason());
        assertEquals(1,stacks.itemAllocatorState());
        assertEquals(ItemSpawn.Reason.INVALID_REQUEST,stacks.spawnItem(id("steel_plate"),0).reason());
        assertEquals(ItemSpawn.Reason.INVALID_REQUEST,stacks.spawnItem(id("steel_plate"),Integer.MAX_VALUE).reason());
    }
    @Test void spawnedItemsRoundTripAlongsideOreAndContinueIds() throws Exception {
        var s=session(InventoryCapacity.unlimitedCapacity(), 1);
        for(var definition:BuiltInItemCatalog.registry().definitions().values())
            assertEquals(2,s.spawnItem(definition.id(),2).added());
        s.spawnItem(id("steel_plate"), 23);
        s.inventory().removeInstance(0);
        var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,1200),new OreComposition.Component(OreId.COPPER,3400));
        s.inventory().addBulk(Material.GRANITE_GRIT,ore,2);
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out);
        var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
        assertEquals(s.inventory().snapshot(),loaded.inventory().snapshot());
        long next=s.itemAllocatorState(); assertEquals(next,loaded.itemAllocatorState());
        assertEquals(1,loaded.spawnItem(id("headlamp"),1).added());
        assertEquals(next+1,loaded.itemAllocatorState());
        assertTrue(loaded.inventory().snapshot().slots().stream().anyMatch(x -> x.instance()!=null && x.instance().instanceId()==next));
    }
    @Test void unlimitedAccountingStillRejectsOverflowWithoutMutation() {
        var d=new miningsim.item.ItemDefinition(id("enormous"), "Enormous", miningsim.item.ItemCategory.PLACEABLE,
                Long.MAX_VALUE,Long.MAX_VALUE,miningsim.item.StoragePolicy.STACKABLE,2,
                java.util.OptionalInt.empty(),java.util.OptionalLong.empty());
        var inventory=new Inventory(InventoryCapacity.unlimitedCapacity(),new miningsim.item.ItemRegistry(List.of(d)));
        var s=FixedBlockSession.restore(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4,inventory,1);
        var r=s.spawnItem(d.id(),2); assertEquals(1,r.added()); assertEquals(ItemSpawn.Reason.OVERFLOW,r.reason());
        var before=inventory.snapshot(); assertEquals(ItemSpawn.Reason.OVERFLOW,s.spawnItem(d.id(),1).reason());
        assertEquals(before,inventory.snapshot()); assertEquals(1,s.itemAllocatorState());
    }
}
