package miningsim;

import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import miningsim.app.CellTool;
import miningsim.app.InteractionMode;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerToolbarStabilizationTest {
    private static Main.Sandbox sandbox(boolean paused) {
        var s=new Main.Sandbox(false,8,(message,title)->true);
        s.setSize(800,600);
        if(paused) key(s,KeyEvent.VK_SPACE);
        return s;
    }
    private static void key(Main.Sandbox s,int key) {
        var e=new KeyEvent(s,KeyEvent.KEY_PRESSED,0,0,key,KeyEvent.CHAR_UNDEFINED);
        for(var listener:s.getKeyListeners()) listener.keyPressed(e);
    }
    private static void clickWorld(Main.Sandbox s) {
        var e=new MouseEvent(s,MouseEvent.MOUSE_PRESSED,0,0,100,100,1,false,MouseEvent.BUTTON1);
        for(var listener:s.getMouseListeners()) listener.mousePressed(e);
    }
    private static int[] preview(Main.Sandbox s) {
        var image=new java.awt.image.BufferedImage(800,600,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var graphics=image.createGraphics(); s.drawToolPreview(graphics); graphics.dispose();
        return image.getRGB(0,0,800,600,null,0,800);
    }
    private static void focusLost(Main.Sandbox s) {
        for(var listener:s.getFocusListeners()) listener.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
        for(var listener:s.getFocusListeners()) listener.focusGained(new FocusEvent(s,FocusEvent.FOCUS_GAINED));
    }
    private static void state(Main.Sandbox s,boolean present,boolean spawning) {
        var spawn=s.modeToolbar().spawnPlayerButton(); var remove=s.modeToolbar().removePlayerButton();
        assertEquals(!present,spawn.isEnabled()); assertEquals(spawning,spawn.isSelected());
        assertEquals(present,remove.isEnabled()); assertFalse(remove.isSelected());
        assertInstanceOf(JButton.class,remove);
    }
    private static void cancel(Main.Sandbox s,int action) {
        switch(action) {
            case 0 -> key(s,KeyEvent.VK_ESCAPE);
            case 1 -> { s.toggleInventory(); s.toggleInventory(); }
            case 2 -> { s.toggleCatalog(); s.toggleCatalog(); }
            case 3 -> s.changeMode(InteractionMode.EDIT);
            case 4 -> s.changeMode(InteractionMode.MINING);
            case 5 -> s.changeMode(InteractionMode.COLLECT);
            case 6 -> s.changeMode(InteractionMode.DUMP);
            case 7 -> s.materialPalette().toolButton(CellTool.PEN).doClick();
            case 8 -> focusLost(s);
            default -> throw new AssertionError();
        }
    }
    @Test void cancellationDoesNotSpawnAndDoesNotDeleteExistingPlayer() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean paused:new boolean[]{false,true}) for(int action=0;action<9;action++) {
                var s=sandbox(paused); var session=s.fixedSession();
                state(s,false,false); s.modeToolbar().spawnPlayerButton().doClick(); state(s,false,true);
                cancel(s,action); state(s,false,false); clickWorld(s); assertNull(session.player());
                session.applyCommandsAtSaveBarrier(); assertNull(session.player()); assertEquals(0,session.cellularTicks());

                var existing=sandbox(paused); var owner=existing.fixedSession();
                existing.modeToolbar().spawnPlayerButton().doClick(); clickWorld(existing);
                var player=owner.player(); assertNotNull(player); state(existing,true,false);
                cancel(existing,action); assertEquals(player,owner.player()); state(existing,true,false);
                assertEquals(0,owner.cellularTicks());
            }
        });
    }
    @Test void rapidSpawnRemoveActionsStayConsistent() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean paused:new boolean[]{false,true}) {
                var s=sandbox(paused); var owner=s.fixedSession();
                for(int i=0;i<4;i++) {
                    state(s,false,false); s.modeToolbar().spawnPlayerButton().doClick(); state(s,false,true);
                    clickWorld(s); state(s,true,false); assertNotNull(owner.player());
                    s.modeToolbar().spawnPlayerButton().doClick(); state(s,true,false);
                    s.modeToolbar().removePlayerButton().doClick(); state(s,false,false); assertNull(owner.player());
                    s.modeToolbar().removePlayerButton().doClick(); state(s,false,false);
                }
                assertEquals(0,owner.cellularTicks()); assertFalse(owner.hasPendingCommands());
            }
        });
    }
    @Test void precedingQueuedSpawnCannotLeaveSpawnToolActive() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean paused:new boolean[]{false,true}) {
                var s=sandbox(paused); var owner=s.fixedSession();
                owner.enqueue(()->owner.spawnPlayer(70,70));
                s.modeToolbar().spawnPlayerButton().doClick(); state(s,false,true);
                clickWorld(s);
                assertEquals(70,owner.player().x()); assertEquals(70,owner.player().y());
                state(s,true,false); assertFalse(owner.hasPendingCommands()); assertEquals(0,owner.cellularTicks());
            }
        });
    }
    @Test void modalDisablesPlayerControlsWithoutChangingPresence() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean present:new boolean[]{false,true}) for(boolean catalog:new boolean[]{false,true}) {
                var s=sandbox(false);
                if(present) { s.modeToolbar().spawnPlayerButton().doClick(); clickWorld(s); }
                else s.modeToolbar().spawnPlayerButton().doClick();
                var player=s.fixedSession().player();
                if(catalog) s.toggleCatalog(); else s.toggleInventory();
                assertFalse(s.modeToolbar().spawnPlayerButton().isSelected());
                assertFalse(s.modeToolbar().spawnPlayerButton().isEnabled());
                assertFalse(s.modeToolbar().removePlayerButton().isEnabled());
                assertFalse(s.modeToolbar().removePlayerButton().isSelected());
                if(catalog) s.toggleCatalog(); else s.toggleInventory();
                assertEquals(player,s.fixedSession().player()); state(s,present,false);
            }
        });
    }
    @Test void escapeRestoresPriorPreviewAndFocusLossHidesIt() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=sandbox(false);
            var move=new MouseEvent(s,MouseEvent.MOUSE_MOVED,0,0,100,100,0,false,MouseEvent.NOBUTTON);
            for(var listener:s.getMouseMotionListeners()) listener.mouseMoved(move);
            var ordinary=preview(s);
            s.modeToolbar().spawnPlayerButton().doClick();
            assertFalse(java.util.Arrays.equals(ordinary,preview(s)));
            key(s,KeyEvent.VK_ESCAPE); assertArrayEquals(ordinary,preview(s));
            s.modeToolbar().spawnPlayerButton().doClick(); focusLost(s);
            assertArrayEquals(new int[800*600],preview(s)); state(s,false,false);
        });
    }
    @Test void emptySessionStillRequiresClearConfirmation() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var calls=new int[]{0};
            var s=new Main.Sandbox(false,8,(message,title)-> { calls[0]++; return false; });
            var session=s.fixedSession(); key(s,KeyEvent.VK_C);
            assertEquals(1,calls[0]); assertSame(session,s.fixedSession()); assertEquals(0,session.cellularTicks());
        });
    }
    @Test void clearRequiresConfirmationAndPreservesOrReplacesWholeSession() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(boolean paused:new boolean[]{false,true}) {
                var accepted=new boolean[]{false}; var confirmations=new int[]{0};
                var s=new Main.Sandbox(false,8,(message,title)-> { confirmations[0]++; return accepted[0]; });
                s.setSize(800,600); if(paused) key(s,KeyEvent.VK_SPACE);
                var owner=s.fixedSession(); var world=owner.world();
                world.set(10,10,Material.WOOD); assertTrue(owner.blocks().place(16,16,false));
                owner.inventory().addBulk(Material.SAND,OreComposition.EMPTY,3);
                s.modeToolbar().spawnPlayerButton().doClick(); clickWorld(s);
                var player=owner.player(); var inventory=owner.inventory().snapshot();
                var blocks=owner.blocks().saveState(); long revision=world.mutationRevision();
                key(s,KeyEvent.VK_C);
                assertEquals(1,confirmations[0]); assertSame(owner,s.fixedSession());
                assertEquals(player,owner.player()); assertEquals(inventory,owner.inventory().snapshot());
                assertEquals(blocks,owner.blocks().saveState()); assertEquals(revision,world.mutationRevision());
                assertEquals(Material.WOOD,world.get(10,10)); assertEquals(0,owner.cellularTicks()); state(s,true,false);
                accepted[0]=true; key(s,KeyEvent.VK_C);
                assertEquals(2,confirmations[0]); assertNotSame(owner,s.fixedSession());
                assertNull(s.fixedSession().player()); assertEquals(0,s.fixedSession().inventory().count());
                assertEquals(Material.AIR,s.fixedSession().world().get(10,10));
                assertEquals(0,s.fixedSession().blocks().size()); assertEquals(0,s.fixedSession().cellularTicks()); state(s,false,false);
                key(s,KeyEvent.VK_N); assertEquals(paused?1:0,s.fixedSession().cellularTicks());
            }
        });
    }
}
