package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.player.BlockAccessibility;
import miningsim.player.PlayerSnapshot;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerDumpTest {
    @Test void delayedTransferPreservesMaterialAndFallsInSameTick() {
        assertEquals(6,FixedBlockSession.PLAYER_DUMP_TICKS);
        for (int size : new int[]{4,8}) for (var m : new Material[]{Material.SAND,Material.SOIL,Material.GRAVEL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64));
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            var ore=m.isGrit()?OreComposition.of(new OreComposition.Component(OreId.GOLD,99)):OreComposition.EMPTY;
            s.playerInventory().restoreFraction(m,ore,1);
            s.playerDumpPress(24,52,m);
            for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS-1;i++) s.tick();
            assertEquals(1,s.playerInventory().count(m));
            s.tick();
            assertEquals(0,s.playerInventory().count(m)); assertEquals(0,s.inventory().count());
            assertEquals(Material.AIR,w.get(24,52)); assertEquals(m,w.get(24,53)); assertEquals(ore,w.gritOre(24,53));
        }
    }
    @Test void invalidationCancelsAndRequiresRelease() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,2);
        s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS-1;i++) s.tick();
        w.set(24,52,Material.WATER); s.tick(); w.set(24,52,Material.AIR);
        s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(2,s.playerInventory().count(Material.SAND));
        s.playerDumpRelease(); s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(1,s.playerInventory().count(Material.SAND));
    }
    @Test void centreReachAndWaterLine() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var p=PlayerSnapshot.standing(20.5,33.5);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkCellCentre(w,p,35,20));
        assertEquals(BlockAccessibility.Result.OUT_OF_REACH,BlockAccessibility.checkCellCentre(w,p,36,20));
        w.set(25,20,Material.WATER); assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkCellCentre(w,p,30,20));
        w.set(25,20,Material.SAND); assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkCellCentre(w,p,30,20));
    }
    @Test void cornerTraversalMatchesExistingRules() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var p=PlayerSnapshot.standing(20.5,33.5);
        w.set(21,20,Material.WOOD);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkCellCentre(w,p,24,24));
        w.set(20,21,Material.SAND);
        assertEquals(BlockAccessibility.Result.BLOCKED,BlockAccessibility.checkCellCentre(w,p,24,24));
        w.set(21,20,Material.WATER);
        assertEquals(BlockAccessibility.Result.ACCESSIBLE,BlockAccessibility.checkCellCentre(w,p,24,24));
    }
    @Test void targetChangeResetsAndColliderAllowsTouching() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        assertFalse(s.playerDumpAccessible(20,52)); assertTrue(s.playerDumpAccessible(21,52));
        assertFalse(s.playerDumpAccessible(-1,52));
        s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,2);
        s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS-1;i++) s.tick();
        s.playerDumpAim(25,52); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS-1;i++) s.tick();
        assertEquals(2,s.playerInventory().count(Material.SAND)); s.tick();
        assertEquals(1,s.playerInventory().count(Material.SAND));
    }
    @Test void clearInputAndDepletionCannotRestartWithoutRelease() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
        s.playerInventory().restoreFraction(Material.SOIL,OreComposition.EMPTY,1);
        s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<3;i++) s.tick(); s.clearPlayerInput();
        s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(1,s.playerInventory().count(Material.SAND));
        s.playerDumpRelease(); s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(0,s.playerInventory().count(Material.SAND));
        s.playerDumpPress(25,52,Material.SOIL); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(1,s.playerInventory().count(Material.SOIL));
    }
    @Test void currentTargetAndInventoryAreRecheckedOnTransferTick() {
        for (int size:new int[]{4,8}) for (int change=0;change<4;change++) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
            s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS-1;i++) s.tick();
            switch(change) {
                case 0 -> w.set(24,52,Material.WATER);
                case 1 -> w.set(24,52,Material.WOOD);
                case 2 -> s.playerInventory().clearBulk();
                case 3 -> { var consent=s.playerRemovalConsent(); assertTrue(s.removePlayer(consent)); assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(18,64)); s.setGameMode(FixedBlockSession.GameMode.PLAYER); }
            }
            var before=s.playerInventory().snapshot(); s.tick();
            assertEquals(before,s.playerInventory().snapshot());
            assertNotEquals(Material.SAND,w.get(24,52));
        }
    }
    @Test void solidWaterAndFixedOwnershipRejectSafely() {
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,size);
            s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
            for(var material:new Material[]{Material.WATER,Material.WOOD,Material.GRAVEL}) {
                w.set(24,52,material); assertFalse(s.playerDumpAccessible(24,52));
            }
            w.set(24,52,Material.AIR);
            assertTrue(s.blocks().place(24,48,false)); assertFalse(s.playerDumpAccessible(24,48));
            assertFalse(s.playerDumpAccessible(64,52)); assertFalse(s.playerDumpAccessible(24,-1));
            assertEquals(1,s.playerInventory().count(Material.SAND));
        }
    }
    @Test void crouchingColliderAndTouching() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.playerInput(false,false,false,false,true); s.tick();
        assertEquals(PlayerSnapshot.Posture.CROUCHING,s.player().posture());
        assertFalse(s.playerDumpAccessible(20,54)); assertTrue(s.playerDumpAccessible(21,54));
        assertTrue(s.playerDumpAccessible(18,51));
    }
    @Test void burialAndCrushingCancelWithoutRestart() {
        var w=new World(64,65,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,42,4);
        s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
        s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
        s.playerDumpPress(24,52,Material.SAND);
        for(int y=46;y<64;y++) { for(int x=15;x<21;x++) w.set(x,y,Material.SOIL); w.set(14,y,Material.WOOD); w.set(21,y,Material.WOOD); }
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.BURIED,s.player().lifecycle());
        for(int y=46;y<64;y++) for(int x=14;x<=21;x++) w.set(x,y,Material.AIR);
        s.tick(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick(); assertEquals(1,s.playerInventory().count(Material.SAND));
        s.playerDumpRelease(); s.playerDumpPress(24,52,Material.SAND); for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
        assertEquals(0,s.playerInventory().count(Material.SAND));

        var t=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),19,4);
        t.spawnPlayer(26,33); assertTrue(t.blocks().place(24,32,false));
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) t.blocks().step();
        t.setGameMode(FixedBlockSession.GameMode.PLAYER); t.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
        t.playerDumpPress(32,32,Material.SAND); t.tick();
        assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,t.player().lifecycle());
        for(int i=0;i<FixedBlockSession.PLAYER_DUMP_TICKS;i++) t.tick(); assertEquals(1,t.playerInventory().count(Material.SAND));
    }
    @Test void deterministicReplayWithFractionOrder() {
        for(int size:new int[]{4,8}) {
            var a=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),19,size);
            var b=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),19,size);
            var one=OreComposition.of(new OreComposition.Component(OreId.IRON,123));
            var two=OreComposition.of(new OreComposition.Component(OreId.GOLD,456));
            for(var s:new FixedBlockSession[]{a,b}) { s.spawnPlayer(18,64); s.setGameMode(FixedBlockSession.GameMode.PLAYER); }
            a.playerInventory().restoreFraction(Material.GRANITE_GRIT,one,1); a.playerInventory().restoreFraction(Material.GRANITE_GRIT,two,1);
            b.playerInventory().restoreFraction(Material.GRANITE_GRIT,two,1); b.playerInventory().restoreFraction(Material.GRANITE_GRIT,one,1);
            a.playerDumpPress(24,52,Material.GRANITE_GRIT); b.playerDumpPress(24,52,Material.GRANITE_GRIT);
            for(int i=0;i<24;i++) { a.tick(); b.tick(); assertEquals(a.playerInventory().snapshot(),b.playerInventory().snapshot());
                for(int y=50;y<65;y++) for(int x=22;x<28;x++) { assertEquals(a.world().get(x,y),b.world().get(x,y)); assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y)); }
            }
        }
    }
}
