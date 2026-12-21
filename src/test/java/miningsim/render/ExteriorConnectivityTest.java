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
    @Test void nativeFrameUsesLocalSkyAndRespondsToClosure() {
        var w=new World(20,20);
        for(int y=0;y<20;y++) for(int x=0;x<20;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<3;y++) for(int x=0;x<20;x++) w.set(x,y,Material.AIR);
        for(int y=3;y<=10;y++) w.set(10,y,Material.AIR);
        for(int y=10;y<15;y++) for(int x=7;x<14;x++) w.set(x,y,Material.AIR);
        var frame=new LightingFrame(); var camera=new miningsim.app.Camera2D();
        frame.prepare(true,true,false,w,null,null,camera,40,40,4);
        for(int n=0;n<20 && frame.localSky().ready()<frame.localSky().tileCount();n++) frame.prepare(true,true,false,w,null,null,camera,40,40,4);
        assertEquals(frame.localSky().tileCount(),frame.localSky().ready());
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
        for(int n=0;n<20 && frame.localSky().ready()<frame.localSky().tileCount();n++) frame.prepare(true,true,false,w,null,null,camera,40,40,4);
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
        for(int i=0;i<200 && (i==0 || frame.localSky().ready()<frame.localSky().tileCount());i++)
            frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertEquals(frame.localSky().tileCount(),frame.localSky().ready());
        int cave=((200-frame.diffuse().top())*frame.width()+400-frame.left())*2;
        int sky=((10-frame.diffuse().top())*frame.width()+390-frame.left())*2;
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[cave]));
        w.set(400,100,Material.STONE);
        frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertEquals(0,Byte.toUnsignedInt(frame.columns()[cave]));
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[sky]));
        for(int i=0;i<200 && frame.localSky().ready()<frame.localSky().tileCount();i++)
            frame.prepare(true,false,false,w,null,null,camera,200,500,4);
        assertEquals(frame.localSky().tileCount(),frame.localSky().ready()); assertEquals(0,Byte.toUnsignedInt(frame.columns()[cave]));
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
    @Test void wideSurfaceRemainsReadyDuringContinuousWaterEdits() {
        var w=new World(800,401,World.Mode.BEDROCK_ENABLED);
        for(int x=0;x<800;x++) w.set(x,70,Material.WATER);
        var frame=new LightingFrame(); var camera=new miningsim.app.Camera2D();
        for(int tick=0;tick<100;tick++) {
            Material next=(tick%2==0)?Material.AIR:Material.WATER;
            for(int x=0;x<800;x++) w.set(x,70,next);
            frame.prepare(true,false,false,w,null,null,camera,1600,800,4);
        }
        assertEquals(frame.localSky().tileCount(),frame.localSky().ready());
        assertEquals(800,frame.sky().readyCount());
        assertEquals(0,frame.sky().reads());
        int index=(60*frame.width()+400)*2;
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[index]));
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[index+1]));
    }
    @Test void journalOverflowNeverPublishesStaleDaylight() {
        var w=new World(800,401);
        for(int x=0;x<800;x++) if(x!=400) w.set(x,100,Material.STONE);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        var sky=new SkyLightColumns();
        for(int i=0;i<20 && (i==0 || !sky.ready(400));i++) sky.prepare(w,0,800);
        assertTrue(sky.ready(400)); assertEquals(401,sky.firstOpaque(400));
        for(int i=0;i<=w.materialJournalCapacity();i++) w.set(10,10,(i%2==0)?Material.WATER:Material.AIR);
        w.set(400,100,Material.STONE);
        c.prepare(w,4); sky.prepare(w,0,800);
        assertEquals(1,c.resyncs()); assertEquals(1,sky.resyncs());
        assertNotEquals(255,c.brightness(400,200));
        for(int i=0;i<100 && !c.ready();i++) c.prepare(w,4);
        assertTrue(c.ready()); assertEquals(0,c.brightness(400,200));
        for(int i=0;i<20 && !sky.ready(400);i++) sky.prepare(w,0,800);
        assertTrue(sky.ready(400)); assertEquals(100,sky.firstOpaque(400));
    }
    @Test void editsDuringPartialInitialColumnScanDoNotProduceStaleSnapshot() {
        var w=new World(1,262_145); var c=new ExteriorConnectivity(); var sky=new SkyLightColumns();
        c.prepare(w,4); sky.prepare(w,0,1);
        assertFalse(c.snapshotCurrent()); assertFalse(sky.ready(0));
        w.set(0,100,Material.STONE); w.set(0,200_000,Material.STONE);
        c.prepare(w,4); sky.prepare(w,0,1);
        assertTrue(sky.ready(0)); assertEquals(100,sky.firstOpaque(0));
        for(int i=0;i<100 && !c.ready();i++) c.prepare(w,4);
        assertTrue(c.ready()); assertEquals(255,c.brightness(0,100));
        assertEquals(0,c.brightness(0,200_001));
    }
    @Test void continuouslyChangingEntranceNeverRestoresStaleDaylight() {
        var w=new World(800,401);
        for(int x=0;x<800;x++) if(x!=400) w.set(x,100,Material.STONE);
        var c=new ExteriorConnectivity();
        for(int i=0;i<30;i++) {
            w.set(400,100,i%2==0?Material.STONE:Material.AIR);
            c.prepare(w,4);
            if(i%2==0) assertNotEquals(255,c.brightness(400,200));
        }
        w.set(400,100,Material.STONE); finish(c,w,4);
        assertEquals(0,c.brightness(400,200));
    }
    @Test void reenabledLightingRecoversSafelyIfJournalOverflowsWhileOff() {
        var w=new World(20,20);
        for(int x=0;x<20;x++) if(x!=10) w.set(x,5,Material.STONE);
        var frame=new LightingFrame(); var camera=new miningsim.app.Camera2D();
        frame.prepare(true,false,false,w,null,null,camera,40,40,4);
        int cave=(15*frame.width()+10)*2;
        assertEquals(255,Byte.toUnsignedInt(frame.columns()[cave]));
        frame.prepare(false,false,false,w,null,null,camera,40,40,4);
        for(int i=0;i<=w.materialJournalCapacity();i++) w.set(0,0,i%2==0?Material.WATER:Material.AIR);
        w.set(10,5,Material.STONE);
        frame.prepare(true,false,false,w,null,null,camera,40,40,4);
        assertEquals(1,frame.sky().resyncs());
        assertEquals(0,Byte.toUnsignedInt(frame.columns()[cave]));
    }
    @Test void clearMarkerForcesSafeResnapshotForBothConsumers() {
        var w=new World(64,64);
        for(int x=0;x<64;x++) w.set(x,20,Material.STONE);
        var c=new ExteriorConnectivity(); finish(c,w,4);
        var sky=new SkyLightColumns(); sky.prepare(w,0,64);
        assertEquals(0,c.brightness(30,40)); assertEquals(20,sky.firstOpaque(30));
        w.clear(); c.prepare(w,4); sky.prepare(w,0,64);
        assertEquals(1,c.resyncs()); assertEquals(1,sky.resyncs());
        finish(c,w,4); assertEquals(255,c.brightness(30,40));
        assertEquals(64,sky.firstOpaque(30));
    }
}
