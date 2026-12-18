package miningsim.render;

import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ExteriorConnectivityTest {
    private static void finish(ExteriorConnectivity c, World w, int size) {
        for(int i=0;i<200 && (i==0 || !c.ready());i++) c.prepare(w,size);
        assertTrue(c.ready());
    }
    @Test void shaftsConnectUntilTheLastEntranceIsClosed() {
        var w=new World(20,20);
        for(int y=0;y<20;y++) for(int x=0;x<20;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<3;y++) for(int x=0;x<20;x++) w.set(x,y,Material.AIR);
        for(int y=3;y<=10;y++) w.set(10,y,Material.AIR);
        for(int y=10;y<15;y++) for(int x=7;x<14;x++) w.set(x,y,Material.AIR);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        assertEquals(255,c.brightness(10,13));
        w.set(10,5,Material.STONE); c.prepare(w,4);
        assertNotEquals(255,c.brightness(10,13));
        finish(c,w,4); assertEquals(0,c.brightness(10,13));
        w.set(10,5,Material.AIR); finish(c,w,4);
        assertEquals(255,c.brightness(10,13));
    }
    @Test void waterAndWoodAreTransparentAndDoNotRestartCompletedConnectivity() {
        var w=new World(16,16); var c=new ExteriorConnectivity(); finish(c,w,4);
        w.set(5,5,Material.WATER); c.prepare(w,4);
        assertTrue(c.ready()); assertEquals(255,c.brightness(5,5));
        w.set(5,5,Material.WOOD); c.prepare(w,4);
        assertTrue(c.ready()); assertEquals(255,c.brightness(5,5));
        w.set(5,5,Material.AIR); c.prepare(w,4); assertTrue(c.ready());
    }
    @Test void exposedRockAndGranularSurfacesHaveBoundedDepth() {
        var w=new World(12,20);
        for(int y=5;y<20;y++) for(int x=0;x<12;x++) w.set(x,y,Material.STONE);
        var c=new ExteriorConnectivity(); finish(c,w,8);
        assertEquals(255,c.brightness(6,5)); assertEquals(127,c.brightness(6,12));
        assertEquals(0,c.brightness(6,13));
        finish(c,w,4); assertEquals(127,c.brightness(6,8)); assertEquals(0,c.brightness(6,9));
        for(int y=5;y<13;y++) w.set(6,y,Material.SAND);
        finish(c,w,8); assertEquals(127,c.brightness(6,8)); assertEquals(0,c.brightness(6,9));
    }
    @Test void largeWorldWorkIsBoundedAndWorldReplacementIsNotStale() {
        var w=new World(800,401); var c=new ExteriorConnectivity(); long rev=w.mutationRevision();
        c.prepare(w,4); assertFalse(c.snapshotCurrent()); assertEquals(-1,c.brightness(1,1));
        for(int i=0;i<100 && !c.ready();i++) {
            c.prepare(w,4); assertTrue(c.scanReads()<=ExteriorConnectivity.SCAN_BUDGET);
            assertTrue(c.work()<=ExteriorConnectivity.WORK_BUDGET);
        }
        assertTrue(c.ready()); assertEquals(255,c.brightness(300,300)); assertEquals(rev,w.mutationRevision());
        var next=new World(800,401); next.set(1,0,Material.STONE);
        c.prepare(next,4); assertEquals(-1,c.brightness(1,1));
    }
    @Test void nativeFrameActuallyUsesExteriorConnectivityAndRespondsToClosure() {
        var w=new World(20,20);
        for(int y=0;y<20;y++) for(int x=0;x<20;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<3;y++) for(int x=0;x<20;x++) w.set(x,y,Material.AIR);
        for(int y=3;y<=10;y++) w.set(10,y,Material.AIR);
        for(int y=10;y<15;y++) for(int x=7;x<14;x++) w.set(x,y,Material.AIR);
        var frame=new LightingFrame(); var camera=new miningsim.app.Camera2D();
        frame.prepare(true,true,false,w,null,null,camera,40,40,4);
        assertTrue(frame.exterior().ready());
        int i=(13*frame.width()+10)*2;
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[i]));
        w.set(10,5,Material.STONE); long revision=w.mutationRevision();
        frame.prepare(true,true,false,w,null,null,camera,40,40,4);
        assertEquals(0,Byte.toUnsignedInt(frame.columns()[i]));
        assertEquals(revision,w.mutationRevision());
        var player=miningsim.player.PlayerSnapshot.standing(10.5,19);
        frame.prepare(true,true,false,w,null,player,camera,40,40,4);
        assertEquals(0,Byte.toUnsignedInt(frame.columns()[i]));
        assertNotNull(frame.source());
        var mask=frame.shadows();
        assertEquals(255,Byte.toUnsignedInt(mask.cells()[(13-mask.top())*mask.width()+10-mask.left()]));
        w.set(10,5,Material.WATER);
        frame.prepare(true,true,false,w,null,null,camera,40,40,4);
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[i]));
    }
    @Test void continuousWaterMotionDoesNotRestartAStableRegion() {
        var w=new World(800,401); w.set(20,30,Material.WATER);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        for(int i=0;i<30;i++) {
            w.swapCells(20,30,21,30); c.prepare(w,4);
            assertTrue(c.ready()); assertEquals(0,c.work());
            assertEquals(255,c.brightness(20,30));
            assertTrue(c.scanReads()<=ExteriorConnectivity.SCAN_BUDGET);
        }
    }
    @Test void closingEntranceImmediatelyHidesUnverifiedInteriorButKeepsDirectSky() {
        var w=new World(800,401);
        for(int x=0;x<800;x++) if(x!=400) w.set(x,100,Material.STONE);
        var frame=new LightingFrame(); var camera=new miningsim.app.Camera2D();
        camera.restore(new miningsim.app.Camera2D.View(350,0,2));
        for(int i=0;i<100 && (i==0 || !frame.exterior().ready());i++)
            frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertTrue(frame.exterior().ready());
        int cave=((200-frame.diffuse().top())*frame.width()+400-frame.left())*2;
        int sky=((10-frame.diffuse().top())*frame.width()+390-frame.left())*2;
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[cave]));
        w.set(400,100,Material.STONE);
        frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertEquals(0,Byte.toUnsignedInt(frame.columns()[cave]));
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[sky]));
        for(int i=0;i<100 && !frame.exterior().ready();i++)
            frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertTrue(frame.exterior().ready()); assertEquals(0,Byte.toUnsignedInt(frame.columns()[cave]));
    }
    @Test void diagonalContactDoesNotConnectRegions() {
        var w=new World(3,3);
        for(int y=0;y<3;y++) for(int x=0;x<3;x++) w.set(x,y,Material.STONE);
        w.set(0,0,Material.AIR); w.set(1,1,Material.AIR);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        assertEquals(0,c.brightness(1,1));
        w.set(1,0,Material.WATER); finish(c,w,4);
        assertEquals(255,c.brightness(1,1));
    }
    @Test void oversizedWorldIsRejectedBeforeAllocationOrMutation() {
        var w=new World(4096,1025); var c=new ExteriorConnectivity();
        assertThrows(IllegalStateException.class,()->c.prepare(w,4));
        assertEquals(0,w.mutationRevision());
    }
    @Test void openCanopyIsDaylightAndSavedWorldIsReclassified() throws Exception {
        var w=new World(24,24);
        for(int x=5;x<19;x++) w.set(x,5,Material.STONE);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        assertEquals(255,c.brightness(12,6));
        var out=new java.io.ByteArrayOutputStream(); miningsim.persistence.WorldIO.write(w,out);
        var loaded=miningsim.persistence.WorldIO.read(new java.io.ByteArrayInputStream(out.toByteArray()));
        finish(c,loaded,4); assertEquals(255,c.brightness(12,6));
    }
    @Test void closingOneOfTwoEntrancesDoesNotMakeCavityPermanentlyDark() {
        var w=new World(20,20);
        for(int y=0;y<20;y++) for(int x=0;x<20;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<3;y++) for(int x=0;x<20;x++) w.set(x,y,Material.AIR);
        for(int y=3;y<=10;y++) { w.set(8,y,Material.AIR); w.set(12,y,Material.AIR); }
        for(int y=10;y<15;y++) for(int x=7;x<14;x++) w.set(x,y,Material.AIR);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        w.set(8,5,Material.STONE); finish(c,w,4); assertEquals(255,c.brightness(10,13));
        w.set(12,5,Material.STONE); finish(c,w,4); assertEquals(0,c.brightness(10,13));
    }
}
