package miningsim;

import miningsim.block.FixedBlockSession;
import miningsim.block.FixedBlockWorld;
import miningsim.persistence.FixedSessionIO;
import miningsim.player.PlayerMovement;
import miningsim.player.PlayerSnapshot;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CrushingTest {
    private static FixedBlockSession session(int size, double x, double y) {
        var s=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),19,size);
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(x,y));
        return s;
    }
    private static long ready(FixedBlockSession s, int x, int y) {
        assertTrue(s.blocks().place(x,y,false));
        long id=s.blocks().blockAt(x,y).id();
        for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
        return id;
    }
    @Test void crushingPreservesPlayerInventory() {
        for(int size:new int[]{4,8}) {
            var s=session(size,26,33);
            s.playerInventory().addBulk(Material.SAND,OreComposition.EMPTY,2);
            var before=s.playerInventory().snapshot();
            ready(s,24,32); s.tick();
            assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
            assertEquals(before,s.playerInventory().snapshot());
        }
    }
    @Test void strictSweptBoundariesAndFirstEvent() {
        for(int size:new int[]{4,8}) {
            int x=24,y=32;
            for(double[] c:new double[][]{{x-3, y+1,0},{x+size+3,y+1,0},{x+size+3-1e-6,y+1,1},
                    {x+2,y,0},{x-3,y,0},{x+2,y+1e-6,1},{x+2,y+2*size+18,0},
                    {x+2,y+2*size+18-1e-6,1},{x+2,y+size+1,1}}) {
                var s=session(size,c[0],c[1]); long id=ready(s,x,y); s.tick();
                assertEquals(c[2]==1, s.crushing()!=null,java.util.Arrays.toString(c)+" size "+size);
                if(c[2]==1) {
                    assertEquals(new FixedBlockSession.Crushing(id,x,y,x,y+size,size,1),s.crushing());
                    assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
                    assertEquals(c[0],s.player().x()); assertEquals(c[1],s.player().y());
                }
            }
        }
    }
    @Test void immutableLifecycleAndAdministrativeReset() throws Exception {
        for(int size:new int[]{4,8}) {
            var s=session(size,26,33); ready(s,24,32); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(false,true,true,true,true); s.tick(); var hit=s.crushing(); var p=s.player();
            assertNotNull(hit); assertEquals(0,p.velocityX()); assertEquals(0,p.velocityY());
            assertThrows(java.io.IOException.class,()->FixedSessionIO.capture(s));
            s.blocks().removeAt(24,32+size); s.setGameMode(FixedBlockSession.GameMode.SANDBOX); s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(true,false,true,true,true); for(int i=0;i<4;i++) s.tick();
            assertEquals(hit,s.crushing()); assertEquals(p.x(),s.player().x()); assertEquals(p.y(),s.player().y());
            assertEquals(p.posture(),s.player().posture()); assertEquals(p.facing(),s.player().facing());
            assertFalse(s.player().overlap()); assertEquals(PlayerSnapshot.Lifecycle.CRUSHED,s.player().lifecycle());
            var direct=PlayerMovement.tick(s.world(),s.player(),1,1,true,true,true);
            assertEquals(s.player(),direct);
            assertTrue(s.removePlayer(s.playerRemovalConsent())); assertNull(s.crushing()); assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(50,50));
            assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
            assertNull(new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),19,size).player());
        }
    }
    @Test void editingOverlapIsReversibleAndPinnedDoesNotCrush() {
        for(int size:new int[]{4,8}) {
            var s=session(size,26,33); assertTrue(s.blocks().place(24,32,true)); s.tick();
            assertNull(s.crushing()); assertTrue(s.player().overlap());
            s.blocks().removeAt(24,32); s.tick(); assertFalse(s.player().overlap());
            assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        }
    }
    @Test void displacementAndOreAreIndependentOfPlayer() {
        for(int size:new int[]{4,8}) {
            var a=session(size,26,33); var b=new FixedBlockSession(new World(80,81,World.Mode.BEDROCK_ENABLED),19,size);
            var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,1234));
            for(var s:new FixedBlockSession[]{a,b}) {
                assertTrue(s.blocks().place(24,32,false,Material.STONE,ore));
                for(int yy=32+size;yy<32+2*size;yy++) for(int xx=24;xx<24+size;xx++) s.world().set(xx,yy,Material.WATER);
            }
            for(int i=0;i<20;i++) {
                a.tick(); b.tick(); assertEquals(a.blocks().blocks(),b.blocks().blocks());
                for(int y=0;y<81;y++) for(int x=0;x<80;x++) assertEquals(a.world().get(x,y),b.world().get(x,y));
            }
            int water=0,stone=0;
            for(int y=0;y<81;y++) for(int x=0;x<80;x++) {
                if(a.world().get(x,y)==Material.WATER) water++;
                if(a.world().get(x,y)==Material.STONE) stone++;
            }
            assertEquals(size*size,water); assertEquals(size*size,stone);
            assertNotNull(a.crushing()); assertEquals(1,a.blocks().blocks().getFirst().id()); assertEquals(ore,a.blocks().blocks().getFirst().ores());
        }
    }
    @Test void actualPostureAndSwimmingAreSampledBeforePlayerUpdate() {
        for(int size:new int[]{4,8}) for(boolean swimming:new boolean[]{false,true}) for(var mode:FixedBlockSession.GameMode.values()) {
            var s=session(size,26,50);
            if(swimming) for(int y=30;y<50;y++) for(int x=20;x<32;x++) s.world().set(x,y,Material.WATER);
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(false,false,false,false,true); s.tick();
            assertEquals(PlayerSnapshot.Posture.CROUCHING,s.player().posture());
            if(swimming) assertEquals(PlayerSnapshot.LocomotionMode.SWIMMING,s.player().locomotionMode());
            s.setGameMode(mode);
            // Block intersects the standing collider but is above the actual crouched collider.
            assertTrue(s.blocks().place(24,16,false));
            for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
            s.tick(); assertNull(s.crushing());
            // A fresh move into the actual crouched collider is detected in either mode.
            s.blocks().removeAt(24,16+size);
            s.setGameMode(FixedBlockSession.GameMode.PLAYER);
            s.playerInput(false,false,false,false,true); s.tick(); s.setGameMode(mode);
            for(int yy=32;yy<32+size;yy++) for(int xx=24;xx<24+size;xx++) s.world().set(xx,yy,Material.AIR);
            assertTrue(s.blocks().place(24,32,false));
            for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
            s.tick(); assertNotNull(s.crushing());
        }
    }
    @Test void firstOrderedEventPersistsAndReplayMatches() {
        for(int size:new int[]{4,8}) {
            var a=session(size,32,33); var b=session(size,32,33);
            for(var s:new FixedBlockSession[]{a,b}) {
                assertTrue(s.blocks().place(32,32,false));
                assertTrue(s.blocks().place(32-size,32,false));
                for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) s.blocks().step();
            }
            a.tick(); b.tick(); assertEquals(a.crushing(),b.crushing());
            assertEquals(1,a.crushing().blockId()); assertEquals(a.player(),b.player());
            var hit=a.crushing(); for(int i=0;i<5;i++) { a.tick(); b.tick(); }
            assertEquals(hit,a.crushing()); assertEquals(a.crushing(),b.crushing()); assertEquals(a.blocks().blocks(),b.blocks().blocks());
        }
    }
    @Test void obstructedMovementDoesNotCrush() {
        for(int size:new int[]{4,8}) {
            var s=session(size,26,33); assertTrue(s.blocks().place(24,32,false));
            for(int x=24;x<24+size;x++) s.world().set(x,32+size,Material.WOOD);
            for(int i=0;i<12;i++) s.tick();
            assertNull(s.crushing()); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,s.player().lifecycle());
        }
    }
    @Test void pausedSingleStepTriggersOnlyOnPhysicalTick() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) {
                var ui=new Main.Sandbox(false,size,(m,t)->true); var s=ui.fixedSession();
                assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(26,33));
                ready(s,24,32);
                ui.modeToolbar().pauseButton().doClick();
                s.applyCommands(); assertNull(s.crushing()); assertEquals(0,s.cellularTicks());
                var event=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_N,java.awt.event.KeyEvent.CHAR_UNDEFINED);
                for(var listener:ui.getKeyListeners()) listener.keyPressed(event);
                assertEquals(1,s.cellularTicks()); assertNotNull(s.crushing());
            }
        });
    }
}
