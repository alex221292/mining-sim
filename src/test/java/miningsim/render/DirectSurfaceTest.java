package miningsim.render;

import java.util.concurrent.atomic.AtomicLong;
import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DirectSurfaceTest {
    @Test void wideSurfaceRemainsProvenDuringContinuousSandMovement() {
        var world=new World(256,96);
        for(int x=0;x<256;x++) for(int y=32;y<40;y++) world.set(x,y,Material.SAND);
        world.set(64,31,Material.SAND);
        var clock=new AtomicLong(); var f=new LightingFrame(clock::get); var c=new Camera2D();
        for(int i=0;i<300;i++) {
            clock.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,512,192,4);
            if(f.localSky().ready()==f.localSky().tileCount()) break;
        }
        assertEquals(f.localSky().tileCount(),f.localSky().ready());
        boolean pending=false;
        for(int frame=0;frame<50;frame++) {
            world.swapCells(64,31,65,31);
            long rev=world.mutationRevision(); clock.addAndGet(20_000_000L);
            f.prepare(true,false,false,world,null,null,c,512,192,4);
            pending|=f.localSky().ready()<f.localSky().tileCount();
            for(int x=48;x<80;x++) {
                if(x==64 || x==65) continue;
                assertTrue(f.sky().ready(x)); assertEquals(32,f.sky().firstOpaque(x));
                int i=((32-f.diffuse().top())*f.width()+x-f.left())*2;
                assertEquals(255,Byte.toUnsignedInt(f.columns()[i]),"proven surface x="+x+" frame="+frame);
                assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[i]),"displayed surface x="+x+" frame="+frame);
            }
            assertEquals(rev,world.mutationRevision());
        }
        assertTrue(pending);
    }
    @Test void sandAndRockDepthRemainProvenAcrossPendingTilesAtBothBlockSizes() {
        for(int size:new int[]{4,8}) {
            var world=new World(256,96);
            for(int x=0;x<256;x++) for(int y=32;y<44;y++)
                world.set(x,y,x%2==0?Material.SAND:Material.STONE);
            world.set(64,31,Material.SAND);
            var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
            for(int i=0;i<300;i++) {
                time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,512,192,size);
                if(f.localSky().ready()==f.localSky().tileCount()) break;
            }
            boolean pending=false;
            for(int frame=0;frame<30;frame++) {
                world.swapCells(64,31,65,31); long revision=world.mutationRevision();
                time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,512,192,size);
                pending|=f.localSky().ready()<f.localSky().tileCount();
                for(int x=48;x<80;x++) {
                    if(x==64 || x==65) continue;
                    int depth=x%2==0?4:size;
                    for(int d=0;d<depth;d++) {
                        int i=((32+d-f.diffuse().top())*f.width()+x-f.left())*2;
                        int floor=SurfaceReadability.intensity(d,depth);
                        assertTrue(Byte.toUnsignedInt(f.columns()[i])>=floor);
                        assertTrue(Byte.toUnsignedInt(f.displayColumns()[i])>=floor);
                        assertEquals(255,Byte.toUnsignedInt(f.columns()[i+1]));
                    }
                }
                assertTrue(f.localSky().validationReads()<=LocalSky.VALIDATION_BUDGET);
                assertTrue(f.localSky().surfaceReads()<=LocalSky.SURFACE_READ_BUDGET);
                assertTrue(f.localSky().calculations()<=LocalSky.FAST_BUDGET+1);
                assertEquals(revision,world.mutationRevision());
            }
            assertTrue(pending);
        }
    }
    @Test void directLayerStopsAtAChangeOfFormAndDoesNotLightAirBehind() {
        var world=new World(1,24);
        for(int y=2;y<5;y++) world.set(0,y,Material.SAND);
        for(int y=5;y<17;y++) world.set(0,y,Material.STONE);
        var f=new LightingFrame(); var c=new Camera2D();
        for(int i=0;i<20;i++) f.prepare(true,false,false,world,null,null,c,2,48,8);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[2*2]));
        assertEquals(170,Byte.toUnsignedInt(f.columns()[4*2]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[5*2]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[17*2]));
    }
    @Test void unknownAndChangedColumnCannotPublishOldSurfaceAsProof() {
        var world=new World(1,1200); world.set(0,1,Material.SAND); world.set(0,900,Material.STONE);
        var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
        for(int i=0;i<10;i++) f.prepare(true,false,false,world,null,null,c,2,30,4);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[2]));
        world.set(0,1,Material.AIR);
        f.prepare(true,false,false,world,null,null,c,2,30,4);
        assertFalse(f.sky().ready(0));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[2]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[3]));
        for(int i=0;i<10 && !f.sky().ready(0);i++) f.prepare(true,false,false,world,null,null,c,2,30,4);
        assertTrue(f.sky().ready(0)); assertEquals(900,f.sky().firstOpaque(0));
        assertEquals(255,Byte.toUnsignedInt(f.columns()[2])); // Now transparent direct sky.
        world.set(0,0,Material.STONE);
        f.prepare(true,false,false,world,null,null,c,2,30,4);
        assertEquals(0,f.sky().firstOpaque(0));
        assertEquals(255,Byte.toUnsignedInt(f.columns()[0]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[2]));
    }
    @Test void bedrockFirstFaceReceivesDirectLight() {
        var world=new World(1,16,World.Mode.BEDROCK_ENABLED);
        var f=new LightingFrame(); var c=new Camera2D();
        f.prepare(true,false,false,world,null,null,c,2,32,8);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[15*2]));
        assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[15*2]));
    }
    @Test void distantFirstObstacleChangesOutsideHaloDoNotInvalidateDeepTiles() {
        var world=new World(256,256);
        for(int x=0;x<256;x++) world.set(x,32,Material.STONE);
        world.set(64,10,Material.SAND);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(48,150,2));
        for(int i=0;i<50;i++) f.prepare(true,false,false,world,null,null,c,128,96,4);
        assertEquals(f.localSky().tileCount(),f.localSky().ready());
        for(int i=0;i<20;i++) {
            world.swapCells(64,10,65,10);
            f.prepare(true,false,false,world,null,null,c,128,96,4);
            assertEquals(f.localSky().tileCount(),f.localSky().ready());
            assertEquals(0,f.localSky().calculations());
            assertTrue(f.localSky().validationReads()<=LocalSky.VALIDATION_BUDGET);
        }
    }
    @Test void journalLossClearAndReplacementDoNotKeepAnOldDirectSurface() {
        var world=new World(64,600);
        for(int x=0;x<64;x++) world.set(x,10,Material.SAND);
        var f=new LightingFrame(); var c=new Camera2D();
        for(int i=0;i<30;i++) f.prepare(true,false,false,world,null,null,c,128,100,4);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[(10*f.width()+20)*2]));
        for(int i=0;i<=world.materialJournalCapacity();i++) world.set(0,0,i%2==0?Material.WATER:Material.AIR);
        for(int x=0;x<64;x++) world.set(x,0,Material.STONE);
        f.prepare(true,false,false,world,null,null,c,128,100,4);
        assertEquals(1,f.sky().resyncs());
        assertEquals(0,Byte.toUnsignedInt(f.columns()[(10*f.width()+20)*2]));
        world.clear(); f.prepare(true,false,false,world,null,null,c,128,100,4);
        assertFalse(f.sky().ready(20));
        for(int i=0;i<10 && !f.sky().ready(20);i++) f.prepare(true,false,false,world,null,null,c,128,100,4);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[(10*f.width()+20)*2]));
        var replacement=new World(64,600);
        for(int x=0;x<64;x++) replacement.set(x,0,Material.STONE);
        f.prepare(true,false,false,replacement,null,null,c,128,100,4);
        assertEquals(0,Byte.toUnsignedInt(f.columns()[(10*f.width()+20)*2]));
    }
    @Test void newlyExposedSurfaceStillTransitionsSmoothly() {
        var world=new World(32,32);
        for(int x=0;x<32;x++) { world.set(x,0,Material.STONE); world.set(x,10,Material.SAND); }
        var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
        for(int i=0;i<60;i++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,64,64,4); }
        int i=(10*f.width()+16)*2;
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[i]));
        world.set(16,0,Material.AIR);
        f.prepare(true,false,false,world,null,null,c,64,64,4);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[i]));
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[i]));
        time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,64,64,4);
        int shown=Byte.toUnsignedInt(f.displayColumns()[i]);
        assertTrue(shown>0 && shown<255);
    }
    @Test void actualRoofRemovesProofAndAfterglowEventuallyDisappears() {
        var world=new World(32,32);
        for(int x=0;x<32;x++) world.set(x,10,Material.SAND);
        var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
        for(int i=0;i<60;i++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,64,64,4); }
        int i=(10*f.width()+16)*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[i]));
        for(int x=0;x<32;x++) world.set(x,0,Material.STONE);
        f.prepare(true,false,false,world,null,null,c,64,64,4);
        assertEquals(0,Byte.toUnsignedInt(f.columns()[i]));
        assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[i]));
        for(int n=0;n<60;n++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,64,64,4); }
        assertEquals(0,Byte.toUnsignedInt(f.columns()[i]));
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[i]));
    }
}
