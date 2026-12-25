package miningsim;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import miningsim.block.FixedBlockSession;
import miningsim.generation.WorldGenerationConfig;
import miningsim.generation.WorldGenerator;
import miningsim.persistence.FixedSessionIO;
import miningsim.player.PlayerPlacement;
import miningsim.player.PlayerSnapshot;
import miningsim.player.ProceduralPlayerSpawn;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProceduralPlayerSpawnTest {
    private World flat(int width, int height, int ground) {
        var w=new World(width,height);
        for(int x=0;x<width;x++) w.set(x,ground,Material.STONE);
        return w;
    }
    @Test void flatAndOrder() {
        var w=flat(40,40,25);
        assertEquals(new ProceduralPlayerSpawn.Position(20,25),ProceduralPlayerSpawn.find(w).orElseThrow());
        w.set(20,0,Material.WATER);
        assertEquals(new ProceduralPlayerSpawn.Position(17,25),ProceduralPlayerSpawn.find(w).orElseThrow());
        assertTrue(PlayerPlacement.canPlace(w,17,25));
        var odd=flat(41,40,25);
        assertEquals(new ProceduralPlayerSpawn.Position(20,25),ProceduralPlayerSpawn.find(odd).orElseThrow());
    }
    @Test void fullWidthAndSkyMustBeClear() {
        for (Material obstacle:new Material[]{Material.WATER,Material.STONE}) {
            var w=flat(6,40,25);
            w.set(5,24,obstacle); assertTrue(ProceduralPlayerSpawn.find(w).isEmpty());
            w.set(5,24,Material.AIR); w.set(0,0,obstacle); assertTrue(ProceduralPlayerSpawn.find(w).isEmpty());
        }
        var w=flat(6,40,25);
        w.set(5,25,Material.AIR); assertTrue(ProceduralPlayerSpawn.find(w).isEmpty());
        w.set(5,25,Material.WATER); assertTrue(ProceduralPlayerSpawn.find(w).isEmpty());
    }
    @Test void boundsAndNoMutation() {
        for(var w:new World[]{new World(5,30),new World(6,18),new World(6,30),flat(6,19,18)}) {
            long rev=w.mutationRevision(); var result=ProceduralPlayerSpawn.find(w);
            assertEquals(rev,w.mutationRevision());
            if(w.height()==19 && w.width()==6) assertEquals(new ProceduralPlayerSpawn.Position(3,18),result.orElseThrow());
            else assertTrue(result.isEmpty());
        }
    }
    @Test void noSpawnLeavesSessionUsable() {
        var w=new World(32,33,World.Mode.BEDROCK_ENABLED); var s=new FixedBlockSession(w,1,4);
        long revision=w.mutationRevision();
        for(int x=0;x<w.width();x++) w.set(x,0,Material.WATER);
        revision=w.mutationRevision();
        assertFalse(ProceduralPlayerSpawn.spawn(s)); assertNull(s.player());
        assertNull(s.playerInventory());
        assertEquals(FixedBlockSession.GameMode.SANDBOX,s.gameMode());
        assertEquals(0,s.cellularTicks()); assertEquals(revision,w.mutationRevision());
        assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(4,20));
        assertTrue(s.removePlayer(s.playerRemovalConsent())); assertNull(s.player());
    }
    @Test void preparedSessionsPublishPausedWithOrWithoutPlayer() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) {
                var panel=new Main.Sandbox(false,size,(message,title)->true);
                panel.setSize(800,600);
                var config=new WorldGenerationConfig(12345,128,129,size,48,16,32,8);
                var generated=WorldGenerator.prepare(config);
                assertTrue(panel.publishGenerated(generated));
                assertSame(generated.session(),panel.fixedSession());
                assertNotNull(panel.fixedSession().player());
                assertEquals(2,panel.fixedSession().playerInventory().usage().occupiedSlots());
                assertEquals(FixedBlockSession.PLAYER_CAPACITY,panel.fixedSession().playerInventory().capacity());
                assertEquals(FixedBlockSession.GameMode.SANDBOX,panel.fixedSession().gameMode());
                assertEquals(0,panel.fixedSession().cellularTicks());
                assertTrue(panel.modeToolbar().pauseButton().getText().contains("RESUME"));
                var empty=new World(128,129,World.Mode.BEDROCK_ENABLED);
                for(int x=0;x<128;x++) empty.set(x,0,Material.WATER);
                var session=new FixedBlockSession(empty,1,size);
                var noSite=new WorldGenerator.Generated(session,config,null,null);
                assertFalse(panel.publishGenerated(noSite));
                assertSame(session,panel.fixedSession()); assertNull(session.player());
                assertEquals(0,session.cellularTicks());
                assertTrue(panel.modeToolbar().pauseButton().getText().contains("RESUME"));
            }
        });
    }
    private byte[] save(FixedBlockSession s) throws IOException {
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); return out.toByteArray();
    }
    @Test void generatedWorldsAreDeterministicAndUnchanged() throws Exception {
        for(int size:new int[]{4,8}) for(long seed:new long[]{1,71,12345}) {
            var config=new WorldGenerationConfig(seed,128,129,size,48,16,32,8);
            var a=WorldGenerator.prepare(config).session(); var b=WorldGenerator.prepare(config).session();
            byte[] before=save(a); long revision=a.world().mutationRevision();
            var pos=ProceduralPlayerSpawn.find(a.world());
            assertTrue(pos.isPresent(),"size="+size+" seed="+seed);
            assertEquals(pos,ProceduralPlayerSpawn.find(b.world()));
            assertTrue(ProceduralPlayerSpawn.spawn(a));
            assertEquals(revision,a.world().mutationRevision()); assertEquals(0,a.cellularTicks());
            assertEquals(FixedBlockSession.GameMode.SANDBOX,a.gameMode());
            var p=a.player(); assertEquals(PlayerSnapshot.Lifecycle.ACTIVE,p.lifecycle());
            assertEquals(PlayerSnapshot.Posture.STANDING,p.posture()); assertEquals(0,p.velocityX()); assertEquals(0,p.velocityY()); assertTrue(p.grounded());
            assertNotNull(FixedSessionIO.read(new ByteArrayInputStream(save(a))).fixed().player());
            assertTrue(a.removePlayer(a.playerRemovalConsent()));
            assertEquals(3,a.itemAllocatorState());
            assertArrayEquals(before,save(b)); b.allocateItemId(); b.allocateItemId(); assertArrayEquals(save(b),save(a));
        }
        assertNull(WorldGenerator.prepare(null));
    }
}
