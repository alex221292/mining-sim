package miningsim.render;

import java.util.concurrent.atomic.AtomicLong;
import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DirectWellTest {
    @Test void sparseAndReferenceSurfacePathsAgreeOnMixedTerrain() {
        var world=new World(80,64,World.Mode.BEDROCK_ENABLED);
        var random=new java.util.Random(108);
        Material[] forms={Material.STONE,Material.SAND,Material.WATER,Material.WOOD,Material.AIR};
        for(int x=0;x<80;x++) for(int y=16+x/3;y<60;y++) world.set(x,y,forms[random.nextInt(forms.length)]);
        var columns=new SkyLightColumns(); columns.prepare(world,0,80);
        DirectSkyProof reference=new DirectSkyProof() {
            public boolean ready(int x) { return columns.ready(x); }
            public int firstOpaque(int x) { return columns.firstOpaque(x); }
        };
        var optimized=new LocalSky(); var swept=new LocalSky();
        byte[] a=new byte[52*40*2],b=a.clone();
        for(int size:new int[]{4,8}) for(int frame=0;frame<24;frame++) {
            optimized.prepare(world,columns,11,13,52,40,a,size);
            swept.prepare(world,reference,11,13,52,40,b,size);
            assertArrayEquals(b,a);
            assertTrue(optimized.surfaceReads()<=swept.surfaceReads());
        }
    }
    @Test void oppositeWallAndBottomStayLitDuringRightHandExcavation() {
        var world=new World(64,96);
        for(int y=0;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<80;y++) for(int x=20;x<30;x++) world.set(x,y,Material.AIR);
        var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
        for(int i=0;i<200;i++) {
            time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,128,192,4);
            if(f.localSky().ready()==f.localSky().tileCount() && i>30) break;
        }
        int wall=(40*f.width()+19)*2, bottom=(80*f.width()+25)*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]));
        assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[wall]));
        assertEquals(255,Byte.toUnsignedInt(f.columns()[bottom]));
        boolean pending=false;
        for(int n=0;n<40;n++) {
            world.set(30,40,n%2==0?Material.AIR:Material.STONE);
            long rev=world.mutationRevision(); time.addAndGet(20_000_000L);
            f.prepare(true,false,false,world,null,null,c,128,192,4);
            pending|=f.localSky().ready()<f.localSky().tileCount();
            assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]),"wall proof frame "+n);
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[wall]),"wall display frame "+n);
            assertEquals(255,Byte.toUnsignedInt(f.columns()[bottom]),"bottom proof frame "+n);
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[bottom]),"bottom display frame "+n);
            assertEquals(rev,world.mutationRevision());
        }
        assertTrue(pending);
    }
    @Test void fourDirectionalSweepsUseOnlyDirectProvenAir() {
        // A direct source below a solid is impossible under real vertical sky proof;
        // this synthetic proof exercises the reverse sweep in isolation.
        int[][] directions={{-1,0},{1,0},{0,-1},{0,1}};
        for(int[] direction:directions) {
            var world=new World(32,32);
            for(int y=0;y<32;y++) for(int x=0;x<32;x++) world.set(x,y,Material.STONE);
            int sx=16+direction[0],sy=16+direction[1]; world.set(sx,sy,Material.AIR);
            DirectSkyProof proof=new DirectSkyProof() {
                public boolean ready(int x) { return x==sx; }
                public int firstOpaque(int x) { if(!ready(x)) throw new AssertionError(); return 32; }
            };
            var sky=new LocalSky(); byte[] pixels=new byte[32*32*2];
            sky.prepare(world,proof,0,0,32,32,pixels,4);
            int i=(16*32+16)*2;
            assertTrue(sky.ready()<sky.tileCount());
            assertEquals(255,Byte.toUnsignedInt(pixels[i]),"direction "+direction[0]+","+direction[1]);
            assertEquals(255,Byte.toUnsignedInt(pixels[i+1]));
            assertTrue(sky.surfaceReads()<=LocalSky.SURFACE_READ_BUDGET);
        }
    }
    @Test void multipleDirectionsChooseTheBrightestContribution() {
        var world=new World(32,32);
        for(int y=0;y<32;y++) for(int x=0;x<32;x++) world.set(x,y,Material.STONE);
        world.set(14,16,Material.AIR); world.set(17,16,Material.AIR);
        DirectSkyProof proof=new DirectSkyProof() {
            public boolean ready(int x) { return x==14 || x==17; }
            public int firstOpaque(int x) { if(!ready(x)) throw new AssertionError(); return 32; }
        };
        var sky=new LocalSky(); byte[] pixels=new byte[32*32*2];
        sky.prepare(world,proof,0,0,32,32,pixels,4);
        assertEquals(255,Byte.toUnsignedInt(pixels[(16*32+16)*2]));
    }
    @Test void offscreenDirectShaftLightsVisibleWallAcrossTileBoundary() {
        var world=new World(64,96);
        for(int y=0;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<80;y++) world.set(15,y,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(17,0,2));
        f.prepare(true,false,false,world,null,null,c,80,100,8);
        assertEquals(16,f.diffuse().left());
        int wall=((40-f.diffuse().top())*f.width()+16-f.left())*2;
        int deep=((40-f.diffuse().top())*f.width()+22-f.left())*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]));
        assertEquals(SurfaceReadability.intensity(6,8),Byte.toUnsignedInt(f.columns()[deep]));
        assertTrue(f.localSky().surfaceReads()<=LocalSky.SURFACE_READ_BUDGET);
    }
    @Test void closedWellLosesItsProofThenAfterglowAndReopens() {
        for(int size:new int[]{4,8}) {
            var world=new World(64,96);
            for(int y=0;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
            for(int y=0;y<80;y++) for(int x=20;x<30;x++) world.set(x,y,Material.AIR);
            var time=new AtomicLong(); var f=new LightingFrame(time::get); var c=new Camera2D();
            for(int n=0;n<100;n++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,128,192,size); }
            int wall=(40*f.width()+19)*2, bottom=(80*f.width()+25)*2;
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[wall]));
            for(int x=20;x<30;x++) world.set(x,0,Material.STONE);
            f.prepare(true,false,false,world,null,null,c,128,192,size);
            assertEquals(0,Byte.toUnsignedInt(f.columns()[wall]));
            assertEquals(0,Byte.toUnsignedInt(f.columns()[bottom]));
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[wall]));
            for(int n=0;n<100;n++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,128,192,size); }
            assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[wall]));
            assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[bottom]));
            for(int x=20;x<30;x++) world.set(x,0,Material.AIR);
            for(int n=0;n<100;n++) { time.addAndGet(20_000_000L); f.prepare(true,false,false,world,null,null,c,128,192,size); }
            assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]));
            assertEquals(255,Byte.toUnsignedInt(f.displayColumns()[wall]));
        }
    }
    @Test void mixedFormsDoNotTransmitAndAirBehindWallStaysDark() {
        var world=new World(64,96);
        for(int y=0;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<80;y++) world.set(15,y,Material.AIR);
        world.set(16,40,Material.SAND);
        world.set(20,40,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D();
        for(int n=0;n<80;n++) f.prepare(true,false,false,world,null,null,c,128,192,8);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[(40*f.width()+16)*2]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[(40*f.width()+17)*2]));
        assertEquals(0,Byte.toUnsignedInt(f.columns()[(40*f.width()+20)*2]));
    }
    @Test void unknownNeighborColumnCannotProveWallAndAfterglowExpires() {
        var world=new World(32,64);
        for(int y=0;y<64;y++) for(int x=0;x<32;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<60;y++) world.set(15,y,Material.AIR);
        DirectSkyProof known=new DirectSkyProof() {
            public boolean ready(int x) { return x==15; }
            public int firstOpaque(int x) { if(!ready(x)) throw new AssertionError(); return 60; }
        };
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError(); }
        };
        var sky=new LocalSky(); byte[] actual=new byte[32*64*2], shown=new byte[actual.length];
        int wall=(40*32+16)*2;
        sky.prepare(world,known,0,0,32,64,actual,4); sky.present(0,0,32,64,actual,shown,0);
        assertEquals(255,Byte.toUnsignedInt(actual[wall])); assertEquals(255,Byte.toUnsignedInt(shown[wall]));
        sky.prepare(world,unknown,0,0,32,64,actual,4); sky.present(0,0,32,64,actual,shown,0);
        assertEquals(0,Byte.toUnsignedInt(actual[wall]));
        sky.present(0,0,32,64,actual,shown,100_000_000L);
        sky.present(0,0,32,64,actual,shown,400_000_000L);
        assertEquals(0,Byte.toUnsignedInt(shown[wall]));
    }
    @Test void overflowClearAndReplacementDoNotCarrySideLight() {
        var world=new World(32,64);
        for(int y=0;y<64;y++) for(int x=0;x<32;x++) world.set(x,y,Material.STONE);
        for(int y=0;y<60;y++) world.set(15,y,Material.AIR);
        var f=new LightingFrame(); var c=new Camera2D();
        for(int n=0;n<40;n++) f.prepare(true,false,false,world,null,null,c,64,128,4);
        int wall=(40*f.width()+16)*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]));
        for(int n=0;n<=world.materialJournalCapacity();n++) world.set(15,10,n%2==0?Material.WATER:Material.AIR);
        world.set(15,0,Material.STONE);
        f.prepare(true,false,false,world,null,null,c,64,128,4);
        assertEquals(1,f.sky().resyncs());
        assertEquals(0,Byte.toUnsignedInt(f.columns()[wall]));
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[wall]));
        world.clear();
        for(int n=0;n<10;n++) f.prepare(true,false,false,world,null,null,c,64,128,4);
        assertEquals(255,Byte.toUnsignedInt(f.columns()[wall]));
        var replacement=new World(32,64);
        for(int y=0;y<64;y++) for(int x=0;x<32;x++) replacement.set(x,y,Material.STONE);
        f.prepare(true,false,false,replacement,null,null,c,64,128,4);
        assertEquals(0,Byte.toUnsignedInt(f.columns()[wall]));
        assertEquals(0,Byte.toUnsignedInt(f.displayColumns()[wall]));
    }
    @Test void verticalSourceOutsideOutputStillLightsTheVisibleFloor() {
        var world=new World(64,96);
        for(int y=40;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
        var f=new LightingFrame(); var c=new Camera2D(); c.restore(new Camera2D.View(0,41,2));
        f.prepare(true,false,false,world,null,null,c,128,80,4);
        assertEquals(40,f.diffuse().top());
        int floor=20*2;
        assertEquals(255,Byte.toUnsignedInt(f.columns()[floor]));
        assertTrue(f.localSky().surfaceReads()<=LocalSky.SURFACE_READ_BUDGET);
    }
    @Test void sideLayersRespectMaterialFormAndBothBlockSizes() {
        for(int size:new int[]{4,8}) for(Material material:new Material[]{Material.STONE,Material.SAND}) {
            var world=new World(64,96);
            for(int y=0;y<96;y++) for(int x=0;x<64;x++) world.set(x,y,Material.STONE);
            for(int y=0;y<80;y++) world.set(15,y,Material.AIR);
            for(int x=16;x<30;x++) world.set(x,40,material);
            var f=new LightingFrame(); var c=new Camera2D();
            f.prepare(true,false,false,world,null,null,c,128,192,size);
            int depth=material==Material.SAND?4:size;
            for(int d=0;d<depth;d++) {
                int i=(40*f.width()+16+d)*2;
                assertEquals(SurfaceReadability.intensity(d,depth),Byte.toUnsignedInt(f.columns()[i]));
                assertEquals(255,Byte.toUnsignedInt(f.columns()[i+1]));
            }
            assertEquals(0,Byte.toUnsignedInt(f.columns()[(40*f.width()+16+depth)*2]));
        }
    }
    @Test void worstVisibleTileCountKeepsTheNewSweepBound() {
        var world=new World(4096,128); var sky=new LocalSky();
        DirectSkyProof proof=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return world.height(); }
        };
        byte[] pixels=new byte[4096*128*2]; long revision=world.mutationRevision();
        sky.prepare(world,proof,0,0,4096,128,pixels,4);
        assertEquals(LocalSky.MAX_TILES,sky.tileCount());
        assertTrue(sky.surfaceReads()<=LocalSky.SURFACE_READ_BUDGET);
        assertTrue(sky.validationReads()<=LocalSky.VALIDATION_BUDGET);
        assertTrue(sky.calculations()<=LocalSky.FAST_BUDGET+1);
        assertEquals(revision,world.mutationRevision());
    }
    @Test void topWorldFaceRequiresCurrentColumnProof() {
        var world=new World(16,16);
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) world.set(x,y,Material.STONE);
        DirectSkyProof unknown=new DirectSkyProof() {
            public boolean ready(int x) { return false; }
            public int firstOpaque(int x) { throw new AssertionError(); }
        };
        DirectSkyProof known=new DirectSkyProof() {
            public boolean ready(int x) { return true; }
            public int firstOpaque(int x) { return 0; }
        };
        var sky=new LocalSky(); byte[] pixels=new byte[16*16*2];
        sky.prepare(world,unknown,0,0,16,16,pixels,4);
        assertEquals(0,Byte.toUnsignedInt(pixels[0]));
        sky.prepare(world,known,0,0,16,16,pixels,4);
        assertEquals(255,Byte.toUnsignedInt(pixels[0]));
        assertEquals(255,Byte.toUnsignedInt(pixels[1]));
    }
}
