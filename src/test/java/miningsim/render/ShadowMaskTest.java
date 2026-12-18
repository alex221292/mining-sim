package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShadowMaskTest {
    private static ExperimentalLighting.Source source(double x,double y) {
        return new ExperimentalLighting.Source(x,y,48,.65,1,.92,.8);
    }
    private static int at(ShadowMask m,int x,int y) {
        return Byte.toUnsignedInt(m.cells()[(y-m.top())*m.width()+x-m.left()]);
    }
    @Test void materialRulesAreExplicit() {
        for (Material m : Material.values())
            assertEquals(m != Material.AIR && m != Material.WATER && m != Material.WOOD, ShadowMask.opaque(m), m.name());
    }
    @Test void firstObstacleIsLitButShadowsBehindItAndSourceCellIsIgnored() {
        var w=new World(120,121,World.Mode.BEDROCK_ENABLED); var m=new ShadowMask();
        w.set(50,50,Material.STONE); w.set(52,50,Material.GRAVEL);
        m.prepare(w,source(50.5,50.5));
        assertEquals(255,at(m,50,50)); assertEquals(255,at(m,51,50));
        assertEquals(255,at(m,52,50)); assertEquals(0,at(m,53,50));
        w.set(52,50,Material.AIR); w.set(55,50,Material.STONE);
        m.prepare(w,source(50.5,50.5)); assertEquals(255,at(m,53,50));
    }
    @Test void cornerBoundaryWorldEdgeAndReusableBoundedBuffer() {
        var w=new World(120,121,World.Mode.BEDROCK_ENABLED); var m=new ShadowMask();
        w.set(51,50,Material.STONE);
        m.prepare(w,source(50.5,50.5)); assertEquals(255,at(m,52,52));
        var buffer=m.cells(); assertEquals(ShadowMask.MAX_CELLS,m.size());
        w.set(51,51,Material.STONE); m.prepare(w,source(50,50));
        assertEquals(0,at(m,52,52)); assertSame(buffer,m.cells());
        m.prepare(w,source(.01,.01)); assertEquals(0,m.left()); assertEquals(0,m.top());
        assertTrue(m.size()<=ShadowMask.MAX_CELLS);
        m.prepare(w,null); assertEquals(0,m.size());
        assertThrows(IllegalArgumentException.class,()->m.prepare(w,source(-1,0)));
        assertEquals(0,m.size());
    }
    @Test void nearCornerAndDenseWorldAreBounded() {
        var w=new World(110,111,World.Mode.BEDROCK_ENABLED); var m=new ShadowMask();
        for(int y=1;y<110;y++) for(int x=0;x<110;x++) w.set(x,y,Material.STONE);
        m.prepare(w,source(50.999,50.001));
        assertEquals(ShadowMask.MAX_CELLS,m.size());
        assertEquals(255,at(m,50,50));
        assertEquals(0,at(m,60,50));
        m.prepare(w,source(0,0)); assertEquals(255,at(m,0,0));
        m.prepare(w,source(109.999,109.999)); assertTrue(m.size()<=ShadowMask.MAX_CELLS);
    }
    @Test void frameTracksWorldChangesAndIgnoresViewportForOccluders() {
        var w=new World(160,161,World.Mode.BEDROCK_ENABLED); var camera=new Camera2D();
        var frame=new LightingFrame(); var player=PlayerSnapshot.standing(50.5,59.5);
        w.set(52,50,Material.STONE); camera.restore(new Camera2D.View(54,48,2));
        frame.prepare(true,true,w,null,player,camera,10,10);
        assertEquals(0,at(frame.shadows(),54,50));
        var buffer=frame.shadows().cells(); camera.restore(new Camera2D.View(0,0,4));
        w.set(52,50,Material.AIR); frame.prepare(true,true,w,null,player,camera,400,300);
        assertSame(buffer,frame.shadows().cells()); assertEquals(255,at(frame.shadows(),54,50));
        var replacement=new World(160,161,World.Mode.BEDROCK_ENABLED); replacement.set(52,50,Material.STONE);
        frame.prepare(true,true,replacement,null,player,camera,5,5); assertEquals(0,at(frame.shadows(),54,50));
        frame.prepare(true,false,replacement,null,player,camera,5,5); assertEquals(0,frame.shadows().size());
        frame.prepare(true,true,replacement,null,null,camera,5,5); assertNull(frame.source()); assertEquals(0,frame.shadows().size());
    }
}
