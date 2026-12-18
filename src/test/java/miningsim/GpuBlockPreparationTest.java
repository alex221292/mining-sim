package miningsim;

import java.awt.Canvas;
import java.awt.Component;
import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import miningsim.app.Camera2D;
import miningsim.render.BlockOverlayData;
import miningsim.render.BlockSeams;
import miningsim.render.VisibleWorldData;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GpuBlockPreparationTest {
    static final class Fake implements NativeWorldSurface {
        Canvas canvas=new Canvas(); BlockOverlayData blocks;
        public Component component(){return canvas;}
        public void presentWorld(VisibleWorldData data,Camera2D camera,BufferedImage overlay) { }
        public void presentWorld(VisibleWorldData data,Camera2D camera,BufferedImage overlay,BlockOverlayData blocks) {this.blocks=blocks;}
        public long worldUploadNanos(){return 0;} public long overlayUploadNanos(){return 0;} public long overlayCopyNanos(){return 0;}
    }
    @Test void visibleCommandsUseStableBlockOrderAndReuseAcrossFrames() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int blockSize:new int[]{4,8}) {
                var ui=new Main.Sandbox(false,blockSize); ui.setSize(100,100); ui.camera().restore(new Camera2D.View(0,0,1.15));
                var session=ui.fixedSession(); var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,100000));
                int by=299%blockSize;
                assertTrue(session.blocks().place(blockSize*2,by,false,Material.GRANITE,ore));
                assertTrue(session.blocks().place(0,by,false));
                assertTrue(session.blocks().place(100,by,false));
                long revision=session.world().mutationRevision(), tick=session.cellularTicks(); var inventory=session.inventory().view();
                var fake=new Fake(); ui.bridgeFailureNotice(f -> { throw new AssertionError(f); }); ui.installBridge(()->fake);
                var key=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_F9,java.awt.event.KeyEvent.CHAR_UNDEFINED);
                for(var listener:ui.getKeyListeners())listener.keyPressed(key);
                ui.presentBridge(); var d=fake.blocks; assertNotNull(d); assertEquals(2,d.blocks());
                int[] a=d.data(); assertEquals((int)Math.round(blockSize*2*1.15),a[0]);
                assertEquals((int)Math.round(by*1.15),a[1]);
                assertEquals((int)Math.round(blockSize*1.15),a[2]);
                assertEquals(BlockSeams.variant(blockSize*2,by),a[4]&3); assertTrue(a[5]>0);
                assertEquals(0,a[BlockOverlayData.STRIDE]);
                int[] storage=d.data(); ui.presentBridge(); assertSame(storage,d.data());
                assertEquals(revision,session.world().mutationRevision()); assertEquals(tick,session.cellularTicks()); assertEquals(inventory,session.inventory().view());
                ui.setSize(8,8); ui.presentBridge(); assertEquals(1,d.blocks());
                var replacement=new miningsim.block.FixedBlockSession(new miningsim.world.World(128,129,miningsim.world.World.Mode.BEDROCK_ENABLED),1,blockSize);
                ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(replacement.world(),replacement));
                ui.setSize(100,100);ui.presentBridge();assertEquals(0,d.count());assertEquals(0,replacement.cellularTicks());
            }
        });
    }
    @Test void gritBeforeIdSortedBlocksPreservesInterleavedOperations() {
        var d=new BlockOverlayData(); d.grit(1,2,3,4,50); d.block(10,9,0,5,1,2,80); d.block(2,5,0,5,2,3,120); d.orderBlocks();
        int[] a=d.data(); assertEquals(-1,a[4]);
        assertEquals(5,a[6]); assertEquals(2,a[10]&3); assertEquals(3,a[10]>>>2); assertEquals(120,a[11]);
        assertEquals(9,a[12]); assertEquals(1,a[16]&3); assertEquals(2,a[16]>>>2); assertEquals(80,a[17]);
        // Adjacent screen rectangles overlap at x=9: the later ID's F9 follows the earlier crack.
        assertTrue(a[6]+a[8]>a[12]);
        d.work(30,8); d.work(5,2); d.orderWork(); assertEquals(2,d.workAt(5)); assertEquals(8,d.workAt(30)); assertEquals(0,d.workAt(15));
        d.clear(); assertEquals(0,d.count()); assertEquals(0,d.workAt(5));
    }
    @Test void overlappingBlockCommandsPreserveF9SeamCrackOrder() {
        var commands=new BlockOverlayData(); commands.block(2,10,10,20,0,3,100); commands.block(9,29,10,20,1,6,150); commands.orderBlocks();
        var expected=new BufferedImage(64,48,BufferedImage.TYPE_INT_ARGB); var actual=new BufferedImage(64,48,BufferedImage.TYPE_INT_ARGB);
        var g=expected.createGraphics(); var cracks=new miningsim.render.BlockDamageMasks();
        g.setColor(new java.awt.Color(255,190,20,100)); g.fillRect(10,10,20,20); BlockSeams.draw(g,0,0,10,10,20); cracks.draw(g,3,10,10,20);
        int wx=1; while(BlockSeams.variant(wx,0)!=1) wx++;
        g.setColor(new java.awt.Color(255,190,20,150)); g.fillRect(29,10,20,20); BlockSeams.draw(g,wx,0,29,10,20); cracks.draw(g,6,29,10,20); g.dispose();
        g=actual.createGraphics(); int[] a=commands.data();
        for(int i=0;i<commands.count()*BlockOverlayData.STRIDE;i+=BlockOverlayData.STRIDE) {
            int x=a[i],y=a[i+1],size=a[i+2],variant=a[i+4]&3,stage=a[i+4]>>>2;
            g.setColor(new java.awt.Color(255,190,20,a[i+5]));g.fillRect(x,y,size,size);
            int coord=0; while(BlockSeams.variant(coord,0)!=variant)coord++;
            BlockSeams.draw(g,coord,0,x,y,size); cracks.draw(g,stage,x,y,size);
        }
        g.dispose(); assertArrayEquals(expected.getRGB(0,0,64,48,null,0,64),actual.getRGB(0,0,64,48,null,0,64));
    }
    @Test void nativeOverlayDoesNotRedrawSeamsOnCpu() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4); ui.setSize(400,400); ui.camera().restore(new Camera2D.View(0,0,1));
            assertTrue(ui.fixedSession().blocks().place(40,131,false));
            var cpu=ui.composeNativeOverlay().getRGB(40,131)>>>24; assertTrue(cpu>0);
            var fake=new Fake();ui.installBridge(()->fake); ui.presentBridge();
            assertEquals(0,ui.composeNativeOverlay().getRGB(40,131)>>>24);
            assertEquals(1,fake.blocks.blocks());
        });
    }
    @Test void gritF9PrecedesCrackedBlockWithBlockF9() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4); ui.setSize(160,160);ui.camera().pan(0,275);
            var s=ui.fixedSession(); var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,100000));
            assertTrue(s.blocks().place(16,295,false,Material.LIMESTONE,ore));s.blocks().step();
            s.mining().select(true,17,295);s.tick();s.mining().stop();
            assertTrue(s.mining().progressAt(17,295).accumulatedWork()>0);
            s.world().set(10,290,Material.STONE_GRIT);s.world().setGritOre(10,290,ore);
            var fake=new Fake();ui.installBridge(()->fake);
            var key=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_F9,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:ui.getKeyListeners())listener.keyPressed(key);
            ui.presentBridge(); var d=fake.blocks; assertEquals(2,d.count()); assertEquals(-1,d.data()[4]);
            assertTrue(d.data()[5]>0); assertTrue(d.data()[10]>>>2>0); assertTrue(d.data()[11]>0);
        });
    }
}
