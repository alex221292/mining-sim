package miningsim;

import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockSession;
import miningsim.world.World;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerSessionMovementTest {
    @Test void crouchInputCancellation() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) {
                var s=new Main.Sandbox(false,size,(m,t)->true); var owner=s.fixedSession();
                for(int x=0;x<100;x++) owner.world().set(x,80,Material.WOOD);
                owner.spawnPlayer(30,80); s.changeMode(miningsim.app.InteractionMode.EDIT); s.modeToolbar().gameModeButton().doClick();
                press(s,KeyEvent.VK_CONTROL); press(s,KeyEvent.VK_CONTROL); owner.tick();
                assertTrue(owner.crouchRequested());
                assertEquals(miningsim.player.PlayerSnapshot.Posture.CROUCHING,owner.player().posture());
                owner.world().set(30,67,Material.WOOD);
                s.modeToolbar().pauseButton().doClick(); assertFalse(owner.crouchRequested());
                s.modeToolbar().pauseButton().doClick(); press(s,KeyEvent.VK_CONTROL); owner.tick();
                assertFalse(owner.crouchRequested()); assertEquals(miningsim.player.PlayerSnapshot.Posture.CROUCHING,owner.player().posture());
                release(s,KeyEvent.VK_CONTROL); press(s,KeyEvent.VK_CONTROL); owner.tick(); assertTrue(owner.crouchRequested());
                for(var l:s.getFocusListeners()) l.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
                press(s,KeyEvent.VK_CONTROL); owner.tick(); assertFalse(owner.crouchRequested());
                release(s,KeyEvent.VK_CONTROL); press(s,KeyEvent.VK_CONTROL); owner.tick(); assertTrue(owner.crouchRequested());
                s.modeToolbar().gameModeButton().doClick(); assertFalse(owner.crouchRequested());
                assertTrue(owner.removePlayer(owner.playerRemovalConsent())); assertFalse(owner.crouchRequested());
            }
        });
    }
    @Test void runModifierAndReset() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) {
                var s=new Main.Sandbox(false,size,(m,t)->true); var owner=s.fixedSession();
                for(int x=0;x<100;x++) owner.world().set(x,80,Material.WOOD);
                owner.spawnPlayer(30,80); s.changeMode(miningsim.app.InteractionMode.EDIT); s.modeToolbar().gameModeButton().doClick();
                press(s,KeyEvent.VK_SHIFT); press(s,KeyEvent.VK_SHIFT); owner.tick();
                assertTrue(owner.runRequested()); assertEquals(0,owner.player().velocityX());
                press(s,KeyEvent.VK_D); owner.tick(); assertEquals(35,owner.playerTargetSpeed());
                press(s,KeyEvent.VK_A); owner.tick(); assertEquals(0,owner.playerTargetSpeed());
                release(s,KeyEvent.VK_A); release(s,KeyEvent.VK_SHIFT); owner.tick(); assertEquals(20,owner.playerTargetSpeed());
                press(s,KeyEvent.VK_SHIFT); owner.tick(); assertTrue(owner.runRequested());
                for(var l:s.getFocusListeners()) l.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
                press(s,KeyEvent.VK_SHIFT); press(s,KeyEvent.VK_D); owner.tick();
                assertFalse(owner.runRequested()); assertEquals(0,owner.playerTargetSpeed());
                release(s,KeyEvent.VK_SHIFT); release(s,KeyEvent.VK_D);
                press(s,KeyEvent.VK_D); press(s,KeyEvent.VK_SHIFT); owner.tick(); assertTrue(owner.runRequested());
                s.modeToolbar().pauseButton().doClick(); press(s,KeyEvent.VK_SHIFT); press(s,KeyEvent.VK_N);
                assertFalse(owner.runRequested()); assertEquals(0,owner.playerTargetSpeed());
                s.modeToolbar().pauseButton().doClick(); press(s,KeyEvent.VK_SHIFT); owner.tick(); assertFalse(owner.runRequested());
                release(s,KeyEvent.VK_SHIFT); release(s,KeyEvent.VK_D);
                press(s,KeyEvent.VK_SHIFT); owner.tick(); assertTrue(owner.runRequested());
                s.modeToolbar().gameModeButton().doClick(); assertFalse(owner.runRequested());
                s.modeToolbar().gameModeButton().doClick(); press(s,KeyEvent.VK_SHIFT); owner.tick(); assertFalse(owner.runRequested());
                release(s,KeyEvent.VK_SHIFT); press(s,KeyEvent.VK_SHIFT); owner.tick(); assertTrue(owner.runRequested());
                assertTrue(owner.removePlayer(owner.playerRemovalConsent())); assertFalse(owner.runRequested());
            }
        });
    }
    @Test void modeInputAndGravity() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(80,80,World.Mode.BEDROCK_ENABLED),1,size);
            assertEquals(FixedBlockSession.GameMode.SANDBOX,s.gameMode());
            assertFalse(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            s.spawnPlayer(30,40); s.playerInput(false,true,true); s.tick();
            assertTrue(s.player().y()>40); assertEquals(30,s.player().x());
            assertTrue(s.setGameMode(FixedBlockSession.GameMode.PLAYER));
            s.playerInput(true,true,false); s.tick(); assertEquals(30,s.player().x());
            s.playerInput(false,true,false); s.tick(); assertTrue(s.player().velocityX()>0);
            s.setGameMode(FixedBlockSession.GameMode.SANDBOX); double v=s.player().velocityX();
            s.tick(); assertTrue(s.player().velocityX()<v);
            assertTrue(s.removePlayer(s.playerRemovalConsent())); assertEquals(FixedBlockSession.GameMode.SANDBOX,s.gameMode());
        }
    }
    private static void key(Main.Sandbox s,int id,int code) {
        var e=new KeyEvent(s,id,0,0,code,KeyEvent.CHAR_UNDEFINED);
        for(var l:s.getKeyListeners()) if(id==KeyEvent.KEY_PRESSED) l.keyPressed(e); else l.keyReleased(e);
    }
    private static void press(Main.Sandbox s,int code) { key(s,KeyEvent.KEY_PRESSED,code); }
    private static void release(Main.Sandbox s,int code) { key(s,KeyEvent.KEY_RELEASED,code); }
    private static boolean paused(Main.Sandbox s) { return s.modeToolbar().pauseButton().getText().contains("RESUME"); }
    @Test void pauseControlsAndCancellation() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            for(int size:new int[]{4,8}) {
                var s=new Main.Sandbox(false,size,(m,t)->true); var owner=s.fixedSession();
                assertFalse(paused(s)); long start=owner.cellularTicks();
                press(s,KeyEvent.VK_P); assertTrue(paused(s));
                press(s,KeyEvent.VK_P); assertTrue(paused(s));
                release(s,KeyEvent.VK_P); press(s,KeyEvent.VK_P); assertFalse(paused(s)); release(s,KeyEvent.VK_P);
                press(s,KeyEvent.VK_SPACE); assertTrue(paused(s)); release(s,KeyEvent.VK_SPACE);
                s.modeToolbar().pauseButton().doClick(); assertFalse(paused(s));
                for(int x=20;x<60;x++) owner.world().set(x,80,Material.WOOD);
                owner.spawnPlayer(30,80); s.changeMode(miningsim.app.InteractionMode.EDIT);
                s.modeToolbar().gameModeButton().doClick(); assertFalse(paused(s));
                press(s,KeyEvent.VK_D); press(s,KeyEvent.VK_SPACE);
                assertFalse(paused(s)); press(s,KeyEvent.VK_P); assertTrue(paused(s));
                assertEquals(start,owner.cellularTicks());
                press(s,KeyEvent.VK_N); assertEquals(start+1,owner.cellularTicks());
                assertEquals(30,owner.player().x()); assertEquals(80,owner.player().y());
                release(s,KeyEvent.VK_P); press(s,KeyEvent.VK_P); assertFalse(paused(s)); release(s,KeyEvent.VK_P);
                owner.tick(); assertEquals(30,owner.player().x()); assertEquals(80,owner.player().y());
                s.modeToolbar().pauseButton().doClick(); assertTrue(paused(s));
                s.modeToolbar().gameModeButton().doClick(); assertTrue(paused(s));
                s.modeToolbar().gameModeButton().doClick(); assertTrue(paused(s));
                s.modeToolbar().pauseButton().doClick(); assertFalse(paused(s));
                press(s,KeyEvent.VK_P); assertTrue(paused(s));
                for(var l:s.getFocusListeners()) l.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
                press(s,KeyEvent.VK_P); assertFalse(paused(s)); release(s,KeyEvent.VK_P);
                s.modeToolbar().gameModeButton().doClick(); s.toggleInventory();
                press(s,KeyEvent.VK_P); assertTrue(paused(s));
                s.toggleInventory(); assertFalse(paused(s));
            }
        });
    }
    @Test void toolbarAndInputCancellationAreHeadless() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(false,8,(m,t)->true); s.setSize(800,600);
            var owner=s.fixedSession(); assertFalse(s.modeToolbar().gameModeButton().isEnabled());
            s.modeToolbar().spawnPlayerButton().doClick();
            var click=new MouseEvent(s,MouseEvent.MOUSE_PRESSED,0,0,100,100,1,false,MouseEvent.BUTTON1);
            for(var l:s.getMouseListeners()) l.mousePressed(click);
            assertNotNull(owner.player());
            s.modeToolbar().gameModeButton().doClick();
            assertEquals(FixedBlockSession.GameMode.PLAYER,owner.gameMode());
            assertFalse(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isEnabled());
            var before=owner.world().mutationRevision();
            for(var l:s.getMouseListeners()) l.mousePressed(click);
            owner.applyCommandsAtSaveBarrier(); assertEquals(before,owner.world().mutationRevision());
            s.toggleInventory(); assertFalse(s.modeToolbar().button(miningsim.app.InteractionMode.EDIT).isEnabled());
            s.toggleInventory(); // PLAYER inventory is now available; close it before movement checks.
            key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_D);
            for(var l:s.getFocusListeners()) l.focusLost(new FocusEvent(s,FocusEvent.FOCUS_LOST));
            key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_D); // OS repeat while key has not been released
            owner.tick(); assertEquals(0,owner.player().velocityX());
            key(s,KeyEvent.KEY_RELEASED,KeyEvent.VK_D);
            s.modeToolbar().pauseButton().doClick();
            long ticks=owner.cellularTicks(); key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_SPACE);
            key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_N);
            assertEquals(ticks+1,owner.cellularTicks());
            s.modeToolbar().gameModeButton().doClick();
            assertEquals(FixedBlockSession.GameMode.SANDBOX,owner.gameMode());
        });
    }
    @Test void repeatedSpacePressDoesNotJumpAfterLanding() throws Exception {
        SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(false,8,(m,t)->true); var owner=s.fixedSession();
            for(int x=20;x<60;x++) owner.world().set(x,80,Material.WOOD);
            owner.spawnPlayer(30,80); s.changeMode(miningsim.app.InteractionMode.EDIT);
            s.modeToolbar().gameModeButton().doClick();
            key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_SPACE);
            owner.tick(); assertTrue(owner.player().velocityY()<0);
            for(int i=0;i<80;i++) {
                key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_SPACE);
                owner.tick();
            }
            assertTrue(owner.player().grounded()); assertEquals(80,owner.player().y(),1e-9);
            key(s,KeyEvent.KEY_RELEASED,KeyEvent.VK_SPACE);
            key(s,KeyEvent.KEY_PRESSED,KeyEvent.VK_SPACE);
            owner.tick(); assertTrue(owner.player().velocityY()<0);
        });
    }
}
