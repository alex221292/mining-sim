package miningsim;

import miningsim.app.Camera2D;
import miningsim.app.PlayerCamera;
import miningsim.player.PlayerSnapshot;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerCameraTest {
    @Test void deadZoneIsInclusiveAndMovesEachAxisMinimally() {
        var c=new Camera2D();
        c.follow(35,37.5,200,200); assertEquals(0,c.x()); assertEquals(0,c.y());
        c.follow(65,62.5,200,200); assertEquals(0,c.x()); assertEquals(0,c.y());
        c.follow(70,30,200,200); assertEquals(5,c.x(),1e-9); assertEquals(-7.5,c.y(),1e-9);
        c.follow(30,80,200,200); assertEquals(-5,c.x(),1e-9); assertEquals(17.5,c.y(),1e-9);
        c.follow(10000,10000,0,100); assertEquals(-5,c.x(),1e-9); assertEquals(17.5,c.y(),1e-9);
    }
    @Test void zoomAndViewportAreInWorldUnits() {
        var c=new Camera2D(); c.zoomAt(4,0,0);
        c.follow(200,100,400,80);
        assertEquals(135,c.x(),1e-9); assertEquals(87.5,c.y(),1e-9);
    }
    @Test void modesUseActualPostureAndRestoreSandboxView() {
        var c=new Camera2D(); var controller=new PlayerCamera(c); var session=new Object();
        c.pan(8,9); c.zoomAt(4,0,0); var saved=c.view();
        var standing=PlayerSnapshot.standing(500,500);
        controller.update(session,true,standing,200,200);
        assertEquals(130,c.worldToScreenX(500),1e-9);
        assertEquals(125,c.worldToScreenY(491),1e-9);
        controller.reset(standing,200,200);
        assertEquals(100,c.worldToScreenY(491),1e-9); assertEquals(PlayerCamera.MIN_PLAYER_ZOOM,c.zoom());
        var crouched=new PlayerSnapshot(500,500,standing.facing(),PlayerSnapshot.Posture.CROUCHING,PlayerSnapshot.Lifecycle.BURIED);
        controller.reset(crouched,200,200); assertEquals(100,c.worldToScreenY(494),1e-9);
        controller.update(session,false,crouched,200,200); assertEquals(saved,c.view());
        controller.update(session,true,crouched,200,200);
        controller.update(session,false,null,200,200); assertEquals(saved,c.view());
    }
    @Test void replacementDoesNotRestoreOldSessionCamera() {
        var c=new Camera2D(); var controller=new PlayerCamera(c); var a=new Object();
        controller.update(a,true,PlayerSnapshot.standing(500,500),200,200);
        var previous=c.view(); controller.update(new Object(),false,null,200,200);
        assertEquals(previous,c.view());
    }
    @Test void playerZoomIsLimitedButSandboxAndCloserViewsArePreserved() {
        var c=new Camera2D(); var controller=new PlayerCamera(c); var session=new Object();
        var player=PlayerSnapshot.standing(100,100);
        controller.update(session,true,player,200,200);
        assertEquals(9,c.zoom());
        controller.zoomAt(1,30,40); controller.update(session,true,player,200,200);
        assertEquals(9,c.zoom());
        controller.zoomAt(12,30,40); assertEquals(12,c.zoom());
        controller.update(session,false,player,200,200); assertEquals(2,c.zoom());
        controller.zoomAt(12,0,0);
        controller.update(session,true,player,200,200); assertEquals(12,c.zoom());
        controller.update(session,false,player,200,200); assertEquals(12,c.zoom());
    }
    @Test void uiModeSwitchResetAndRemovalDoNotTick() throws Exception {
        javax.swing.SwingUtilities.invokeAndWait(()-> {
            var s=new Main.Sandbox(false,8,(message,title)->true); s.setSize(200,200);
            var owner=s.fixedSession(); var camera=s.camera();
            s.modeToolbar().spawnPlayerButton().doClick();
            var click=new java.awt.event.MouseEvent(s,java.awt.event.MouseEvent.MOUSE_PRESSED,0,0,100,100,1,false,java.awt.event.MouseEvent.BUTTON1);
            for(var listener:s.getMouseListeners()) listener.mousePressed(click);
            var player=owner.player(); assertNotNull(player);
            camera.pan(-200,-200); camera.zoomAt(4,0,0); var saved=camera.view();
            long revision=owner.world().mutationRevision();
            s.modeToolbar().gameModeButton().doClick();
            assertEquals(130,camera.worldToScreenX(player.x()),1e-9);
            assertEquals(0,owner.cellularTicks()); assertEquals(player,owner.player());
            var event=new java.awt.event.KeyEvent(s,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_R,java.awt.event.KeyEvent.CHAR_UNDEFINED);
            for(var listener:s.getKeyListeners()) listener.keyPressed(event);
            assertEquals(100,camera.worldToScreenX(player.x()),1e-9);
            assertEquals(100,camera.worldToScreenY((player.minY()+player.maxY())/2),1e-9);
            s.modeToolbar().gameModeButton().doClick();
            assertEquals(saved,camera.view());
            s.modeToolbar().removePlayerButton().doClick(); assertNull(owner.player());
            assertEquals(0,owner.cellularTicks()); assertEquals(revision,owner.world().mutationRevision());
        });
    }
}
