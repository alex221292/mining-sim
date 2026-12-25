package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.event.KeyEvent;
import java.awt.event.FocusEvent;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;
import miningsim.app.InteractionMode;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class PlayerCollectInputTest {
    @Test void inventoryLimitsUseVisibleWarningWithoutLosingMaterial() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean mass:new boolean[]{true,false}) {
                var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession(); assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
                var inventory=s.playerInventory();
                assertTrue(s.equipTool(inventory,inventory.view().slots().get(1).instance().instanceId()));
                if(mass) inventory.addBulk(Material.SAND,miningsim.resource.OreComposition.EMPTY,1000);
                else {
                    assertEquals(3,s.spawnPlayerItem(inventory,new miningsim.item.ItemId("miningsim:wooden_beam"),3).added());
                    assertEquals(6,s.spawnPlayerItem(inventory,new miningsim.item.ItemId("miningsim:steel_plate"),6).added());
                }
                ui.changeMode(InteractionMode.EDIT); ui.modeToolbar().gameModeButton().doClick(); key(ui,KeyEvent.VK_G);
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                s.world().set(41,295,Material.SAND); for(int x=40;x<=42;x++) s.world().set(x,296,Material.WOOD);
                var before=inventory.snapshot(); mouse(ui,true); collectTicks(s);
                assertEquals(mass?"Inventory mass limit":"Inventory volume limit",ui.actionWarningMessage());
                assertEquals(before,inventory.snapshot()); assertEquals(Material.SAND,s.world().get(41,295));
                var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                key(ui,KeyEvent.VK_F3);
                var graphics=image.createGraphics(); ui.paint(graphics); graphics.dispose();
                assertTrue(redWarningPixels(image)>0,"capacity warning must be visible over diagnostics");
                assertEquals(before,inventory.snapshot()); assertEquals(Material.SAND,s.world().get(41,295));
                mouse(ui,false); s.applyCommandsAtSaveBarrier(); assertEquals("",ui.actionWarningMessage());
            }
        });
    }
    @Test void missingShovelHudIsStableAndDoesNotMutateWorld() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
            var s=ui.fixedSession(); assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
            ui.changeMode(InteractionMode.EDIT); ui.modeToolbar().gameModeButton().doClick(); key(ui,KeyEvent.VK_G);
            ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
            mouse(ui,true); s.tick(); long revision=s.world().mutationRevision(); long ticks=s.cellularTicks();
            assertEquals("Shovel required",ui.toolRequirementMessage());
            var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
            for(int i=0;i<3;i++) {
                if(i==1) key(ui,KeyEvent.VK_F3);
                var g=image.createGraphics(); ui.paint(g); g.dispose(); assertEquals("Shovel required",ui.toolRequirementMessage());
                assertTrue(redWarningPixels(image)>0,"warning must be visible above diagnostics");
            }
            assertEquals(revision,s.world().mutationRevision()); assertEquals(ticks,s.cellularTicks());
        });
    }
    private static int redWarningPixels(java.awt.image.BufferedImage image) {
        int count=0;
        for(int y=8;y<55;y++) for(int x=image.getWidth()/2-150;x<image.getWidth()/2+150;x++) {
            var c=new java.awt.Color(image.getRGB(x,y),true);
            if(c.getRed()>190 && c.getGreen()<120 && c.getBlue()<120) count++;
        }
        return count;
    }
    private static void collectTicks(miningsim.block.FixedBlockSession s) { for(int i=0;i<miningsim.block.FixedBlockSession.PLAYER_COLLECT_TICKS;i++) s.tick(); }
    private static void key(Main.Sandbox ui,int code) {
        var e=new KeyEvent(ui,KeyEvent.KEY_PRESSED,0,0,code,KeyEvent.CHAR_UNDEFINED);
        for(var l:ui.getKeyListeners()) l.keyPressed(e);
    }
    private static void mouse(Main.Sandbox ui,boolean press) {
        int x=(int)Math.round(ui.camera().worldToScreenX(41.5));
        int y=(int)Math.round(ui.camera().worldToScreenY(295.5));
        var e=new MouseEvent(ui,press?MouseEvent.MOUSE_PRESSED:MouseEvent.MOUSE_RELEASED,0,0,x,y,1,false,MouseEvent.BUTTON1);
        for(var l:ui.getMouseListeners()) if(press) l.mousePressed(e); else l.mouseReleased(e);
    }
    @Test void modesAndInterruptedHold() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
            var s=ui.fixedSession();
            assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
            assertTrue(s.equipTool(s.playerInventory(),s.playerInventory().view().slots().get(1).instance().instanceId()));
            ui.changeMode(InteractionMode.DUMP); ui.modeToolbar().gameModeButton().doClick();
            assertTrue(ui.modeToolbar().button(InteractionMode.MINING).isSelected());
            assertFalse(ui.modeToolbar().button(InteractionMode.EDIT).isEnabled());
            assertTrue(ui.modeToolbar().button(InteractionMode.DUMP).isEnabled());
            key(ui,KeyEvent.VK_G); assertTrue(ui.modeToolbar().button(InteractionMode.COLLECT).isSelected());
            key(ui,KeyEvent.VK_F2); assertTrue(ui.modeToolbar().button(InteractionMode.MINING).isSelected());
            key(ui,KeyEvent.VK_F5); assertTrue(ui.modeToolbar().button(InteractionMode.COLLECT).isSelected());
            key(ui,KeyEvent.VK_F1); assertTrue(ui.modeToolbar().button(InteractionMode.COLLECT).isSelected());
            key(ui,KeyEvent.VK_F6); assertTrue(ui.modeToolbar().button(InteractionMode.DUMP).isSelected());
            key(ui,KeyEvent.VK_M); assertTrue(ui.modeToolbar().button(InteractionMode.MINING).isSelected());
            key(ui,KeyEvent.VK_G);
            ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
            s.world().set(41,295,Material.SAND); for(int x=40;x<=42;x++) s.world().set(x,296,Material.WOOD);
            mouse(ui,true); ui.modeToolbar().button(InteractionMode.MINING).doClick();
            ui.modeToolbar().button(InteractionMode.COLLECT).doClick(); mouse(ui,true); s.tick();
            assertEquals(0,s.playerInventory().count());
            mouse(ui,false); mouse(ui,true); collectTicks(s); assertEquals(1,s.playerInventory().count());
            ui.modeToolbar().gameModeButton().doClick();
            assertTrue(ui.modeToolbar().button(InteractionMode.DUMP).isSelected());
        });
    }

    @Test void interruptionAndPreviewDoNotCollectOrResume() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) for(int action=0;action<4;action++) {
                var ui=new Main.Sandbox(false,size,(m,t)->true); ui.setSize(800,600);
                var s=ui.fixedSession();
                assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,s.spawnPlayer(34,299));
                assertTrue(s.equipTool(s.playerInventory(),s.playerInventory().view().slots().get(1).instance().instanceId()));
                ui.changeMode(InteractionMode.EDIT);
                ui.modeToolbar().gameModeButton().doClick(); key(ui,KeyEvent.VK_G);
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                s.world().set(41,295,Material.SAND); for(int x=40;x<=42;x++) s.world().set(x,296,Material.WOOD);
                s.world().set(40,295,Material.WOOD); s.world().set(42,295,Material.WOOD);
                assertEquals(Material.SAND,s.world().get(41,295));
                mouse(ui,true); long tick=s.cellularTicks(), revision=s.world().mutationRevision();
                var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var graphics=image.createGraphics(); ui.drawToolPreview(graphics); graphics.dispose();
                assertEquals(tick,s.cellularTicks()); assertEquals(revision,s.world().mutationRevision()); assertEquals(0,s.playerInventory().count());
                switch(action) {
                    case 0 -> { ui.modeToolbar().pauseButton().doClick(); ui.modeToolbar().pauseButton().doClick(); }
                    case 1 -> { for(var l:ui.getFocusListeners()) l.focusLost(new FocusEvent(ui,FocusEvent.FOCUS_LOST)); }
                    case 2 -> { ui.toggleInventory(); ui.toggleInventory(); }
                    case 3 -> { ui.modeToolbar().gameModeButton().doClick(); ui.modeToolbar().gameModeButton().doClick(); key(ui,KeyEvent.VK_G); }
                }
                ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
                s.tick(); assertEquals(Material.SAND,s.world().get(41,295),"after first tick inventory="+s.playerInventory().count()); mouse(ui,true); s.tick(); assertEquals(0,s.playerInventory().count());
                mouse(ui,false); mouse(ui,true); collectTicks(s); assertEquals(1,s.playerInventory().count(),"size="+size+" action="+action+" player="+s.player()+" cell="+s.world().get(41,295)+" reason="+s.playerCollectResult());
            }
        });
    }

    @Test void replacementStopsOldHoldAndRestoresSandboxMode() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var ui=new Main.Sandbox(false,4,(m,t)->true); ui.setSize(800,600);
            var old=ui.fixedSession(); assertEquals(miningsim.block.FixedBlockSession.PlayerSpawnResult.SPAWNED,old.spawnPlayer(34,299));
            assertTrue(old.equipTool(old.playerInventory(),old.playerInventory().view().slots().get(1).instance().instanceId()));
            ui.changeMode(InteractionMode.DUMP); ui.modeToolbar().gameModeButton().doClick(); key(ui,KeyEvent.VK_G);
            ui.camera().restore(new miningsim.app.Camera2D.View(0,200,2));
            old.world().set(41,295,Material.SAND); mouse(ui,true); key(ui,KeyEvent.VK_C);
            assertNotSame(old,ui.fixedSession()); assertTrue(ui.modeToolbar().button(InteractionMode.DUMP).isSelected());
            old.tick(); assertEquals(0,old.playerInventory().count());
        });
    }
}
