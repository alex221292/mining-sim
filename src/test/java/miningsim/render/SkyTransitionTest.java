package miningsim.render;

import java.util.concurrent.atomic.AtomicLong;
import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkyTransitionTest {
    private static final long MS=1_000_000L;
    private static final class Scene {
        final World world=new World(64,64);
        final Camera2D camera=new Camera2D();
        final AtomicLong clock=new AtomicLong();
        final LightingFrame frame=new LightingFrame(clock::get);
        Scene() {
            for(int x=0;x<64;x++) world.set(x,5,Material.STONE);
            for(int i=0;i<80;i++) tick(20);
            assertEquals(frame.localSky().tileCount(),frame.localSky().ready());
        }
        void tick(long ms) {
            clock.addAndGet(ms*MS);
            frame.prepare(true,false,false,world,null,null,camera,128,128,4);
        }
        int index(int x,int y) { return ((y-frame.diffuse().top())*frame.width()+x-frame.left())*2; }
        int shown(int x,int y) { return Byte.toUnsignedInt(frame.displayColumns()[index(x,y)]); }
        int actual(int x,int y) { return Byte.toUnsignedInt(frame.columns()[index(x,y)]); }
    }
    @Test void openingAndClosingAreMonotoneAndEndAtTheProof() {
        var s=new Scene(); assertEquals(0,s.shown(25,20));
        s.world.set(20,5,Material.AIR);
        int previous=0; boolean intermediate=false;
        for(int i=0;i<80;i++) {
            s.tick(20); int value=s.shown(25,20);
            assertTrue(value>=previous); assertTrue(value-previous<=18);
            if(value>0 && value<215) intermediate=true;
            previous=value;
        }
        assertTrue(intermediate); assertEquals(27*255/32,previous);
        s.world.set(20,5,Material.STONE);
        previous=s.shown(25,20); intermediate=false;
        for(int i=0;i<80;i++) {
            s.tick(20); int value=s.shown(25,20);
            assertTrue(value<=previous); assertTrue(previous-value<=18);
            if(value>0 && value<215) intermediate=true;
            previous=value;
        }
        assertTrue(intermediate); assertEquals(0,previous); assertEquals(0,s.actual(25,20));
        assertEquals(0,ExperimentalLighting.channel(0,0,1,false));
        assertEquals(.15,ExperimentalLighting.channel(0,0,1,true));
    }
    @Test void repeatedEditStartsAtDisplayedBrightnessWithoutJump() {
        var s=new Scene(); s.world.set(20,5,Material.AIR);
        for(int i=0;i<12;i++) s.tick(20);
        int before=s.shown(25,20); assertTrue(before>0 && before<215);
        s.world.set(20,5,Material.STONE); s.tick(0);
        assertEquals(before,s.shown(25,20));
        s.tick(20); assertTrue(s.shown(25,20)<=before);
        for(int i=0;i<40;i++) s.tick(20);
        assertEquals(0,s.shown(25,20));
    }
    @Test void neighboringTilesPublishTogetherWhenTheyFinishWithinTheWindow() {
        var s=new Scene(); s.world.set(32,5,Material.AIR);
        for(int i=0;i<100 && (i==0 || s.frame.localSky().ready()!=s.frame.localSky().tileCount());i++) {
            s.tick(0);
            assertEquals(0,s.shown(31,20)); assertEquals(0,s.shown(32,20));
        }
        assertEquals(s.frame.localSky().tileCount(),s.frame.localSky().ready());
        s.tick(30);
        assertTrue(s.shown(31,20)>0); assertTrue(s.shown(32,20)>0);
        assertEquals(31*255/32,s.actual(31,20)); assertEquals(255,s.actual(32,20));
    }
    @Test void unknownProofExpiresAndDisplayedLightIsNeverAPropagationSource() {
        var world=new World(4,4); var sky=new LocalSky(); byte[] actual=new byte[32],shown=new byte[32];
        DirectSkyProof known=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return world.height(); }
        };
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError(); }
        };
        sky.prepare(world,known,0,0,4,4,actual,4); sky.present(0,0,4,4,actual,shown,0);
        assertEquals(255,Byte.toUnsignedInt(shown[0]));
        sky.prepare(world,unknown,0,0,4,4,actual,4); sky.present(0,0,4,4,actual,shown,0);
        assertEquals(0,Byte.toUnsignedInt(actual[0])); assertEquals(255,Byte.toUnsignedInt(shown[0]));
        sky.present(0,0,4,4,actual,shown,100*MS);
        sky.present(0,0,4,4,actual,shown,400*MS);
        assertEquals(0,Byte.toUnsignedInt(shown[0]));
        assertEquals(0,Byte.toUnsignedInt(actual[0]));
        assertEquals(0,Byte.toUnsignedInt(shown[1]));
    }
    @Test void disablingLightingAndWorldReplacementDiscardHistory() {
        var s=new Scene(); s.world.set(20,5,Material.AIR);
        for(int i=0;i<80;i++) s.tick(20);
        assertTrue(s.shown(25,20)>0);
        s.frame.prepare(false,false,false,s.world,null,null,s.camera,128,128,4);
        s.world.set(20,5,Material.STONE);
        s.tick(20); assertEquals(0,s.shown(25,20));
        var replacement=new World(64,64);
        s.frame.prepare(true,false,false,replacement,null,null,s.camera,128,128,4);
        assertEquals(255,s.shown(25,20));
    }
    @Test void closingAboveCameraFadesDirectSkyAndNeverMakesAfterglowASource() {
        for(int size:new int[]{4,8}) {
            var world=new World(80,180);
            for(int y=0;y<180;y++) for(int x=0;x<80;x++) world.set(x,y,Material.STONE);
            for(int y=0;y<160;y++) world.set(40,y,Material.AIR);
            for(int x=40;x<70;x++) world.set(x,140,Material.AIR);
            var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
            c.restore(new Camera2D.View(32,120,2));
            for(int i=0;i<80;i++) { time.addAndGet(20*MS); f.prepare(true,false,false,world,null,null,c,80,60,size); }
            int shaft=((140-f.diffuse().top())*f.width()+40-f.left())*2;
            int cave=((140-f.diffuse().top())*f.width()+50-f.left())*2;
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[shaft]));
            assertTrue(Byte.toUnsignedInt(f.displayColumns()[cave])>0);
            world.set(40,10,Material.STONE);
            f.prepare(true,false,false,world,null,null,c,80,60,size);
            assertEquals(0,Byte.toUnsignedInt(f.columns()[shaft]));
            assertEquals(0,Byte.toUnsignedInt(f.columns()[cave]));
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[shaft]));
            assertTrue(Byte.toUnsignedInt(f.displayColumns()[cave])>0);
            for(int i=0;i<50;i++) { time.addAndGet(20*MS); f.prepare(true,false,false,world,null,null,c,80,60,size); }
            assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[shaft]));
            assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[cave]));
        }
    }
    @Test void clearAndJournalOverflowResetPresentation() {
        var s=new Scene(); s.world.set(20,5,Material.AIR);
        for(int i=0;i<80;i++) s.tick(20);
        assertTrue(s.shown(25,20)>0);
        for(int i=0;i<=s.world.materialJournalCapacity();i++)
            s.world.set(0,0,i%2==0?Material.WATER:Material.AIR);
        s.world.set(20,5,Material.STONE); s.tick(0);
        assertEquals(0,s.shown(25,20));
        s.world.clear(); s.tick(0);
        assertEquals(255,s.shown(25,20));
    }
    @Test void longFrameAndPausedSimulationAdvanceOnlyPresentation() {
        var s=new Scene(); s.world.set(20,5,Material.AIR);
        for(int i=0;i<20;i++) s.tick(20);
        int before=s.shown(25,20); assertTrue(before>0);
        long revision=s.world.mutationRevision();
        s.tick(10_000);
        assertEquals(27*255/32,s.shown(25,20));
        assertEquals(revision,s.world.mutationRevision());
    }
    @Test void cameraReturnReusesWorldAlignedTransition() {
        var s=new Scene(); s.world.set(20,5,Material.AIR);
        for(int i=0;i<12;i++) s.tick(20);
        int before=s.shown(25,20); assertTrue(before>0 && before<215);
        s.camera.restore(new Camera2D.View(48,0,2));
        s.clock.addAndGet(100*MS);
        s.frame.prepare(true,false,false,s.world,null,null,s.camera,32,64,4);
        s.camera.restore(new Camera2D.View(0,0,2)); s.tick(0);
        int after=s.shown(25,20);
        assertTrue(after>=before); assertTrue(after<=215);
    }
    @Test void evictedTilesDoNotCarryOldPresentationToNewEntries() {
        var world=new World(4096,512); var sky=new LocalSky();
        byte[] actual=new byte[1024*240*2], shown=new byte[actual.length];
        DirectSkyProof known=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return world.height(); }
        };
        for(int x=0;x<4096;x+=1024) {
            sky.prepare(world,known,x,0,1024,240,actual,4);
            sky.present(x,0,1024,240,actual,shown,0);
            assertTrue(sky.cachedTileCount()<=LocalSky.MAX_CACHE);
        }
        sky.prepare(world,known,0,256,1024,240,actual,4);
        sky.present(0,256,1024,240,actual,shown,0);
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError(); }
        };
        sky.prepare(world,unknown,0,0,1024,240,actual,4);
        sky.present(0,0,1024,240,actual,shown,0);
        assertEquals(0,Byte.toUnsignedInt(shown[0]));
        assertTrue(sky.cachedTileCount()<=LocalSky.MAX_CACHE);
        assertEquals(0,world.mutationRevision());
    }
    @Test void afterglowNeverCrossesAThickWall() {
        var world=new World(64,64);
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<=30;y++) world.set(10,y,Material.AIR);
        for(int x=10;x<=20;x++) world.set(x,30,Material.AIR);
        for(int x=24;x<=30;x++) world.set(x,30,Material.AIR);
        var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
        for(int i=0;i<80;i++) { time.addAndGet(20*MS); f.prepare(true,false,false,world,null,null,c,128,128,4); }
        int lit=(30*f.width()+20)*2, behind=(30*f.width()+24)*2;
        assertTrue(Byte.toUnsignedInt(f.displayColumns()[lit])>0);
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[behind]));
        world.set(10,2,Material.STONE);
        for(int i=0;i<40;i++) {
            time.addAndGet(20*MS); f.prepare(true,false,false,world,null,null,c,128,128,4);
            assertEquals(0,Byte.toUnsignedInt(f.columns()[behind]));
            assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[behind]));
        }
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[lit]));
    }
    @Test void transparentWaterMovementDoesNotRestartAVisualTransition() {
        var s=new Scene(); s.world.set(25,20,Material.WATER); s.world.set(20,5,Material.AIR);
        int previous=0;
        for(int i=0;i<60;i++) {
            s.world.swapCells(25,20,26,20); s.tick(20);
            int current=s.shown(25,20);
            assertTrue(current>=previous); previous=current;
            assertEquals(0,s.frame.localSky().validationReads());
        }
        assertEquals(27*255/32,previous);
    }
    @Test void intermittentUnknownFramesDoNotKeepAfterglowForever() {
        var world=new World(4,4); var sky=new LocalSky(); byte[] actual=new byte[32],shown=new byte[32];
        DirectSkyProof open=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return world.height(); }
        };
        DirectSkyProof closed=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return 0; }
        };
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError(); }
        };
        sky.prepare(world,open,0,0,4,4,actual,4); sky.present(0,0,4,4,actual,shown,0);
        for(int x=0;x<4;x++) world.set(x,0,Material.STONE);
        long now=0;
        for(int i=0;i<80;i++) {
            now+=20*MS;
            sky.prepare(world,i%2==0?unknown:closed,0,0,4,4,actual,4);
            sky.present(0,0,4,4,actual,shown,now);
        }
        assertEquals(0,Byte.toUnsignedInt(shown[(2*4+2)*2]));
    }
}
