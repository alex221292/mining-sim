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
    private static javax.swing.JButton findButton(java.awt.Container root, String text) {
        for(var c:root.getComponents()) {
            if(c instanceof javax.swing.JButton b && b.getText()!=null && b.getText().startsWith(text)) return b;
            if(c instanceof java.awt.Container child) { var b=findButton(child,text); if(b!=null) return b; }
        }
        return null;
    }
    private static void chooseDump(Main.Sandbox ui,String name) {
        ui.toggleInventory();
        var material=findButton(ui,name+" ·"); assertNotNull(material); material.doClick();
        var dump=findButton(ui,"Dump"); assertNotNull(dump); dump.doClick();
    }
    private static void mouse(Main.Sandbox ui, boolean press) {
        int x=(int)Math.round(ui.camera().worldToScreenX(41.5));
        int y=(int)Math.round(ui.camera().worldToScreenY(287.5));
        var e=new MouseEvent(ui,press?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_RELEASED,0,0,x,y,1,false,MouseEvent.BUTTON1);
        for(var l:ui.getMouseListeners()) if(press) l.mousePressed(e); else l.mouseReleased(e);
    }
    @Test void activeSlotOpensInventoryAndDumpRestoresPauseState() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for(boolean paused:new boolean[]{false,true}) {
                var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession(); s.spawnPlayer(34,299); var inv=s.playerInventory();
                inv.restoreFraction(Material.SAND,OreComposition.EMPTY,1);
                ui.changeMode(InteractionMode.EDIT);
                ui.modeToolbar().gameModeButton().doClick();
                assertEquals("Empty",ui.modeToolbar().activeItemButton().getText());
                if(paused) ui.modeToolbar().pauseButton().doClick();
                assertTrue(ui.modeToolbar().activeItemButton().isEnabled());
                ui.modeToolbar().activeItemButton().doClick();
                assertNotNull(findButton(ui,"Sand ·"),"mode="+s.gameMode()+" components="+ui.getComponentCount()+" count="+inv.count(Material.SAND));
                findButton(ui,"Sand ·").doClick(); assertNotNull(findButton(ui,"Dump")); findButton(ui,"Dump").doClick();
                assertEquals(Material.SAND,s.selectedDumpMaterial());
                assertEquals(paused,ui.modeToolbar().pauseButton().getText().contains("RESUME"));
                if(paused) { ui.modeToolbar().pauseButton().doClick(); assertEquals(Material.SAND,s.selectedDumpMaterial()); }
                var e=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_ESCAPE,KeyEvent.CHAR_UNDEFINED);
                for(var listener:ui.getKeyListeners()) listener.keyPressed(e);
                assertNull(s.selectedDumpMaterial());
            }
        });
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
            assertFalse(ui.modeToolbar().dumpButton().isVisible());
            assertFalse(ui.dumpScroll().isVisible());
            assertEquals(miningsim.block.FixedBlockSession.PlayerAction.NONE,s.playerAction());
            ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
            mouse(ui,true); for(int i=0;i<miningsim.block.FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
            assertEquals(1,s.playerInventory().count(Material.SAND)); mouse(ui,false);
            chooseDump(ui,"Sand"); mouse(ui,true);
            for(int i=0;i<miningsim.block.FixedBlockSession.PLAYER_DUMP_TICKS;i++) s.tick();
            assertEquals(0,s.playerInventory().count(Material.SAND));
            assertEquals(1,s.playerInventory().count(Material.SOIL)); assertEquals(2,s.inventory().count(Material.GRAVEL));
            ui.modeToolbar().pauseButton().doClick();
            var step=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_N,KeyEvent.CHAR_UNDEFINED);
            for(var l:ui.getKeyListeners()) l.keyPressed(step);
            assertNull(s.selectedDumpMaterial());
            assertEquals(1,s.playerInventory().count(Material.SOIL));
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
                chooseDump(ui,"Sand");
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
                    case 3 -> { var e=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,KeyEvent.VK_ESCAPE,KeyEvent.CHAR_UNDEFINED); for(var l:ui.getKeyListeners()) l.keyPressed(e); }
                    case 4 -> chooseDump(ui,"Soil");
                    case 5 -> { ui.modeToolbar().gameModeButton().doClick(); ui.modeToolbar().gameModeButton().doClick(); }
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
