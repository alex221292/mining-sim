package miningsim;

import miningsim.player.PlayerMovement;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerGranularEscapeTest {
    @Test void exitsOneCellWithoutChangingWorld() {
        for(int direction:new int[]{-1,1}) {
            var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
            for(int x=0;x<80;x++) w.set(x,50,Material.WOOD);
            w.set(29,49,Material.SAND);
            var p=PlayerSnapshot.standing(30,50); long revision=w.mutationRevision();
            for(int i=0;i<30 && !miningsim.player.PlayerPlacement.canPlace(w,p.x(),p.y());i++)
                p=PlayerMovement.tick(w,p,direction,false);
            assertFalse(p.overlap()); assertEquals(revision,w.mutationRevision());
            assertEquals(Material.SAND,w.get(29,49));
        }
    }
    @Test void cannotEnterAnotherCellOrEscapeStaticOrExcessOverlap() {
        var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
        w.set(27,49,Material.SAND); w.set(33,49,Material.SAND);
        var p=PlayerSnapshot.standing(30,50);
        assertEquals(30,PlayerMovement.tick(w,p,1,false).x());
        w.set(33,49,Material.AIR); w.set(28,49,Material.WOOD);
        assertEquals(30,PlayerMovement.tick(w,p,-1,false).x());
        w.set(28,49,Material.SAND);
        assertEquals(30,PlayerMovement.tick(w,p,-1,false).x());
    }
    @Test void cannotIncreaseOverlapAndPreservesLifecycle() {
        var w=new World(80,81,World.Mode.BEDROCK_ENABLED);
        w.set(27,49,Material.SAND);
        var p=PlayerSnapshot.standing(30.5,50);
        assertEquals(p.x(),PlayerMovement.tick(w,p,-1,false).x());
        assertTrue(PlayerMovement.tick(w,p,1,false).x()>p.x());
        var crushed=new PlayerSnapshot(30.5,50,p.facing(),p.posture(),PlayerSnapshot.Lifecycle.CRUSHED);
        assertEquals(crushed.x(),PlayerMovement.tick(w,crushed,1,false).x());
    }
    @Test void reportedGeneratedSeedCanEscape() {
        var s=miningsim.generation.WorldGenerator.generate(miningsim.generation.WorldGenerationConfig.preset(357355,4)).session();
        assertTrue(miningsim.player.ProceduralPlayerSpawn.spawn(s));
        s.setGameMode(miningsim.block.FixedBlockSession.GameMode.PLAYER);
        for(int i=0;i<120 && !s.player().overlap();i++) s.tick();
        assertTrue(s.player().overlap(),"expected reported granular overlap");
        assertTrue(s.playerBurial()<=0.01);
        double x=s.player().x();
        s.playerInput(true,false,false);
        for(int i=0;i<60 && s.player().x()==x;i++) s.tick();
        assertTrue(s.player().x()<x,"player should escape toward open slope");
    }
}
