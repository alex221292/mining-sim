package miningsim.render;

import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DiffuseSkyTest {
    private static void finish(DiffuseSky sky, World w) {
        for (int i=0;i<100 && (i==0 || sky.ready()<sky.tileCount());i++) sky.prepare(w,0,0,w.width(),w.height());
        assertEquals(sky.tileCount(),sky.ready());
    }
    private static int light(DiffuseSky sky, int x, int y) {
        int i=((y-sky.top())*sky.width()+x-sky.left())*2;
        assertEquals(255,Byte.toUnsignedInt(sky.pixels()[i+1]));
        return Byte.toUnsignedInt(sky.pixels()[i]);
    }
    @Test void surfaceShaftAndThickWall() {
        var w=new World(64,64);
        for(int y=10;y<64;y++) for(int x=0;x<64;x++) w.set(x,y,Material.STONE);
        for(int y=30;y<55;y++) for(int x=5;x<60;x++) w.set(x,y,Material.AIR);
        for(int y=10;y<31;y++) for(int x=30;x<34;x++) w.set(x,y,Material.AIR);
        var sky=new DiffuseSky(); finish(sky,w);
        assertEquals(255,light(sky,8,10));
        assertTrue(light(sky,8,11)>light(sky,8,12));
        assertTrue(light(sky,8,12)>light(sky,8,13));
        assertEquals(0,light(sky,8,14));
        assertEquals(255,light(sky,30,29));
        assertTrue(light(sky,35,30)>0); assertEquals(0,light(sky,53,30));
        w.set(31,10,Material.STONE); sky.prepare(w,0,0,64,64);
        assertTrue(sky.ready()<sky.tileCount());
        finish(sky,w);
        w.set(31,10,Material.AIR); finish(sky,w);
        assertEquals(255,light(sky,31,29));
    }
    @Test void solidFiveCellRoofBlocksLightFromReachingAirBehindIt() {
        var w=new World(32,24);
        for(int y=5;y<10;y++) for(int x=0;x<32;x++) w.set(x,y,Material.STONE);
        var sky=new DiffuseSky(); finish(sky,w);
        assertEquals(0,light(sky,16,10));
        for(int x=0;x<32;x++) w.set(x,9,Material.AIR);
        finish(sky,w); assertTrue(light(sky,16,9)>0);
    }
    @Test void safeUnknownAndRecoveryDuringChanges() {
        var w=new World(64,64); var sky=new DiffuseSky();
        for(int i=0;i<20;i++) {
            w.set(0,20,(i%2==0)?Material.SAND:Material.AIR);
            sky.prepare(w,0,0,64,64);
            assertTrue(sky.calculations()<=DiffuseSky.FAST_BUDGET+1);
            assertTrue(sky.ready()<=sky.tileCount());
        }
        assertTrue(sky.ready()>0); finish(sky,w);
        var old=sky.pixels(); sky.prepare(w,0,0,64,64); assertSame(old,sky.pixels());
        var replacement=new World(64,64); replacement.set(0,0,Material.STONE);
        sky.prepare(replacement,0,0,64,64); assertTrue(sky.ready()<sky.tileCount());
        finish(sky,replacement); assertTrue(light(sky,0,1)<255);
    }
    @Test void sandboxFloorAndPlayerDarkness() {
        assertEquals(0,ExperimentalLighting.channel(0,0,1,false));
        assertEquals(.15,ExperimentalLighting.channel(0,0,1,true));
        assertEquals(.45,ExperimentalLighting.channel(0,.5,.6,true),1e-12);
        assertEquals(1,ExperimentalLighting.channel(1,.5,.6,true));
    }
    @Test void offscreenChangesInvalidateNeighboringTilesAcrossChunkSeam() {
        var w=new World(128,96);
        for(int y=8;y<96;y++) for(int x=0;x<128;x++) w.set(x,y,Material.STONE);
        for(int y=25;y<80;y++) for(int x=45;x<85;x++) w.set(x,y,Material.AIR);
        for(int y=8;y<26;y++) w.set(63,y,Material.AIR);
        var sky=new DiffuseSky();
        for(int i=0;i<30;i++) sky.prepare(w,64,28,80,40);
        int lit=light(sky,65,30); assertTrue(lit>0);
        w.set(63,8,Material.STONE);
        sky.prepare(w,64,28,80,40);
        assertTrue(sky.ready()<sky.tileCount());
        for(int i=0;i<30;i++) sky.prepare(w,64,28,80,40);
        assertTrue(light(sky,65,30)<lit);
        w.set(63,8,Material.AIR);
        for(int i=0;i<30;i++) sky.prepare(w,64,28,80,40);
        assertEquals(lit,light(sky,65,30));
    }
    @Test void operationLimitAndWideWorldFailWithoutMutatingWorld() {
        var w=new World(1024,1024); var sky=new DiffuseSky();
        assertThrows(IllegalStateException.class,()->sky.prepare(w,0,0,1024,1024));
        assertEquals(0,w.mutationRevision());
        var wide=new World(4097,1);
        assertThrows(IllegalStateException.class,()->sky.prepare(wide,0,0,1,1));
        assertEquals(0,wide.mutationRevision());
    }
    @Test void fallingMaterialAndLoadingRecomputeActualLight() throws Exception {
        var w=new World(32,64);
        for(int y=5;y<64;y++) for(int x=0;x<32;x++) w.set(x,y,Material.STONE);
        for(int y=5;y<50;y++) w.set(16,y,Material.AIR);
        w.set(16,5,Material.SAND);
        var sky=new DiffuseSky(); finish(sky,w);
        int before=light(sky,16,6);
        new miningsim.simulation.Simulation(w,123).step();
        finish(sky,w); assertTrue(light(sky,16,6)>before);
        var out=new java.io.ByteArrayOutputStream(); miningsim.persistence.WorldIO.write(w,out);
        var loaded=miningsim.persistence.WorldIO.read(new java.io.ByteArrayInputStream(out.toByteArray()));
        sky.prepare(loaded,0,0,32,64); assertTrue(sky.ready()<sky.tileCount());
        finish(sky,loaded); assertEquals(255,light(sky,16,6));
    }
    @Test void changingViewportDoesNotShiftWorldLight() {
        var w=new World(96,64);
        for(int x=0;x<96;x++) for(int y=10;y<64;y++) w.set(x,y,Material.STONE);
        for(int y=10;y<35;y++) w.set(48,y,Material.AIR);
        var sky=new DiffuseSky();
        for(int i=0;i<30;i++) sky.prepare(w,32,8,64,40);
        int value=light(sky,48,30);
        for(int i=0;i<30;i++) sky.prepare(w,40,16,72,48);
        assertEquals(value,light(sky,48,30));
    }
    @Test void returningCameraReusesOffscreenReadyTiles() {
        var w=new World(64,64);
        for(int x=0;x<64;x++) w.set(x,16,Material.STONE);
        var sky=new DiffuseSky(); finish(sky,w);
        int value=light(sky,40,30);
        sky.prepare(w,0,0,16,16);
        sky.prepare(w,0,0,64,64);
        assertEquals(sky.tileCount(),sky.ready());
        assertEquals(0,sky.calculations()); assertEquals(value,light(sky,40,30));
    }
    @Test void broadViewCompletesSimpleSkyAndDeepTilesWithoutWaitingForEveryDiffuseTile() {
        var w=new World(800,401,World.Mode.BEDROCK_ENABLED);
        for(int x=0;x<800;x++) w.set(x,160,Material.STONE);
        var sky=new DiffuseSky();
        for(int i=0;i<20;i++) sky.prepare(w,0,0,800,400);
        assertTrue(sky.ready()>1000, "open sky and deep tiles should be prepared promptly");
        assertEquals(255,light(sky,300,20)); assertEquals(0,light(sky,300,320));
        w.set(300,350,Material.SAND);
        sky.prepare(w,0,0,800,400);
        assertEquals(255,light(sky,300,20)); assertEquals(0,light(sky,300,320));
        for(int i=0;i<200 && sky.ready()<sky.tileCount();i++) sky.prepare(w,0,0,800,400);
        assertEquals(sky.tileCount(),sky.ready());
    }
    @Test void unrelatedDeepChangeDoesNotInvalidateReadySurfaceTiles() {
        var w=new World(64,256);
        for(int x=0;x<64;x++) w.set(x,16,Material.STONE);
        var sky=new DiffuseSky();
        for(int i=0;i<60;i++) sky.prepare(w,16,16,32,48);
        assertEquals(sky.tileCount(),sky.ready());
        int original=light(sky,20,20);
        w.set(20,200,Material.SAND);
        sky.prepare(w,16,16,32,48);
        assertEquals(sky.tileCount(),sky.ready()); assertEquals(0,sky.calculations());
        assertEquals(original,light(sky,20,20));
        assertTrue(sky.validationReads()<=DiffuseSky.VALIDATION_BUDGET);
        w.set(20,25,Material.STONE); sky.prepare(w,16,16,32,48);
        assertTrue(sky.ready()<sky.tileCount());
        for(int i=0;i<60;i++) sky.prepare(w,16,16,32,48);
        assertEquals(sky.tileCount(),sky.ready());
    }
    @Test void retainedCacheEvictsOnlyOutsideTheVisibleAreaWithinBound() {
        var w=new World(4096,401); var sky=new DiffuseSky();
        for(int x=0;x<4096;x+=1024) for(int frame=0;frame<12;frame++)
            sky.prepare(w,x,0,x+1024,240);
        assertTrue(sky.cachedTileCount()<=DiffuseSky.MAX_CACHED_TILES);
        for(int frame=0;frame<12;frame++) sky.prepare(w,0,240,1024,400);
        assertTrue(sky.cachedTileCount()<=DiffuseSky.MAX_CACHED_TILES);
        for(int frame=0;frame<12;frame++) sky.prepare(w,0,0,1024,240);
        assertEquals(sky.tileCount(),sky.ready()); assertEquals(255,light(sky,5,5));
    }
    @Test void surfaceReadabilityMatchesBlockSizeAndNeverBecomesPropagation() {
        var w=new World(32,24);
        for(int y=5;y<13;y++) for(int x=0;x<32;x++) w.set(x,y,Material.STONE);
        var sky=new DiffuseSky();
        for(int i=0;i<30;i++) sky.prepare(w,0,0,32,24,4);
        assertEquals(255,light(sky,16,5));
        assertEquals(212,light(sky,16,6));
        assertEquals(170,light(sky,16,7));
        assertEquals(127,light(sky,16,8));
        assertEquals(0,light(sky,16,9));
        sky.prepare(w,0,0,32,24,8);
        assertEquals(0,sky.calculations());
        assertEquals(127,light(sky,16,12)); assertEquals(0,light(sky,16,13));
        for(int y=5;y<13;y++) w.set(16,y,Material.SAND);
        for(int i=0;i<30;i++) sky.prepare(w,0,0,32,24,8);
        assertEquals(127,light(sky,16,8)); assertEquals(0,light(sky,16,9));
        for(int y=9;y<13;y++) w.set(16,y,Material.AIR);
        for(int i=0;i<30;i++) sky.prepare(w,0,0,32,24,8);
        int airLight=light(sky,16,9);
        sky.prepare(w,0,0,32,24,4);
        assertEquals(airLight,light(sky,16,9));
    }
    @Test void allGranularMaterialsReceiveTheSameFourCellTreatment() {
        for(var material:Material.values()) {
            if(material.category()!=Material.Category.GRANULAR) continue;
            var w=new World(8,16);
            for(int y=4;y<12;y++) for(int x=0;x<8;x++) w.set(x,y,material);
            var sky=new DiffuseSky();
            for(int i=0;i<10;i++) sky.prepare(w,0,0,8,16,8);
            assertEquals(255,light(sky,4,4),material.name());
            assertEquals(127,light(sky,4,7),material.name());
            assertEquals(0,light(sky,4,8),material.name());
        }
    }
}
