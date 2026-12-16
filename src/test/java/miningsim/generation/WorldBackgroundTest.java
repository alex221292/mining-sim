package miningsim.generation;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import miningsim.app.Camera2D;
import miningsim.block.FixedBlockSession;
import miningsim.persistence.FixedSessionIO;
import miningsim.render.Java2DRenderer;
import miningsim.world.*;
import org.junit.jupiter.api.Test;

class WorldBackgroundTest {
    private static byte[] save(FixedBlockSession s) throws IOException {
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); return out.toByteArray();
    }
    private static void checksum(byte[] bytes) {
        var crc=new CRC32(); crc.update(bytes,0,bytes.length-4); ByteBuffer.wrap(bytes).putInt(bytes.length-4,(int)crc.getValue());
    }
    @Test void generatedProfileIsOriginalAndSurvivesEditsTicksAndRoundTrip() throws Exception {
        for(int size:new int[]{4,8}) for(long seed:new long[]{1,71,12345}) {
            var c=new WorldGenerationConfig(seed,128,129,size,48,16,32,8);
            var session=WorldGenerator.generate(c).session(); var p=session.geologyProfile();
            for(int x=0;x<c.width();x++) {
                var l=WorldGenerator.layers(c,x); assertEquals(l.surface(),p.surface(x)); assertEquals(l.stoneTop(),p.stoneTop(x));
                assertFalse(p.rockAt(x,l.stoneTop()-0.01));
            }
            session.world().set(0,0,Material.WATER);
            session.blocks().removeAt(0,128-size);
            for(int t=0;t<5;t++) session.tick();
            var bytes=save(session); var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed();
            assertArrayEquals(bytes,save(loaded));
            for(int x=0;x<c.width();x++) {
                assertEquals(WorldGenerator.layers(c,x).surface(),loaded.geologyProfile().surface(x));
                assertEquals(WorldGenerator.layers(c,x).stoneTop(),loaded.geologyProfile().stoneTop(x));
                assertEquals(p.visualStoneTop(x),loaded.geologyProfile().visualStoneTop(x));
            }
        }
    }
    @Test void visualContourSmoothsStepsWithoutRockAboveOriginalBoundary() {
        int[] surface=new int[80],stone=new int[80];
        java.util.Arrays.fill(stone,0,40,16); java.util.Arrays.fill(stone,40,80,24);
        var profile=new GeologyProfile(100,surface,stone);
        for(int x=0;x<80;x++) {
            assertTrue(profile.visualStoneTop(x)>=stone[x]);
            assertTrue(profile.visualStoneTop(x)<=stone[x]+16);
            assertFalse(profile.rockAt(x,stone[x]-0.001));
            assertFalse(profile.rockAt(x,profile.visualStoneTop(x)-0.001));
            assertTrue(profile.rockAt(x,profile.visualStoneTop(x)));
            if(x>0) assertTrue(Math.abs(profile.visualStoneTop(x)-profile.visualStoneTop(x-1))<=0.5);
        }
        assertTrue(profile.visualStoneTop(39)>stone[39]);
        assertEquals(stone[0],profile.visualStoneTop(0));
        java.util.Arrays.fill(stone,40,80,90);
        var cliff=new GeologyProfile(100,surface,stone);
        for(int x=0;x<80;x++) {
            assertTrue(cliff.visualStoneTop(x)>=stone[x]);
            assertTrue(cliff.visualStoneTop(x)<=stone[x]+16);
            assertFalse(cliff.rockAt(x,stone[x]-0.001));
        }
    }
    @Test void invalidProfileAndCorruptPersistenceAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class,()->new GeologyProfile(10,new int[]{3},new int[]{2}));
        assertThrows(IllegalArgumentException.class,()->new GeologyProfile(10,new int[]{0},new int[]{11}));
        var s=WorldGenerator.generate(new WorldGenerationConfig(1,128,129,4,48,16,32,8)).session();
        byte[] original=save(s); int start=original.length-4-2-128*8-4;
        for(int offset:new int[]{start,start+4,start+8}) {
            byte[] bad=original.clone(); ByteBuffer.wrap(bad).putInt(offset,999999); checksum(bad);
            assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(bad)));
        }
        byte[] reversed=original.clone(); ByteBuffer.wrap(reversed).putInt(start+4,100).putInt(start+8,99); checksum(reversed);
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(reversed)));
        byte[] bad=original.clone(); bad[20]^=1;
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(bad)));
        byte[] unsupported=original.clone(); ByteBuffer.wrap(unsupported).putInt(4,999);
        assertThrows(IOException.class,()->FixedSessionIO.read(new ByteArrayInputStream(unsupported)));
    }
    @Test void previousVersionAndEmptySessionHaveNoProfile() throws Exception {
        var empty=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),1,4);
        assertNull(empty.geologyProfile());
        byte[] v9=save(empty), v8=java.util.Arrays.copyOf(v9,v9.length-2);
        ByteBuffer.wrap(v8).putInt(4,8); checksum(v8);
        byte[] v7=java.util.Arrays.copyOf(v8,v8.length-4);
        ByteBuffer.wrap(v7).putInt(4,7); checksum(v7);
        assertNull(FixedSessionIO.read(new ByteArrayInputStream(v7)).fixed().geologyProfile());
        assertNull(FixedSessionIO.read(new ByteArrayInputStream(v8)).fixed().geologyProfile());
        assertNull(FixedSessionIO.read(new ByteArrayInputStream(v9)).fixed().geologyProfile());
    }
    @Test void renderedBoundarySelectsUnmixedSkyOrRockAtEveryCell() {
        int[] surface=new int[32], stone=new int[32], allSky=new int[32], allRock=new int[32];
        java.util.Arrays.fill(stone,0,16,8); java.util.Arrays.fill(stone,16,32,16);
        java.util.Arrays.fill(allSky,33);
        var stepped=new GeologyProfile(33,surface,stone);
        var sky=new GeologyProfile(33,surface,allSky); var rock=new GeologyProfile(33,surface,allRock);
        var world=new World(32,33,World.Mode.BEDROCK_ENABLED); var camera=new Camera2D();
        var renderer=new Java2DRenderer(32,33);
        var image=new BufferedImage(64,66,BufferedImage.TYPE_INT_RGB); var g=image.createGraphics();
        renderer.render(g,world,camera,64,66,sky); int[] skyPixels=image.getRGB(0,0,64,66,null,0,64);
        renderer.render(g,world,camera,64,66,rock); int[] rockPixels=image.getRGB(0,0,64,66,null,0,64);
        renderer.render(g,world,camera,64,66,stepped);
        for(int y=0;y<32;y++) for(int x=0;x<32;x++) {
            int index=2*y*64+2*x;
            assertEquals(stepped.rockAt(x,y+0.5)?rockPixels[index]:skyPixels[index],image.getRGB(x*2,y*2));
        }
        g.dispose();
    }
    @Test void airUnderLooseLayersIsSkyWhileExcavatedRockIsBackground() {
        int[] surface=new int[32],stone=new int[32]; java.util.Arrays.fill(surface,8); java.util.Arrays.fill(stone,16);
        var profile=new GeologyProfile(33,surface,stone);
        var world=new World(32,33,World.Mode.BEDROCK_ENABLED); var camera=new Camera2D();
        var renderer=new Java2DRenderer(32,33); var img=new BufferedImage(64,66,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
        world.set(4,10,Material.SAND); world.set(4,26,Material.WATER);
        renderer.render(g,world,camera,64,66,profile);
        assertEquals(Java2DRenderer.materialColor(Material.WATER)&0xffffff,img.getRGB(8,52)&0xffffff);
        world.set(4,10,Material.AIR); world.set(4,26,Material.AIR);
        renderer.render(g,world,camera,64,66,profile);
        int loose=img.getRGB(8,20),deep=img.getRGB(8,52);
        renderer.render(g,world,camera,64,66,null);
        assertNotEquals(img.getRGB(8,20),loose); assertNotEquals(loose,deep);
        assertFalse(profile.rockAt(4,10.5)); assertTrue(profile.rockAt(4,26.5));
        g.dispose();
    }
    @Test void renderingIsStableAndDoesNotMutateWorld() {
        int[] a=new int[32],b=new int[32]; java.util.Arrays.fill(a,8); java.util.Arrays.fill(b,16);
        var profile=new GeologyProfile(33,a,b); a[0]=0; b[0]=0;
        assertEquals(8,profile.surface(0)); assertEquals(16,profile.stoneTop(0));
        var world=new World(32,33,World.Mode.BEDROCK_ENABLED);
        world.set(3,20,Material.WATER);
        var renderer=new Java2DRenderer(32,33); var camera=new Camera2D();
        var img=new BufferedImage(100,100,BufferedImage.TYPE_INT_RGB); var g=img.createGraphics();
        renderer.render(g,world,camera,100,100,profile); int[] first=img.getRGB(0,0,100,100,null,0,100);
        renderer.render(g,world,camera,100,100,profile); assertArrayEquals(first,img.getRGB(0,0,100,100,null,0,100));
        assertEquals(Java2DRenderer.materialColor(Material.WATER)&0xffffff,img.getRGB(6,40)&0xffffff);
        assertNotEquals(img.getRGB(4,4),img.getRGB(4,50));
        camera.pan(-100,-100); camera.zoomAt(.5,0,0); renderer.render(g,world,camera,100,100,profile);
        camera.pan(1000,1000); renderer.render(g,world,camera,50,80,profile);
        camera.reset(); renderer.render(g,world,camera,100,100,null);
        assertEquals(Java2DRenderer.materialColor(Material.AIR)&0xffffff,img.getRGB(4,4)&0xffffff);
        assertEquals(Material.WATER,world.get(3,20)); g.dispose();
    }
}
