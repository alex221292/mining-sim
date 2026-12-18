package miningsim;

import java.awt.Canvas;
import java.awt.Component;
import java.awt.event.KeyEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockSession;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GpuBridgeTest {
    private static final class Fake implements BridgeSurface {
        final Canvas canvas = new Canvas();
        BufferedImage last;
        boolean fail;
        public Component component() { return canvas; }
        public void present(BufferedImage image) { if (fail) throw new IllegalStateException("test failure"); last = image; }
    }

    @Test void lightingKeyDoesNotChangeJava2dOrBridgeFrames() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for(boolean bridged : new boolean[]{false,true}) {
                var ui=new Main.Sandbox(false,4); ui.setSize(300,200);
                if(bridged) ui.installBridge(Fake::new);
                int[] before=ui.composeBridgeFrame().getRGB(0,110,300,20,null,0,300);
                var key=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_L,KeyEvent.CHAR_UNDEFINED);
                for(var listener:ui.getKeyListeners()) listener.keyPressed(key);
                int[] after=ui.composeBridgeFrame().getRGB(0,110,300,20,null,0,300);
                assertArrayEquals(before,after);
            }
        });
    }

    @Test void compositionReusesImageAndDoesNotAdvanceSession() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui = new Main.Sandbox(false, 4); ui.setSize(800, 600);
            var session = ui.fixedSession();
            assertEquals(FixedBlockSession.PlayerSpawnResult.SPAWNED, session.spawnPlayer(50, 50));
            var player = session.player(); var inventory = session.inventory().view();
            var playerInventory = session.playerInventory().view();
            long world = worldHash(session.world());
            var first = ui.composeBridgeFrame();
            assertSame(first, ui.composeBridgeFrame());
            assertEquals(0, session.cellularTicks()); assertEquals(player, session.player());
            assertEquals(inventory, session.inventory().view());
            assertEquals(playerInventory, session.playerInventory().view()); assertEquals(world, worldHash(session.world()));
            ui.setSize(640, 480);
            var resized = ui.composeBridgeFrame();
            assertNotSame(first, resized); assertEquals(640, resized.getWidth()); assertEquals(480, resized.getHeight());
        });
    }

    @Test void exactCpuCompositionMatchesJava2dForModesAndOverlays() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui = new Main.Sandbox(false, 4); ui.setSize(800, 600);
            assertTrue(ui.fixedSession().blocks().place(40, 40, false));
            ui.fixedSession().world().set(45, 40, miningsim.world.Material.GRAVEL);
            ui.fixedSession().spawnPlayer(50, 50);
            for (int key : new int[]{KeyEvent.VK_F9, KeyEvent.VK_F3, KeyEvent.VK_F9}) {
                var event = new KeyEvent(ui, KeyEvent.KEY_PRESSED, 0, 0, key, KeyEvent.CHAR_UNDEFINED);
                for (var listener : ui.getKeyListeners()) listener.keyPressed(event);
                var expected = new BufferedImage(800, 600, BufferedImage.TYPE_INT_ARGB);
                var graphics = expected.createGraphics(); ui.paintComponent(graphics); graphics.dispose();
                var actual = ui.composeBridgeFrame();
                assertArrayEquals(expected.getRGB(0, 0, 800, 600, null, 0, 800), actual.getRGB(0, 0, 800, 600, null, 0, 800));
            }
            assertEquals(0, ui.fixedSession().cellularTicks());
        });
    }

    @Test void canvasInputUsesSameViewportCameraAsJava2d() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var normal = new Main.Sandbox(false, 4); var bridged = new Main.Sandbox(false, 4);
            normal.setSize(800, 600); bridged.setSize(800, 600);
            var fake = new Fake(); bridged.installBridge(() -> fake);
            for (int[] viewport : new int[][]{{800, 600}, {640, 480}}) {
                normal.setSize(viewport[0], viewport[1]); bridged.setSize(viewport[0], viewport[1]); bridged.doLayout();
                for (int rotation : new int[]{-1, 2}) {
                    var a = new MouseWheelEvent(normal, MouseWheelEvent.MOUSE_WHEEL, 0, 0, 13, 27, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation);
                    var b = new MouseWheelEvent(fake.canvas, MouseWheelEvent.MOUSE_WHEEL, 0, 0, 13, 27, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation);
                    for (var listener : normal.getMouseWheelListeners()) listener.mouseWheelMoved(a);
                    for (var listener : fake.canvas.getMouseWheelListeners()) listener.mouseWheelMoved(b);
                    for (double x : new double[]{0, 13, viewport[0] - 1})
                        assertEquals(normal.camera().screenToWorldX(x), bridged.camera().screenToWorldX(x), 1e-9);
                    for (double y : new double[]{0, 27, viewport[1] - 1})
                        assertEquals(normal.camera().screenToWorldY(y), bridged.camera().screenToWorldY(y), 1e-9);
                }
            }
        });
    }

    private static long worldHash(World world) {
        long hash = 1;
        for (int y = 0; y < world.height(); y++) for (int x = 0; x < world.width(); x++)
            hash = 31 * hash + world.get(x, y).ordinal();
        return hash;
    }

    @Test void failuresFallBackAndReplacementUsesCurrentSession() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui = new Main.Sandbox(false, 4); ui.setSize(800, 600);
            var failures = new ArrayList<Throwable>(); ui.bridgeFailureNotice(failures::add);
            var original = ui.fixedSession();
            ui.installBridge(() -> { throw new IllegalStateException("initialization"); });
            assertFalse(ui.bridgeActive()); assertSame(original, ui.fixedSession()); assertEquals(1, failures.size());
            var fake = new Fake(); ui.installBridge(() -> fake); ui.presentBridge();
            assertNotNull(fake.last); assertTrue(ui.bridgeActive());
            var replacement = new FixedBlockSession(new World(128, 129, World.Mode.BEDROCK_ENABLED), 1, 4);
            ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(replacement.world(), replacement)); ui.setSize(640, 480); ui.presentBridge();
            assertSame(replacement, ui.fixedSession()); assertEquals(640, fake.last.getWidth());
            fake.fail = true; ui.presentBridge();
            assertFalse(ui.bridgeActive()); assertSame(replacement, ui.fixedSession());
            assertEquals(0, replacement.cellularTicks()); assertEquals(2, failures.size());
        });
    }
}
