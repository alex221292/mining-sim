package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.zip.CRC32;
import miningsim.item.*;
import miningsim.persistence.FixedSessionIO;
import miningsim.player.PlayerSnapshot;
import miningsim.resource.*;
import miningsim.world.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerPersistenceV9Test {
    private static byte[] save(FixedBlockSession s) throws IOException {
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); return out.toByteArray();
    }
    private static void crc(byte[] data) {
        var crc=new CRC32(); crc.update(data,0,data.length-4); ByteBuffer.wrap(data).putInt(data.length-4,(int)crc.getValue());
    }
    @Test void playerAndInventoriesRoundTripWithoutTick() throws Exception {
        var lamp=new ItemDefinition(new ItemId("test:lamp"),"lamp",ItemCategory.TOOL,500,600,StoragePolicy.INDIVIDUAL,1,OptionalInt.of(10),OptionalLong.of(20));
        var registry=new ItemRegistry(List.of(lamp));
        for(int size:new int[]{4,8}) for(var mode:FixedBlockSession.GameMode.values()) for(var life:new PlayerSnapshot.Lifecycle[]{PlayerSnapshot.Lifecycle.ACTIVE,PlayerSnapshot.Lifecycle.BURIED}) {
            var world=new World(64,65,World.Mode.BEDROCK_ENABLED);
            world.set(30,25,Material.WATER); world.set(31,25,Material.SAND);
            var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,1234));
            world.set(5,5,Material.GRANITE_GRIT); world.setGritOre(5,5,ore);
            var sandbox=new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
            var session=new FixedBlockSession(world,1,size,sandbox);
            assertEquals(Inventory.Status.SUCCESS,sandbox.addBulk(Material.GRANITE_GRIT,ore,1).status());
            long first=session.allocateItemId(),second=session.allocateItemId();
            assertEquals(Inventory.Status.SUCCESS,sandbox.addInstance(new ItemInstance(registry,first,lamp.id(),lamp.initialState())).status());
            var playerInv=new Inventory(FixedBlockSession.PLAYER_CAPACITY,registry);
            assertEquals(Inventory.Status.SUCCESS,playerInv.addBulk(Material.GRANITE_GRIT,ore,2).status());
            assertEquals(Inventory.Status.SUCCESS,playerInv.addInstance(new ItemInstance(registry,second,lamp.id(),new ItemState(List.of(new DurabilityState(3),new ChargeState(7))))).status());
            var player=new PlayerSnapshot(32,32,PlayerSnapshot.Facing.LEFT,PlayerSnapshot.Posture.CROUCHING,life,1.25,-2.5,false,false,PlayerSnapshot.LocomotionMode.SWIMMING);
            session.restorePlayer(player,playerInv,mode);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(save(session)),registry).fixed();
            assertEquals(0,session.cellularTicks()); assertEquals(0,loaded.cellularTicks());
            assertEquals(mode,loaded.gameMode()); assertEquals(player.x(),loaded.player().x()); assertEquals(player.y(),loaded.player().y());
            assertEquals(player.facing(),loaded.player().facing()); assertEquals(player.posture(),loaded.player().posture());
            assertEquals(life,loaded.player().lifecycle()); assertEquals(player.velocityX(),loaded.player().velocityX());
            assertEquals(player.velocityY(),loaded.player().velocityY()); assertEquals(player.locomotionMode(),loaded.player().locomotionMode());
            assertTrue(loaded.player().overlap()); assertEquals(Material.SAND,loaded.world().get(31,25));
            assertEquals(ore,loaded.world().gritOre(5,5)); assertEquals(sandbox.snapshot(),loaded.inventory().snapshot());
            assertEquals(playerInv.snapshot(),loaded.playerInventory().snapshot()); assertEquals(3,loaded.allocateItemId());
            if(life==PlayerSnapshot.Lifecycle.BURIED) { loaded.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,loaded.player().lifecycle()); }
        }
    }
    @Test void invalidPlayerRecordsAreRejected() throws Exception {
        var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(32,32));
        s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        byte[] source=save(s);
        // Empty sandbox and absent geology: the player section follows the fixed sections.
        int section=36+64*65+12+21+4+8+4+4;
        for(int variant=0;variant<10;variant++) {
            byte[] data=source.clone(); var b=ByteBuffer.wrap(data);
            switch(variant) {
                case 0 -> data[section]=2;
                case 1 -> data[section+1]=0;
                case 2 -> b.putDouble(section+2,Double.NaN);
                case 3 -> b.putDouble(section+2,1);
                case 4 -> data[section+18]=5;
                case 5 -> data[section+19]=5;
                case 6 -> b.putDouble(section+20,Double.POSITIVE_INFINITY);
                case 7 -> data[section+36]=2;
                case 8 -> data[section+37]=5;
                case 9 -> b.putLong(section+39,-1);
            }
            crc(data); assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(data)),"variant "+variant);
        }
        assertEquals(0,s.cellularTicks()); assertNotNull(s.player());
    }
    @Test void swimmingHysteresisAndNoHeldInputOnRestore() throws Exception {
        var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4);
        for(int y=27;y<32;y++) for(int x=29;x<35;x++) s.world().set(x,y,Material.WATER);
        var p=new PlayerSnapshot(32,32,PlayerSnapshot.Facing.RIGHT,PlayerSnapshot.Posture.CROUCHING,
                PlayerSnapshot.Lifecycle.ACTIVE,0,0,false,false,PlayerSnapshot.LocomotionMode.SWIMMING);
        s.restorePlayer(p,new Inventory(FixedBlockSession.PLAYER_CAPACITY,s.inventory().registry()),FixedBlockSession.GameMode.PLAYER);
        s.playerInput(false,true,false); s.playerCollectPress(30,27); s.playerDumpPress(30,27,Material.SAND); s.playerMiningPress(30,27);
        var loaded=FixedSessionIO.read(new ByteArrayInputStream(save(s))).fixed();
        assertEquals(0,loaded.playerDirectionX()); assertEquals(0,loaded.playerDirectionY());
        assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,miningsim.player.PlayerMovement.tick(loaded.world(),loaded.player(),0,false,false,true).locomotionMode());
        assertEquals(0,loaded.cellularTicks());
    }
    @Test void playerCapacityMustMatchContractWhileSandboxCapacityRemainsFlexible(@TempDir java.nio.file.Path dir) throws Exception {
        for(var sandboxCapacity:List.of(InventoryCapacity.unlimitedCapacity(),InventoryCapacity.limited(8_000_000,9_000_000,3))) {
            var sandbox=new Inventory(sandboxCapacity,BuiltInItemCatalog.registry());
            var active=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,sandbox);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,active.spawnPlayer(32,32));
            active.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,1);
            byte[] good=save(active);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(good)).fixed();
            assertEquals(sandboxCapacity,loaded.inventory().capacity());
            assertEquals(FixedBlockSession.PLAYER_CAPACITY,loaded.playerInventory().capacity());
            assertEquals(active.playerInventory().snapshot(),loaded.playerInventory().snapshot());
            var beforePlayer=active.player(); var beforeInventory=active.playerInventory().snapshot();
            long revision=active.world().mutationRevision(),ticks=active.cellularTicks();
            // Empty sandbox and absent geology: v9 player capacity begins after the fixed player fields.
            int capacity=36+64*65+12+21+4+8+4+4+38;
            for(int variant=0;variant<4;variant++) {
                byte[] bad=good.clone(); var data=ByteBuffer.wrap(bad);
                switch(variant) {
                    case 0 -> { data.put(capacity,(byte)0); data.putLong(capacity+1,0); data.putLong(capacity+9,0); data.putInt(capacity+17,0); }
                    case 1 -> data.putLong(capacity+1,FixedBlockSession.PLAYER_CAPACITY.massMg()+1);
                    case 2 -> data.putLong(capacity+9,FixedBlockSession.PLAYER_CAPACITY.volumeMm3()+1);
                    case 3 -> data.putInt(capacity+17,FixedBlockSession.PLAYER_CAPACITY.itemSlots()+1);
                }
                crc(bad);
                var path=dir.resolve("invalid-"+variant+".msim"); java.nio.file.Files.write(path,bad);
                var error=assertThrows(IOException.class,()->FixedSessionIO.read(path));
                assertTrue(error.getMessage().contains("capacity"),error.getMessage());
                assertArrayEquals(bad,java.nio.file.Files.readAllBytes(path));
                assertEquals(beforePlayer,active.player()); assertEquals(beforeInventory,active.playerInventory().snapshot());
                assertEquals(sandboxCapacity,active.inventory().capacity());
                assertEquals(revision,active.world().mutationRevision()); assertEquals(ticks,active.cellularTicks());
            }
        }
    }
    @Test void crossInventoryDuplicateAndAllocatorAreRejected() throws Exception {
        var lamp=new ItemDefinition(new ItemId("test:lamp"),"lamp",ItemCategory.TOOL,500,600,StoragePolicy.INDIVIDUAL,1,OptionalInt.empty(),OptionalLong.empty());
        var registry=new ItemRegistry(List.of(lamp));
        var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,new Inventory(InventoryCapacity.unlimitedCapacity(),registry));
        s.restorePlayer(miningsim.player.PlayerSnapshot.standing(32,32),new Inventory(FixedBlockSession.PLAYER_CAPACITY,registry),FixedBlockSession.GameMode.SANDBOX);
        assertEquals(Inventory.Status.SUCCESS,s.inventory().addInstance(new ItemInstance(registry,s.allocateItemId(),lamp.id(),lamp.initialState())).status());
        assertEquals(Inventory.Status.SUCCESS,s.playerInventory().addInstance(new ItemInstance(registry,s.allocateItemId(),lamp.id(),lamp.initialState())).status());
        byte[] source=save(s); byte[] marker="test:lamp".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var offsets=new java.util.ArrayList<Integer>();
        for(int i=0;i<source.length-marker.length;i++) if(java.util.Arrays.equals(source,i,i+marker.length,marker,0,marker.length)) offsets.add(i);
        assertEquals(2,offsets.size());
        byte[] duplicate=source.clone(); ByteBuffer.wrap(duplicate).putLong(offsets.get(1)+marker.length,1); crc(duplicate);
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(duplicate),registry));
        byte[] allocator=source.clone(); ByteBuffer.wrap(allocator).putLong(36+64*65+12+21+4,2); crc(allocator);
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(allocator),registry));
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(source),new ItemRegistry(List.of())));
    }
    @Test void crushedDoesNotReplaceFileOrApplyQueuedCommands(@TempDir java.nio.file.Path dir) throws Exception {
        var s=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),1,4);
        s.spawnPlayer(26,33); s.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,1);
        assertTrue(s.blocks().place(24,32,false));
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
        var p=s.player(); var inv=s.playerInventory().snapshot(); long ticks=s.cellularTicks();
        var path=dir.resolve("existing.msim"); byte[] old={1,2,3}; java.nio.file.Files.write(path,old);
        assertThrows(IOException.class,()->FixedSessionIO.write(s,path));
        assertArrayEquals(old,java.nio.file.Files.readAllBytes(path));
        s.enqueue(()->s.playerInventory().clearBulk());
        assertThrows(IOException.class,()->FixedSessionIO.capture(s));
        assertEquals(inv,s.playerInventory().snapshot()); assertEquals(p,s.player()); assertEquals(ticks,s.cellularTicks());
    }
}
