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
    @Test void playerLightHighlightsRockByBlockSizeWithoutLightingAirBehindIt() {
        var w=new World(120,121,World.Mode.BEDROCK_ENABLED); var m=new ShadowMask();
        for(int x=52;x<60;x++) w.set(x,50,Material.GRANITE);
        m.prepare(w,source(50.5,50.5),4);
        assertEquals(255,at(m,52,50)); assertEquals(212,at(m,53,50));
        assertEquals(170,at(m,54,50)); assertEquals(127,at(m,55,50));
        assertEquals(0,at(m,56,50)); assertEquals(0,at(m,60,50));
        m.prepare(w,source(50.5,50.5),8);
        assertEquals(127,at(m,59,50)); assertEquals(0,at(m,60,50));
        w.set(54,50,Material.AIR); m.prepare(w,source(50.5,50.5),8);
        assertEquals(0,at(m,54,50)); assertEquals(0,at(m,55,50));
        w.set(52,50,Material.AIR); w.set(53,50,Material.AIR);
        m.prepare(w,source(50.5,50.5),8); assertEquals(255,at(m,54,50));
    }
    @Test void granularMaterialsUseFourCellsAndDifferentFormsStopTheLight() {
        for (var material:Material.values()) {
            if (material.category()!=Material.Category.GRANULAR) continue;
            var w=new World(24,24); var m=new ShadowMask();
            for(int y=8;y<14;y++) w.set(10,y,material);
            m.prepare(w,source(10.5,6.5),8);
            assertEquals(255,at(m,10,8),material.name());
            assertEquals(127,at(m,10,11),material.name());
            assertEquals(0,at(m,10,12),material.name());
            assertEquals(0,at(m,10,14),material.name());
            w.set(10,9,Material.STONE); m.prepare(w,source(10.5,6.5),8);
            assertEquals(0,at(m,10,9),material.name());
        }
    }
    @Test void framePassesBlockSizeAndKeepsToggleAndWorldState() {
        var w=new World(120,121,World.Mode.BEDROCK_ENABLED); var camera=new Camera2D();
        for(int x=52;x<60;x++) w.set(x,50,Material.STONE);
        var player=PlayerSnapshot.standing(50.5,59.5); var frame=new LightingFrame();
        long revision=w.mutationRevision();
        frame.prepare(true,true,false,w,null,player,camera,30,30,8);
        assertEquals(127,at(frame.shadows(),59,50));
        frame.prepare(true,true,false,w,null,player,camera,30,30,4);
        assertEquals(0,at(frame.shadows(),59,50));
        frame.prepare(true,false,false,w,null,player,camera,30,30,8);
        assertEquals(0,frame.shadows().size());
        frame.prepare(false,true,false,w,null,player,camera,30,30,8);
        assertNull(frame.source()); assertEquals(0,frame.shadows().size());
        assertEquals(revision,w.mutationRevision());
    }
    @Test void surfaceDepthWorksOnWallsFloorAndCeiling() {
        int[][] directions={{1,0},{-1,0},{0,1},{0,-1}};
        for(var direction:directions) {
            var w=new World(80,80); var mask=new ShadowMask();
            int dx=direction[0],dy=direction[1];
            for(int i=1;i<=8;i++) w.set(40+dx*i,40+dy*i,Material.MARBLE);
            mask.prepare(w,source(40.5,40.5),8);
            assertEquals(255,at(mask,40+dx,40+dy));
            assertEquals(127,at(mask,40+8*dx,40+8*dy));
            assertEquals(0,at(mask,40+9*dx,40+9*dy));
        }
    }
}
