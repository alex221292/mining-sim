package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.player.BlockAccessibility;
import miningsim.player.PlayerMiningTarget;
import miningsim.player.PlayerSnapshot;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerMiningTest {
    private static void equip(FixedBlockSession s) { var item=s.playerInventory().view().slots().stream().map(Inventory.Slot::instance).filter(i->i != null && i.itemId().value().equals("miningsim:iron_pickaxe")).findFirst().orElseThrow(); assertTrue(s.equipTool(s.playerInventory(),item.instanceId())); }
    @Test void cursorSelectsBlockRatherThanIndividualSurfacePoint() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var blocks=new FixedBlockWorld(w,4);
        assertTrue(blocks.place(24,24,true));
        var target=PlayerMiningTarget.select(w,blocks,PlayerSnapshot.standing(20,38),26,26);
        assertNotNull(target); assertEquals(BlockAccessibility.Face.LEFT,target.face());
        assertEquals(24,target.x()); assertTrue(target.y()>24 && target.y()<28);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,PlayerMiningTarget.select(w,blocks,PlayerSnapshot.standing(20,33),26,26).accessibility());
    }

    @Test void selectionUsesSurfaceReachAndActualPosture() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var blocks=new FixedBlockWorld(w,4);
        assertTrue(blocks.place(24,24,true));
        var standing=PlayerSnapshot.standing(9,38.5);
        var atLimit=PlayerMiningTarget.select(w,blocks,standing,25,25.5);
        assertEquals(24,atLimit.x()); assertEquals(BlockAccessibility.Result.ACCESSIBLE,atLimit.accessibility());
        assertEquals(BlockAccessibility.Result.OUT_OF_REACH,PlayerMiningTarget.select(w,blocks,PlayerSnapshot.standing(8.99,38.5),25,25.5).accessibility());
        var crouching=new PlayerSnapshot(9,38.5,PlayerSnapshot.Facing.RIGHT,PlayerSnapshot.Posture.CROUCHING,PlayerSnapshot.Lifecycle.ACTIVE);
        assertEquals(BlockAccessibility.Result.OUT_OF_REACH,PlayerMiningTarget.select(w,blocks,crouching,25,25.5).accessibility());
    }

    @Test void miningStopsUntilNewPressAndPreservesWork() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,60,false,Material.LIMESTONE));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        var b=s.blocks().blockAt(24,60);
        s.playerMiningPress(25,62); s.tick();
        assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningAim(50,10); s.tick();
        assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningAim(25,62); s.tick();
        assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningPress(25,62); s.tick();
        assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningRelease(); s.playerMiningPress(25,62); s.tick();
        assertEquals(4,s.mining().accumulatedWork(b.id()));
        s.clearPlayerInput(); s.tick();
        assertEquals(4,s.mining().accumulatedWork(b.id()));
    }

    @Test void movingCursorWithinSameBlockDoesNotInterruptMining() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),42,size);
            int y=64-size; assertTrue(s.blocks().place(24,y,false)); var b=s.blocks().blockAt(24,y);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            s.playerMiningPress(24.1,y+0.1); s.tick();
            s.playerMiningAim(24+size-0.1,y+size-0.1); s.tick();
            assertEquals(4,s.mining().accumulatedWork(b.id()));
        }
    }

    @Test void miningConvertsBothSizesWithoutCollecting() {
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            var ores=OreComposition.of(new OreComposition.Component(OreId.IRON,100),new OreComposition.Component(OreId.GOLD,1));
            assertTrue(s.blocks().place(24,64-size,false,Material.LIMESTONE,ores));
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            var inventory=s.playerInventory().snapshot(); var sandbox=s.inventory().snapshot();
            s.playerMiningPress(25,64-size+2);
            for(int i=0;i<Mining.requiredWork(Material.LIMESTONE,size)/Mining.WORK_PER_TICK;i++) s.tick();
            assertNull(s.blocks().blockAt(24,64-size));
            assertEquals(inventory,s.playerInventory().snapshot()); assertEquals(sandbox,s.inventory().snapshot());
            int grit=0; for(int y=0;y<64;y++) for(int x=0;x<64;x++) if(w.get(x,y)==Material.LIMESTONE_GRIT) { grit++; assertEquals(ores,w.gritOre(x,y)); }
            assertEquals(size*size,grit);
        }
    }

    @Test void materialObstructionAndLifecycleOfPress() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,60,false,Material.STONE));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        var b=s.blocks().blockAt(24,60);
        w.set(21,55,Material.WATER);
        s.playerMiningPress(25,62); s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        for(int y=45;y<64;y++) w.set(21,y,Material.WOOD);
        w.set(21,55,Material.SAND);
        s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) if(w.get(x,y)==Material.SAND || x==21 && w.get(x,y)==Material.WOOD) w.set(x,y,Material.AIR);
        s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningRelease(); s.playerMiningPress(25,62); s.tick(); assertEquals(4,s.mining().accumulatedWork(b.id()));
        s.setGameMode(FixedBlockSession.GameMode.SANDBOX); s.tick(); assertEquals(4,s.mining().accumulatedWork(b.id()));
    }

    @Test void allCursorPositionsShareBlockAccessibilityAndOtherFacesCanBeUsed() {
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var blocks=new FixedBlockWorld(w,size);
            assertTrue(blocks.place(24,24,true));
            var player=PlayerSnapshot.standing(20,35);
            for(int y=24;y<24+size;y++) w.set(23,y,Material.SAND);
            for(double x=24.25;x<24+size;x+=1) for(double y=24.25;y<24+size;y+=1) {
                var target=PlayerMiningTarget.select(w,blocks,player,x,y);
                assertNotNull(target); assertEquals(BlockAccessibility.Result.ACCESSIBLE,target.accessibility());
                assertEquals(BlockAccessibility.Face.TOP,target.face());
            }
            for(int x=24;x<24+size;x++) w.set(x,23,Material.SAND);
            var blocked=PlayerMiningTarget.select(w,blocks,player,24.25,24.25);
            assertEquals(BlockAccessibility.Result.BLOCKED,blocked.accessibility());
            for(double x=24.25;x<24+size;x+=1) for(double y=24.25;y<24+size;y+=1)
                assertEquals(blocked,PlayerMiningTarget.select(w,blocks,player,x,y));
        }
    }

    @Test void staleTargetCannotMineReplacement() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,60,false));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        s.playerMiningPress(25,62);
        assertTrue(s.blocks().removeAt(24,60)); assertTrue(s.blocks().place(24,60,false));
        var replacement=s.blocks().blockAt(24,60); s.tick();
        assertEquals(0,s.mining().accumulatedWork(replacement.id()));
    }

    @Test void sandboxSelectionCannotContinueAfterSwitchToPlayer() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,60,false)); var b=s.blocks().blockAt(24,60);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(10,64)); equip(s);
        s.mining().select(true,24,60); s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER)); s.tick();
        assertEquals(2,s.mining().accumulatedWork(b.id()));
    }

    @Test void fallingBlockCannotReceiveWorkAtOldPosition() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,40,false));
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,54)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
        var before=s.blocks().blockAt(24,40);
        assertNotNull(before); s.playerMiningPress(25,42); s.tick();
        var moved=s.blocks().blocks().getFirst();
        assertNotEquals(before.y(),moved.y());
        assertEquals(0,s.mining().accumulatedWork(before.id()));
        s.playerMiningAim(25,moved.y()+2); s.tick();
        assertEquals(0,s.mining().accumulatedWork(before.id()));
    }

    @Test void burialCancelsAndDoesNotResumeOnRecovery() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        assertTrue(s.blocks().place(24,60,false)); var b=s.blocks().blockAt(24,60);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
        s.playerMiningPress(25,62); s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        for(int y=46;y<64;y++) {
            for(int x=15;x<21;x++) w.set(x,y,Material.SOIL);
            w.set(14,y,Material.WOOD); w.set(21,y,Material.WOOD);
        }
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
        for(int y=46;y<64;y++) for(int x=14;x<=21;x++) w.set(x,y,Material.AIR);
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
        s.playerMiningRelease(); s.playerMiningPress(25,62); s.tick();
        assertEquals(4,s.mining().accumulatedWork(b.id()));
    }

    @Test void replayIsDeterministic() {
        var a=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),42,4);
        var b=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),42,4);
        for(var s:new FixedBlockSession[]{a,b}) {
            assertTrue(s.blocks().place(24,60,false,Material.LIMESTONE));
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); equip(s);
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            s.playerMiningPress(25,62);
            for(int i=0;i<5;i++) s.tick();
            s.playerMiningRelease(); s.tick(); s.playerMiningPress(25,62);
            for(int i=0;i<25;i++) s.tick();
        }
        assertEquals(a.player(),b.player()); assertEquals(a.blocks().saveState(),b.blocks().saveState());
        assertEquals(a.cellularTicks(),b.cellularTicks());
        for(int y=0;y<65;y++) for(int x=0;x<64;x++) {
            assertEquals(a.world().get(x,y),b.world().get(x,y));
            assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
        }
    }

    @Test void crushedPlayerCannotBeginMining() {
        var s=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),19,4);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(26,33)); equip(s);
        assertTrue(s.blocks().place(24,32,false));
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
        assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER)); s.tick();
        assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
        var b=s.blocks().blocks().getFirst();
        s.playerMiningPress(b.x()+1,b.y()+1); s.tick();
        assertEquals(0,s.mining().accumulatedWork(b.id()));
    }
}
