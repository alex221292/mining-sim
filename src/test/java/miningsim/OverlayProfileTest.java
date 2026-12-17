package miningsim;

import java.awt.event.KeyEvent;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockSession;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OverlayProfileTest {
    private static void key(Main.Sandbox ui,int code) {
        var e=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,code,KeyEvent.CHAR_UNDEFINED);
        for(var l:ui.getKeyListeners()) l.keyPressed(e);
    }
    @Test void profilePreservesPixelsAndCountsActualPasses() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var ui=new Main.Sandbox(false,4); ui.setSize(160,160); ui.camera().pan(0,275);
            var s=ui.fixedSession(); var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,100000));
            assertTrue(s.blocks().place(16,295,false,Material.LIMESTONE,ore));
            assertTrue(s.blocks().place(120,295,false));
            s.blocks().step(); s.mining().select(true,17,295); s.tick(); s.mining().stop();
            assertTrue(s.mining().progressAt(17,295).accumulatedWork()>0);
            s.world().set(10,290,Material.STONE_GRIT); s.world().setGritOre(10,290,ore);
            long tick=s.cellularTicks(), revision=s.world().mutationRevision(); var player=s.player(); var inventory=s.inventory().view();
            int[] normal=ui.composeNativeOverlay().getRGB(0,0,160,160,null,0,160);
            key(ui,KeyEvent.VK_F12);
            assertArrayEquals(normal,ui.composeNativeOverlay().getRGB(0,0,160,160,null,0,160));
            var p=ui.overlayProfile();
            assertEquals(2,p.visited); assertEquals(1,p.visible); assertEquals(1,p.seamCount); assertEquals(1,p.crackCount);
            assertEquals(0,p.oreMode); assertEquals(0,p.blockF9Count); assertEquals(0,p.gritCount);
            key(ui,KeyEvent.VK_F9); ui.composeNativeOverlay();
            assertEquals(1,p.oreMode); assertEquals(1,p.blockF9Count); assertEquals(1,p.gritCount);
            key(ui,KeyEvent.VK_F3); ui.composeNativeOverlay(); assertTrue(p.diagnostics);
            key(ui,KeyEvent.VK_F3); ui.composeNativeOverlay(); assertFalse(p.diagnostics);
            int[] f9=ui.composeNativeOverlay().getRGB(0,0,160,160,null,0,160);
            key(ui,KeyEvent.VK_F12); assertArrayEquals(f9,ui.composeNativeOverlay().getRGB(0,0,160,160,null,0,160));
            assertEquals(tick,s.cellularTicks()); assertEquals(revision,s.world().mutationRevision()); assertEquals(player,s.player()); assertEquals(inventory,s.inventory().view());
            ui.overlayProfiling(true); ui.setSize(640,480); ui.composeNativeOverlay();
            var replacement=new FixedBlockSession(new World(128,129,World.Mode.BEDROCK_ENABLED),1,4);
            ui.installLoaded(new miningsim.persistence.FixedSessionIO.Loaded(replacement.world(),replacement));
            ui.composeNativeOverlay(); assertEquals(0,p.visited); assertEquals(0,replacement.cellularTicks());
        });
    }
}
