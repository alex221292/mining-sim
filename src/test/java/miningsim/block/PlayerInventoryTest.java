package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.item.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerInventoryTest {
    private FixedBlockSession session() { return new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,4); }
    @Test void catalogTargetUsesSharedAllocatorAndRejectsRetiredInventory() {
        var s=session(); s.spawnPlayer(20,30); var p=s.playerInventory();
        var id=new ItemId("miningsim:headlamp");
        var result=s.spawnPlayerItem(p,id,100);
        assertEquals(18,result.added()); assertEquals(ItemSpawn.Reason.NO_SLOTS,result.reason());
        assertTrue(s.inventory().isEmpty()); assertEquals(21,s.itemAllocatorState());
        assertTrue(s.removePlayer(s.playerRemovalConsent())); s.spawnPlayer(20,30);
        long allocator=s.itemAllocatorState();
        assertEquals(ItemSpawn.Reason.STALE_TARGET,s.spawnPlayerItem(p,id,1).reason());
        assertEquals(allocator,s.itemAllocatorState()); assertEquals(2,s.playerInventory().usage().occupiedSlots()); assertTrue(s.inventory().isEmpty());
        assertEquals(1,s.spawnItem(id,1).added());
        assertEquals(1,s.spawnPlayerItem(s.playerInventory(),id,1).added());
        assertNotEquals(s.inventory().view().slots().getFirst().instance().instanceId(),s.playerInventory().view().slots().getLast().instance().instanceId());
    }
    @Test void spawnAndRemovalLifecycle() {
        var s=session();
        assertEquals(FixedBlockSession.PlayerSpawnResult.INVALID_POSITION,s.spawnPlayer(0,0));
        assertNull(s.playerInventory());
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(20,30));
        var p=s.playerInventory();
        assertEquals(FixedBlockSession.PLAYER_CAPACITY,p.capacity());
        assertEquals(2,p.usage().occupiedSlots());
        assertSame(s.inventory().registry(),p.registry());
        assertNotSame(s.inventory(),p);
        var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,42));
        assertEquals(Inventory.Status.SUCCESS,p.addBulk(Material.GRANITE_GRIT,ore,2).status());
        assertEquals(2,p.count(Material.GRANITE_GRIT,ore));
        assertEquals(2,p.usage().occupiedSlots());
        var stale=s.playerRemovalConsent();
        p.addBulk(Material.SAND,OreComposition.EMPTY,1);
        assertFalse(s.removePlayer(stale));
        s.removePlayer(); assertNotNull(s.player());
        assertTrue(s.removePlayer(s.playerRemovalConsent()));
        assertNull(s.playerInventory());
        assertEquals(Inventory.Status.INVALID_REQUEST,p.addBulk(Material.SAND,OreComposition.EMPTY,1).status());
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(20,30));
        assertEquals(2,s.playerInventory().usage().occupiedSlots());
    }
    @Test void instanceOwnershipIsSharedAndAtomic() {
        var s=session(); s.spawnPlayer(20,30);
        var a=s.inventory(); var b=s.playerInventory();
        var def=a.registry().require(new ItemId("miningsim:iron_pickaxe"));
        var first=new ItemInstance(a.registry(),s.allocateItemId(),def.id(),def.initialState());
        var second=new ItemInstance(a.registry(),s.allocateItemId(),def.id(),def.initialState());
        assertEquals(Inventory.Status.SUCCESS,a.addInstance(first).status());
        var beforeA=a.snapshot(); var beforeB=b.snapshot(); long allocator=s.itemAllocatorState();
        assertEquals(Inventory.Status.ID_CONFLICT,b.addInstance(first).status());
        assertEquals(beforeA,a.snapshot()); assertEquals(beforeB,b.snapshot()); assertEquals(allocator,s.itemAllocatorState());
        assertEquals(Inventory.Status.SUCCESS,b.addInstance(second).status());
        assertEquals(Inventory.Status.ID_CONFLICT,a.addInstance(second).status());
        assertEquals(Inventory.Status.SUCCESS,a.removeInstance(0).status());
        assertEquals(Inventory.Status.SUCCESS,b.addInstance(first).status());
        assertEquals(Inventory.Status.ID_CONFLICT,b.addInstance(first).status());
    }
    @Test void massVolumeAndSlotsShareBudgets() {
        var s=session(); s.spawnPlayer(20,30); var p=s.playerInventory();
        var plate=p.registry().require(new ItemId("miningsim:steel_plate"));
        assertEquals(Inventory.Status.SUCCESS,p.addStack(plate,2).status());
        assertEquals(12_150_000,p.usage().totalMassMg());
        assertEquals(8_000_000,p.usage().totalVolumeMm3());
        assertEquals(3,p.usage().occupiedSlots());
        assertEquals(Inventory.Status.PARTIAL,p.addBulk(Material.SAND,OreComposition.EMPTY,100).status());
        assertTrue(p.usage().totalMassMg()<=50_000_000);
        assertTrue(p.usage().totalVolumeMm3()<=40_000_000);
        assertEquals(3,p.usage().occupiedSlots());
    }
    @Test void slotLimitAndDeterministicReplay() {
        Inventory.Snapshot previous=null;
        for(int run=0;run<2;run++) {
            var s=session(); s.spawnPlayer(20,30); var p=s.playerInventory();
            var def=p.registry().require(new ItemId("miningsim:headlamp"));
            for(int i=0;i<18;i++) {
                var item=new ItemInstance(p.registry(),s.allocateItemId(),def.id(),def.initialState());
                assertEquals(Inventory.Status.SUCCESS,p.addInstance(item).status());
            }
            var item=new ItemInstance(p.registry(),s.allocateItemId(),def.id(),def.initialState());
            assertEquals(Inventory.Status.NO_SLOTS,p.addInstance(item).status());
            if(previous!=null) assertEquals(previous,p.snapshot());
            previous=p.snapshot();
        }
    }
    @Test void saveWithPlayerAndContentsPreservesBothInventories() throws Exception {
        var s=session(); s.spawnPlayer(20,30);
        s.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,1);
        s.inventory().addBulk(Material.SOIL,OreComposition.EMPTY,1);
        var player=s.playerInventory().snapshot(); var sandbox=s.inventory().snapshot();
        var output=new java.io.ByteArrayOutputStream();
        miningsim.persistence.FixedSessionIO.write(s,output);
        var loaded=miningsim.persistence.FixedSessionIO.read(new java.io.ByteArrayInputStream(output.toByteArray())).fixed();
        assertEquals(player,loaded.playerInventory().snapshot()); assertEquals(sandbox,loaded.inventory().snapshot());
        assertEquals(player,s.playerInventory().snapshot()); assertEquals(sandbox,s.inventory().snapshot());
    }
}
