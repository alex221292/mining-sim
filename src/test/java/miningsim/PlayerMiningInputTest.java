package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.event.FocusEvent;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class PlayerMiningInputTest {
    @Test void miningRequiresEquipmentAndPaintingDoesNotCauseWear() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for(boolean equipped:new boolean[]{false,true}) {
                var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession(); assertTrue(s.blocks().place(40,295,false));
                assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
                var inv=s.playerInventory();
                var item=inv.view().slots().getFirst().instance();
                if(equipped) assertTrue(s.equipTool(inv,item.instanceId()));
                var before=inv.snapshot();
                ui.changeMode(miningsim.app.InteractionMode.EDIT);
                ui.modeToolbar().gameModeButton().doClick();
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                var block=s.blocks().blockAt(40,295); mouse(ui,true); s.tick();
                assertEquals(equipped?"":"Pickaxe required",ui.toolRequirementMessage());
                assertEquals(equipped?2:0,s.mining().accumulatedWork(block.id()));
                long ticks=s.cellularTicks();
                var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=image.createGraphics(); ui.paint(g); g.dispose();
                if(!equipped) {
                    int red=0;
                    for(int y=8;y<55;y++) for(int x=250;x<550;x++) {
                        var c=new java.awt.Color(image.getRGB(x,y),true);
                        if(c.getRed()>190 && c.getGreen()<120 && c.getBlue()<120) red++;
                    }
                    assertTrue(red>0,"pickaxe warning must be visible above diagnostics");
                }
                assertEquals(ticks,s.cellularTicks()); assertEquals(equipped?2:0,s.mining().accumulatedWork(block.id()));
                assertEquals(before,inv.snapshot()); assertEquals(equipped?item.instanceId():0,s.activeToolId());
            }
        });
    }
    private static void mouse(Main.Sandbox ui, boolean press) {
        int x=(int)Math.round(ui.camera().worldToScreenX(41.5));
        int y=(int)Math.round(ui.camera().worldToScreenY(297));
        var e=new MouseEvent(ui,press?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_RELEASED,0,0,x,y,1,false,MouseEvent.BUTTON1);
        for(var l:ui.getMouseListeners()) if(press) l.mousePressed(e); else l.mouseReleased(e);
    }

    @Test void uiCancellationAndPreviewDoNotAdvanceMining() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int action=0;action<4;action++) {
                var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession();
                assertTrue(s.blocks().place(40,295,false));
                assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
                assertTrue(s.equipTool(s.playerInventory(),s.playerInventory().view().slots().getFirst().instance().instanceId()));
                ui.changeMode(miningsim.app.InteractionMode.EDIT);
                ui.modeToolbar().gameModeButton().doClick();
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                var b=s.blocks().blockAt(40,295);
                mouse(ui,true); s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
                long ticks=s.cellularTicks();
                var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=image.createGraphics(); ui.drawToolPreview(g); g.dispose();
                assertEquals(ticks,s.cellularTicks()); assertEquals(2,s.mining().accumulatedWork(b.id()));
                switch(action) {
                    case 0 -> { ui.modeToolbar().pauseButton().doClick(); ui.modeToolbar().pauseButton().doClick(); }
                    case 1 -> { for(var l:ui.getFocusListeners()) l.focusLost(new FocusEvent(ui,FocusEvent.FOCUS_LOST)); }
                    case 2 -> { ui.toggleInventory(); ui.toggleInventory(); }
                    case 3 -> { ui.modeToolbar().gameModeButton().doClick(); ui.modeToolbar().gameModeButton().doClick(); }
                }
                s.tick(); assertEquals(2,s.mining().accumulatedWork(b.id()));
                mouse(ui,false); mouse(ui,true); s.tick();
                assertEquals(4,s.mining().accumulatedWork(b.id()));
            }
        });
    }
}
