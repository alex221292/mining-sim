package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalSkyTest {
    @Test void pureExcavationKeepsProvenDiffuseAirAndUnchangedFaceWhileTilesArePending() {
        var w=LocalSkyBenchmark.cave(); var clock=new java.util.concurrent.atomic.AtomicLong();
        var f=new LightingFrame(clock::get); var c=new Camera2D(); c.restore(new Camera2D.View(16,16,2));
        for(int n=0;n<240;n++) { clock.addAndGet(20_000_000); f.prepare(true,false,false,w,null,null,c,704,416,4); }
        int[] points={index(f,181,145),index(f,184,145),index(f,176,152),index(f,170,145)};
        int[] old=java.util.Arrays.stream(points).map(i->Byte.toUnsignedInt(f.columns()[i])).toArray();
        for(int v:old) assertTrue(v>0);
        boolean pending=false;
        for(int n=0;n<42;n++) {
            if(n<20) w.set(LocalSkyBenchmark.WALL,120+n,Material.AIR);
            long rev=w.mutationRevision(); clock.addAndGet(20_000_000);
            f.prepare(true,false,false,w,null,null,c,704,416,4);
            pending|=f.localSky().ready()<f.localSky().tileCount();
            for(int j=0;j<points.length;j++) {
                assertTrue(Byte.toUnsignedInt(f.columns()[points[j]])>=old[j],"proof sample "+j+" frame "+n);
                assertTrue(Byte.toUnsignedInt(f.displayColumns()[points[j]])>=old[j],"display sample "+j+" frame "+n);
            }
            assertEquals(rev,w.mutationRevision());
        }
        assertTrue(pending);
        // A closure in the same journal batch as an excavation must not use the old floor.
        w.set(LocalSkyBenchmark.WALL,140,Material.AIR);
        w.set(LocalSkyBenchmark.SHAFT,48,Material.STONE);
        f.prepare(true,false,false,w,null,null,c,704,416,4);
        for(int p:points) assertEquals(0,Byte.toUnsignedInt(f.columns()[p]));
        assertTrue(Byte.toUnsignedInt(f.displayColumns()[points[0]])>0);
        for(int n=0;n<40;n++) { clock.addAndGet(20_000_000); f.prepare(true,false,false,w,null,null,c,704,416,4); }
        for(int p:points) assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[p]));
        w.set(LocalSkyBenchmark.SHAFT,48,Material.AIR);
        for(int n=0;n<90;n++) { clock.addAndGet(20_000_000); f.prepare(true,false,false,w,null,null,c,704,416,4); }
        for(int p:points) assertTrue(Byte.toUnsignedInt(f.displayColumns()[p])>0);
        assertTrue(f.localSky().retainedReads()<=LocalSky.RETAIN_READ_BUDGET);
    }

    private static int index(LightingFrame f,int x,int y) { return ((y-f.diffuse().top())*f.width()+x-f.left())*2; }
    private static void finish(LightingFrame f,World w,Camera2D camera,int width,int height,int size) {
        for(int i=0;i<300 && (i==0 || f.localSky().ready()!=f.localSky().tileCount());i++)
            f.prepare(true,false,false,w,null,null,camera,width,height,size);
        assertEquals(f.localSky().tileCount(),f.localSky().ready());
    }
    private static int pixel(LightingFrame f,int x,int y) {
        int i=((y-f.diffuse().top())*f.width()+x-f.left())*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[i+1]));
        return Byte.toUnsignedInt(f.columns()[i]);
    }
    @Test void verticalShaftAndLinearGradientAroundCorner() {
        var w=new World(80,48);
        for(int y=0;y<48;y++) for(int x=0;x<80;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<=30;y++) w.set(5,y,Material.AIR);
        for(int x=5;x<70;x++) w.set(x,30,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D();
        finish(f,w,c,160,96,4);
        assertEquals(255,pixel(f,5,30));
        assertEquals(31*255/32,pixel(f,6,30));
        assertEquals(16*255/32,pixel(f,21,30));
        assertEquals(255/32,pixel(f,36,30));
        assertEquals(0,pixel(f,37,30));
        assertEquals(0,pixel(f,50,30));
    }
    @Test void wallAndDiagonalDoNotTransmitAndSurfaceDoesNotSeedAir() {
        var w=new World(40,40);
        for(int y=0;y<40;y++) for(int x=0;x<40;x++) w.set(x,y,Material.STONE);
        w.set(5,0,Material.AIR); w.set(6,1,Material.AIR);
        for(int y=1;y<20;y++) w.set(5,y,Material.AIR);
        for(int y=20;y<30;y++) w.set(7,y,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,80,80,8);
        assertEquals(255,pixel(f,5,19));
        assertEquals(0,pixel(f,7,20));
    }
    @Test void adjacentAirControlsSurfaceAndMaterialDepth() {
        for(int size:new int[]{4,8}) {
            var w=new World(32,32);
            for(int y=8;y<32;y++) for(int x=0;x<32;x++) w.set(x,y,Material.STONE);
            var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,64,64,size);
            assertEquals(255,pixel(f,16,8));
            assertEquals(127,pixel(f,16,8+size-1));
            assertEquals(0,pixel(f,16,8+size));
            for(int y=8;y<16;y++) w.set(16,y,Material.SAND);
            finish(f,w,c,64,64,size);
            assertEquals(127,pixel(f,16,11));
            var bedrock=new World(32,32,World.Mode.BEDROCK_ENABLED);
            finish(f,bedrock,c,64,64,size);
            assertEquals(255,pixel(f,16,31));
        }
    }
    @Test void closesFarAboveCameraAndRecoversAfterOpening() {
        var w=new World(80,180);
        for(int y=0;y<180;y++) for(int x=0;x<80;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<160;y++) w.set(40,y,Material.AIR);
        for(int x=40;x<70;x++) w.set(x,140,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(32,120,2));
        finish(f,w,c,80,60,4); int before=pixel(f,50,140); assertTrue(before>0);
        w.set(40,10,Material.STONE);
        f.prepare(true,false,false,w,null,null,c,80,60,4);
        int i=((140-f.diffuse().top())*f.width()+50-f.left())*2;
        assertEquals(0,Byte.toUnsignedInt(f.columns()[i]));
        finish(f,w,c,80,60,4); assertEquals(0,pixel(f,50,140));
        w.set(40,10,Material.AIR); finish(f,w,c,80,60,4);
        assertEquals(before,pixel(f,50,140));
    }
    @Test void cameraShiftAndTileSeamsPreserveTheSameWorldValues() {
        var w=new World(128,96);
        for(int x=0;x<128;x++) w.set(x,20,Material.STONE);
        for(int y=20;y<50;y++) w.set(63,y,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(40,25,2));
        finish(f,w,c,100,80,4);
        int a=pixel(f,63,45), b=pixel(f,64,45), d=pixel(f,79,45);
        c.restore(new Camera2D.View(50,30,2)); finish(f,w,c,100,80,4);
        assertEquals(a,pixel(f,63,45)); assertEquals(b,pixel(f,64,45)); assertEquals(d,pixel(f,79,45));
        assertEquals(255,a); assertEquals(31*255/32,b); assertEquals(16*255/32,d);
    }
    @Test void waterMotionDoesNotInvalidateReadyGradient() {
        var w=new World(64,64);
        for(int x=0;x<64;x++) w.set(x,10,Material.STONE);
        w.set(10,10,Material.AIR); w.set(12,20,Material.WATER);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,128,128,4);
        int before=pixel(f,12,20);
        for(int n=0;n<10;n++) {
            w.swapCells(12,20,13,20);
            f.prepare(true,false,false,w,null,null,c,128,128,4);
            assertEquals(f.localSky().tileCount(),f.localSky().ready());
            assertEquals(before,pixel(f,12,20));
            assertEquals(0,f.localSky().validationReads());
        }
    }
    @Test void overflowClearAndWorldReplacementDoNotPublishStaleLight() {
        var w=new World(32,32);
        for(int x=0;x<32;x++) if(x!=10) w.set(x,5,Material.STONE);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,64,64,4);
        assertEquals(255,pixel(f,10,20));
        f.prepare(false,false,false,w,null,null,c,64,64,4);
        for(int i=0;i<=w.materialJournalCapacity();i++) w.set(0,0,i%2==0?Material.WATER:Material.AIR);
        w.set(10,5,Material.STONE);
        f.prepare(true,false,false,w,null,null,c,64,64,4);
        int i=((20-f.diffuse().top())*f.width()+10-f.left())*2;
        assertEquals(0,Byte.toUnsignedInt(f.columns()[i]));
        finish(f,w,c,64,64,4); assertEquals(0,pixel(f,10,20));
        w.clear(); finish(f,w,c,64,64,4); assertEquals(255,pixel(f,10,20));
        var replacement=new World(32,32);
        for(int x=0;x<32;x++) replacement.set(x,5,Material.STONE);
        finish(f,replacement,c,64,64,4); assertEquals(0,pixel(f,10,20));
    }
    @Test void incompleteColumnsRemainUnknownAndBudgetsStayBounded() {
        var w=new World(80,1000);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(10,800,2));
        f.prepare(true,false,false,w,null,null,c,80,100,4);
        assertTrue(f.localSky().ready()<f.localSky().tileCount());
        assertTrue(f.sky().reads()<=SkyLightColumns.CELL_BUDGET);
        for(int n=0;n<20;n++) {
            f.prepare(true,false,false,w,null,null,c,80,100,4);
            assertTrue(f.localSky().calculations()<=LocalSky.FAST_BUDGET+1);
            assertTrue(f.localSky().validationReads()<=LocalSky.VALIDATION_BUDGET);
            assertTrue(f.localSky().cachedTileCount()<=LocalSky.MAX_CACHE);
        }
        assertEquals(f.localSky().tileCount(),f.localSky().ready());
        assertEquals(255,pixel(f,20,820));
    }
    @Test void twoEntrancesChooseTheBrighterPathAndCloseIndependently() {
        var w=new World(80,48);
        for(int y=0;y<48;y++) for(int x=0;x<80;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<=30;y++) { w.set(5,y,Material.AIR); w.set(35,y,Material.AIR); }
        for(int x=5;x<=35;x++) w.set(x,30,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,160,96,4);
        assertEquals(27*255/32,pixel(f,30,30));
        w.set(35,1,Material.STONE); finish(f,w,c,160,96,4);
        assertEquals(7*255/32,pixel(f,30,30));
        w.set(5,1,Material.STONE); finish(f,w,c,160,96,4);
        assertEquals(0,pixel(f,30,30));
    }
    @Test void nearCaveAirIlluminatesTheWallAtItsOwnIntensity() {
        var w=new World(64,48);
        for(int y=0;y<48;y++) for(int x=0;x<64;x++) w.set(x,y,Material.STONE);
        for(int y=0;y<=20;y++) w.set(5,y,Material.AIR);
        for(int x=5;x<=25;x++) w.set(x,20,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,128,96,4);
        int air=22*255/32;
        assertEquals(air,pixel(f,15,20));
        assertEquals(air,pixel(f,15,21));
        assertEquals(air*127/255,pixel(f,15,24));
        assertEquals(0,pixel(f,15,25));
    }
    @Test void opacityFormChangesInvalidateEvenWithoutTransparencyChange() {
        var w=new World(32,32);
        for(int y=8;y<32;y++) for(int x=0;x<32;x++) w.set(x,y,Material.STONE);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,64,64,8);
        assertTrue(pixel(f,16,12)>0);
        for(int y=8;y<16;y++) w.set(16,y,Material.SAND);
        finish(f,w,c,64,64,8);
        assertEquals(0,pixel(f,16,12));
    }
    @Test void topBoundaryLightsOpaqueFaceWithoutBecomingAnAirSource() {
        var w=new World(16,16);
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) w.set(x,y,Material.STONE);
        for(int x=0;x<16;x++) w.set(x,5,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); finish(f,w,c,32,32,4);
        assertEquals(255,pixel(f,8,0)); assertEquals(127,pixel(f,8,3));
        assertEquals(0,pixel(f,8,4)); assertEquals(0,pixel(f,8,5));
    }
    @Test void unsupportedWidthIsRejectedWithoutWorldMutation() {
        var w=new World(4097,2); var f=new LightingFrame(); var c=new Camera2D();
        long revision=w.mutationRevision();
        assertThrows(IllegalStateException.class,()->f.prepare(true,false,false,w,null,null,c,32,4,4));
        assertEquals(revision,w.mutationRevision());
    }
    @Test void largerThanHistoricalWorldLimitNeedsOnlyLocalTiles() {
        var w=new World(4096,1025); var f=new LightingFrame(); var c=new Camera2D();
        c.restore(new Camera2D.View(2000,500,2));
        long revision=w.mutationRevision();
        finish(f,w,c,64,64,4);
        assertEquals(255,pixel(f,2010,510));
        assertTrue(f.localSky().cachedTileCount()<100);
        assertEquals(revision,w.mutationRevision());
    }
    @Test void excessiveViewportIsRejectedWithoutMutatingWorld() {
        var w=new World(1024,1024); var f=new LightingFrame(); var c=new Camera2D();
        long revision=w.mutationRevision();
        assertThrows(IllegalStateException.class,()->f.prepare(true,false,false,w,null,null,c,2048,2048,4));
        assertEquals(revision,w.mutationRevision());
    }
    @Test void stableTilesProgressWhileAnotherColumnChanges() {
        var w=new World(160,96);
        for(int x=0;x<160;x++) w.set(x,20,Material.STONE);
        for(int x=5;x<160;x+=20) w.set(x,20,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D();
        for(int n=0;n<100;n++) {
            w.set(5,20,n%2==0?Material.STONE:Material.AIR);
            f.prepare(true,false,false,w,null,null,c,320,192,4);
            assertTrue(f.localSky().validationReads()<=LocalSky.VALIDATION_BUDGET);
        }
        assertTrue(f.localSky().ready()>0);
        assertTrue(pixel(f,145,50)>0);
    }
    @Test void unknownProofCannotSeedAndIndependentProofCanRecover() {
        var w=new World(4,4); var sky=new LocalSky(); byte[] pixels=new byte[32];
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError("Unknown proof was used"); }
        };
        sky.prepare(w,unknown,0,0,4,4,pixels,4);
        assertEquals(0,sky.ready());
        for(byte b:pixels) assertEquals(0,b);
        DirectSkyProof known=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return w.height(); }
        };
        sky.prepare(w,known,0,0,4,4,pixels,4);
        assertEquals(1,sky.ready());
        assertEquals(255,Byte.toUnsignedInt(pixels[0]));
    }
}
