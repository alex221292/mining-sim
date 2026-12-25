package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.util.List;
import miningsim.item.*;
import miningsim.persistence.FixedSessionIO;
import miningsim.player.PlayerSnapshot;
import miningsim.player.ProceduralPlayerSpawn;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class StarterToolUseTest {
    private static FixedBlockSession session(int size) { return new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,size); }
    private static long id(FixedBlockSession s, int slot) { return s.playerInventory().view().slots().get(slot).instance().instanceId(); }
    private static void ticks(FixedBlockSession s, int n) { for(int i=0;i<n;i++) s.tick(); }
    @Test void starterOwnershipAndPersistence() throws Exception {
        for(int size:new int[]{4,8}) {
            var s=session(size); assertEquals(FixedBlockSession.PlayerSpawnResult.INVALID_POSITION,s.spawnPlayer(0,0));
            assertEquals(1,s.itemAllocatorState()); assertNull(s.player());
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
            var p=s.playerInventory(); var before=p.snapshot();
            assertEquals(2,p.usage().occupiedSlots()); assertEquals(4_300_000,p.usage().totalMassMg());
            assertEquals(7_000_000,p.usage().totalVolumeMm3()); assertNotEquals(id(s,0),id(s,1));
            for(var slot:p.view().slots()) assertEquals(slot.instance().definition().initialState(),slot.instance().state());
            assertEquals(0,s.activeToolId()); assertEquals(3,s.itemAllocatorState());
            assertEquals(FixedBlockSession.PlayerSpawnResult.ALREADY_PRESENT,s.spawnPlayer(20,64));
            s.setGameMode(FixedBlockSession.GameMode.PLAYER); s.setGameMode(FixedBlockSession.GameMode.SANDBOX);
            assertEquals(before,p.snapshot());
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
            assertEquals(before,loaded.playerInventory().snapshot()); assertEquals(0,loaded.activeToolId());
            assertEquals(s.itemAllocatorState(),loaded.itemAllocatorState());
        }
    }
    @Test void proceduralAndOldPlayerDoNotDuplicate() throws Exception {
        var s=session(4); assertTrue(ProceduralPlayerSpawn.spawn(s)); assertEquals(2,s.playerInventory().usage().occupiedSlots());
        var old=session(4); var empty=new Inventory(FixedBlockSession.PLAYER_CAPACITY,old.inventory().registry());
        old.restorePlayer(PlayerSnapshot.standing(18,64),empty,FixedBlockSession.GameMode.PLAYER);
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(old,out);
        var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
        assertTrue(loaded.playerInventory().isEmpty()); assertEquals(1,loaded.itemAllocatorState());
    }
    @Test void failedSpawnDoesNotCommitIdsOrOwnership() {
        var pick=BuiltInItemCatalog.registry().require(new ItemId("miningsim:iron_pickaxe"));
        var shovel=BuiltInItemCatalog.registry().require(new ItemId("miningsim:iron_shovel"));
        var huge=new ItemDefinition(shovel.id(),shovel.displayName(),shovel.category(),shovel.baseMassMilligrams(),50_000_000,shovel.storagePolicy(),1,shovel.maxDurability(),shovel.maxChargeMillijoules());
        var heavy=new ItemDefinition(shovel.id(),shovel.displayName(),shovel.category(),50_000_000,shovel.volumeMm3(),shovel.storagePolicy(),1,shovel.maxDurability(),shovel.maxChargeMillijoules());
        for(var registry:List.of(new ItemRegistry(List.of(pick)),new ItemRegistry(List.of(pick,huge)),new ItemRegistry(List.of(pick,heavy)),BuiltInItemCatalog.registry())) {
            var inv=new Inventory(InventoryCapacity.unlimitedCapacity(),registry);
            long state=registry==BuiltInItemCatalog.registry()?Long.MAX_VALUE:1;
            var s=FixedBlockSession.restore(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,inv,state);
            assertEquals(FixedBlockSession.PlayerSpawnResult.STARTER_TOOLS_UNAVAILABLE,s.spawnPlayer(18,64));
            assertNull(s.player()); assertNull(s.playerInventory()); assertEquals(state,s.itemAllocatorState()); assertTrue(inv.isEmpty());
            long recovered=s.allocateItemId(); assertEquals(state,recovered);
            assertEquals(Inventory.Status.SUCCESS,inv.addInstance(new ItemInstance(registry,recovered,pick.id(),pick.initialState())).status());
        }
        var existing=session(4);
        assertEquals(1,existing.spawnItem(new ItemId("miningsim:headlamp"),1).added());
        long sandbox=existing.inventory().view().slots().getFirst().instance().instanceId();
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,existing.spawnPlayer(18,64));
        assertNotEquals(sandbox,id(existing,0)); assertNotEquals(sandbox,id(existing,1));
        var exhausted=FixedBlockSession.restore(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,new Inventory(InventoryCapacity.unlimitedCapacity(),BuiltInItemCatalog.registry()),0);
        assertEquals(FixedBlockSession.PlayerSpawnResult.STARTER_TOOLS_UNAVAILABLE,exhausted.spawnPlayer(18,64));
        assertEquals(0,exhausted.itemAllocatorState()); assertNull(exhausted.player());
        var lastTwo=FixedBlockSession.restore(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,new Inventory(InventoryCapacity.unlimitedCapacity(),BuiltInItemCatalog.registry()),Long.MAX_VALUE-1);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,lastTwo.spawnPlayer(18,64));
        assertEquals(Long.MAX_VALUE-1,id(lastTwo,0)); assertEquals(Long.MAX_VALUE,id(lastTwo,1)); assertEquals(0,lastTwo.itemAllocatorState());
    }
    @Test void removalOfActiveItemCancelsHeldMining() {
        var s=session(4); assertTrue(s.blocks().place(24,60,false));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
        long pick=id(s,0); assertTrue(s.equipTool(s.playerInventory(),pick));
        s.setGameMode(FixedBlockSession.GameMode.PLAYER); var block=s.blocks().blockAt(24,60);
        s.playerMiningPress(25,62); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
        assertEquals(Inventory.Status.SUCCESS,s.playerInventory().removeInstance(0).status());
        assertEquals(0,s.activeToolId()); assertTrue(s.pickaxeRequired()); s.tick();
        assertEquals(2,s.mining().accumulatedWork(block.id()));
    }
    @Test void replacingWithSameKindStillRequiresNewPress() {
        var s=session(4); assertTrue(s.blocks().place(24,60,false));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
        long first=id(s,0); assertEquals(1,s.spawnPlayerItem(s.playerInventory(),new ItemId("miningsim:iron_pickaxe"),1).added());
        long second=id(s,2); assertTrue(s.equipTool(s.playerInventory(),first));
        s.setGameMode(FixedBlockSession.GameMode.PLAYER); var block=s.blocks().blockAt(24,60);
        s.playerMiningPress(25,62); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
        assertTrue(s.equipTool(s.playerInventory(),second)); ticks(s,3); assertEquals(2,s.mining().accumulatedWork(block.id()));
        s.playerMiningPress(25,62); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
        s.playerMiningRelease(); s.playerMiningPress(25,62); s.tick(); assertEquals(4,s.mining().accumulatedWork(block.id()));
    }
    @Test void removingShovelCancelsCollectionWithoutConsumingMaterial() {
        var s=session(4); assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
        long shovel=id(s,1); assertTrue(s.equipTool(s.playerInventory(),shovel)); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.world().set(24,60,Material.SOIL); for(int x=23;x<=25;x++) s.world().set(x,61,Material.WOOD);
        s.playerCollectPress(24,60); ticks(s,3);
        assertEquals(Inventory.Status.SUCCESS,s.playerInventory().removeInstance(1).status());
        assertEquals(0,s.activeToolId()); assertTrue(s.shovelRequired()); ticks(s,6);
        assertEquals(0,s.playerInventory().count()); assertEquals(Material.SOIL,s.world().get(24,60));
    }
    @Test void unrelatedToolIsNotSuitableAndProceduralFailureIsExplicit() {
        var catalog=BuiltInItemCatalog.registry();
        var other=new ItemDefinition(new ItemId("test:tool"),"Other tool",ItemCategory.TOOL,1,1,StoragePolicy.INDIVIDUAL,1,java.util.OptionalInt.empty(),java.util.OptionalLong.empty());
        var registry=new ItemRegistry(List.of(catalog.require(new ItemId("miningsim:iron_pickaxe")),catalog.require(new ItemId("miningsim:iron_shovel")),other));
        var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,new Inventory(InventoryCapacity.unlimitedCapacity(),registry));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
        assertEquals(1,s.spawnPlayerItem(s.playerInventory(),other.id(),1).added());
        assertTrue(s.equipTool(s.playerInventory(),id(s,2))); assertFalse(s.hasPickaxe()); assertFalse(s.hasShovel());
        var missing=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4,new Inventory(InventoryCapacity.unlimitedCapacity(),new ItemRegistry(List.of())));
        assertEquals(FixedBlockSession.PlayerSpawnResult.STARTER_TOOLS_UNAVAILABLE,ProceduralPlayerSpawn.attempt(missing));
        assertNull(missing.player()); assertEquals(1,missing.itemAllocatorState());
    }
    @Test void toolGatesAndChangesCancelUntilRelease() {
        for(int size:new int[]{4,8}) {
            var s=session(size); assertTrue(s.blocks().place(24,64-size,false));
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
            long pick=id(s,0), shovel=id(s,1); var before=s.playerInventory().snapshot();
            s.setGameMode(FixedBlockSession.GameMode.PLAYER); var block=s.blocks().blockAt(24,64-size);
            s.playerMiningPress(25,64-size+2); assertTrue(s.pickaxeRequired()); s.tick(); assertEquals(0,s.mining().accumulatedWork(block.id()));
            s.playerMiningRelease(); assertTrue(s.equipTool(s.playerInventory(),shovel));
            s.playerMiningPress(25,64-size+2); assertTrue(s.pickaxeRequired()); s.tick(); assertEquals(0,s.mining().accumulatedWork(block.id()));
            assertTrue(s.equipTool(s.playerInventory(),pick)); s.playerMiningPress(25,64-size+2); s.tick(); assertEquals(0,s.mining().accumulatedWork(block.id()));
            s.playerMiningRelease(); s.playerMiningPress(25,64-size+2); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
            assertTrue(s.equipTool(s.playerInventory(),shovel)); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
            assertTrue(s.equipTool(s.playerInventory(),pick)); s.tick(); assertEquals(2,s.mining().accumulatedWork(block.id()));
            s.playerMiningRelease(); s.playerMiningPress(25,64-size+2); s.tick(); assertEquals(4,s.mining().accumulatedWork(block.id()));
            s.playerMiningRelease(); s.world().set(22,60,Material.SOIL);
            for(int x=21;x<=23;x++) s.world().set(x,61,Material.WOOD);
            s.playerCollectPress(22,60); assertTrue(s.shovelRequired()); ticks(s,6); assertEquals(0,s.playerInventory().count());
            assertTrue(s.equipTool(s.playerInventory(),shovel)); ticks(s,6); assertEquals(0,s.playerInventory().count());
            s.playerCollectRelease(); s.playerCollectPress(22,60); ticks(s,3);
            assertTrue(s.unequipTool(s.playerInventory(),shovel)); assertTrue(s.equipTool(s.playerInventory(),shovel)); ticks(s,6); assertEquals(0,s.playerInventory().count());
            s.playerCollectRelease(); s.playerCollectPress(22,60); ticks(s,6); assertEquals(1,s.playerInventory().count());
            assertEquals(before.slots(),s.playerInventory().snapshot().slots());
        }
    }
}
