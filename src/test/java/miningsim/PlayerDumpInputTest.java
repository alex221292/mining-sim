package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.FocusEvent;
import javax.swing.SwingUtilities;
import miningsim.app.InteractionMode;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class PlayerDumpInputTest {
    private static void mouse(Main.Sandbox ui, boolean press) {
        int x=(int)Math.round(ui.camera().worldToScreenX(41.5));
        int y=(int)Math.round(ui.camera().worldToScreenY(287.5));
        var e=new MouseEvent(ui,press?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_RELEASED,0,0,x,y,1,false,MouseEvent.BUTTON1);
        for(var l:ui.getMouseListeners()) if(press) l.mousePressed(e); else l.mouseReleased(e);
    }
    @Test void personalPaletteExplicitSelectionAndExhaustion() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
            var s=ui.fixedSession(); s.spawnPlayer(34,299);
            s.inventory().restoreFraction(Material.GRAVEL,OreComposition.EMPTY,2);
            s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,1);
            s.playerInventory().restoreFraction(Material.SOIL,OreComposition.EMPTY,1);
            ui.changeMode(InteractionMode.DUMP);
            ui.modeToolbar().gameModeButton().doClick();
            var e=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_F6,KeyEvent.CHAR_UNDEFINED);
            for(var l:ui.getKeyListeners()) l.keyPressed(e);
            assertTrue(ui.modeToolbar().dumpButton().isSelected());
            assertTrue(ui.dumpScroll().isVisible());
            assertTrue(ui.dumpPalette().button(Material.SAND).isVisible());
            assertFalse(ui.dumpPalette().button(Material.GRAVEL).isVisible());
            assertFalse(ui.dumpPalette().button(Material.SAND).isSelected());
            ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
            mouse(ui,true); for(int i=0;i<miningsim.block.FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
            assertEquals(1,s.playerInventory().count(Material.SAND)); mouse(ui,false);
            ui.dumpPalette().button(Material.SAND).doClick(); mouse(ui,true);
            for(int i=0;i<miningsim.block.FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
            assertEquals(0,s.playerInventory().count(Material.SAND));
            assertEquals(1,s.playerInventory().count(Material.SOIL)); assertEquals(2,s.inventory().count(Material.GRAVEL));
            ui.modeToolbar().pauseButton().doClick();
            var step=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_N,KeyEvent.CHAR_UNDEFINED);
            for(var l:ui.getKeyListeners()) l.keyPressed(step);
            assertFalse(ui.dumpPalette().button(Material.SAND).isVisible());
            assertFalse(ui.dumpPalette().button(Material.SOIL).isSelected());
            ui.modeToolbar().gameModeButton().doClick();
            assertTrue(ui.modeToolbar().dumpButton().isSelected());
            assertTrue(ui.dumpPalette().button(Material.GRAVEL).isVisible());
        });
    }
    @Test void interruptionAndPreviewNeverTransferOrRestart() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) for(int interruption=0;interruption<6;interruption++) {
                var ui=new Main.Sandbox(false,size,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession(); assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
                s.playerInventory().restoreFraction(Material.SAND,OreComposition.EMPTY,2);
                s.playerInventory().restoreFraction(Material.SOIL,OreComposition.EMPTY,1);
                ui.changeMode(InteractionMode.DUMP); ui.modeToolbar().gameModeButton().doClick();
                ui.modeToolbar().dumpButton().doClick(); ui.dumpPalette().button(Material.SAND).doClick();
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2)); mouse(ui,true);
                for(int i=0;i<3;i++) s.tick();
                long tick=s.cellularTicks(), revision=s.world().mutationRevision();
                var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=image.createGraphics(); ui.drawToolPreview(g); g.dispose();
                assertEquals(tick,s.cellularTicks()); assertEquals(revision,s.world().mutationRevision());
                switch(interruption) {
                    case 0 -> { ui.modeToolbar().pauseButton().doClick(); ui.modeToolbar().pauseButton().doClick(); }
                    case 1 -> { for(var l:ui.getFocusListeners()) l.focusLost(new FocusEvent(ui,FocusEvent.FOCUS_LOST)); }
                    case 2 -> { ui.toggleInventory(); ui.toggleInventory(); }
                    case 3 -> { ui.modeToolbar().button(InteractionMode.COLLECT).doClick(); ui.modeToolbar().dumpButton().doClick(); }
                    case 4 -> ui.dumpPalette().button(Material.SOIL).doClick();
                    case 5 -> { ui.modeToolbar().gameModeButton().doClick(); ui.modeToolbar().gameModeButton().doClick(); ui.modeToolbar().dumpButton().doClick(); }
                }
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                for(int i=0;i<15;i++) s.tick(); mouse(ui,true); for(int i=0;i<15;i++) s.tick();
                assertEquals(2,s.playerInventory().count(Material.SAND),"size="+size+" interruption="+interruption);
                assertEquals(1,s.playerInventory().count(Material.SOIL));
                mouse(ui,false);
            }
        });
    }
}
