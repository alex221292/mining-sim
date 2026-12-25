package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.swing.SwingUtilities;
import miningsim.block.FixedBlockSession;
import miningsim.persistence.FixedSessionIO;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class PlayerPersistenceIntegrationTest {
    @Test void loadedModeIsPausedAndPlayerCameraFollowsWithoutTick() throws Exception {
        for(var mode:FixedBlockSession.GameMode.values()) for(boolean previouslyPaused:new boolean[]{false,true}) {
            var original=new FixedBlockSession(new World(128,129,World.Mode.BEDROCK_ENABLED),1,4);
            original.spawnPlayer(90,90); original.setGameMode(mode);
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(original,out);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray()));
            SwingUtilities.invokeAndWait(()-> {
                var ui=new Main.Sandbox(false,4,(message,title)->true); ui.setSize(800,600);
                if(previouslyPaused) {
                    var e=new java.awt.event.KeyEvent(ui,java.awt.event.KeyEvent.KEY_PRESSED,0,0,java.awt.event.KeyEvent.VK_SPACE,' ');
                    for(var listener:ui.getKeyListeners()) listener.keyPressed(e);
                }
                ui.installLoaded(loaded);
                assertTrue(ui.paused()); assertEquals(mode,ui.fixedSession().gameMode()); assertEquals(0,ui.fixedSession().cellularTicks());
                if(mode==FixedBlockSession.GameMode.PLAYER) {
                    assertEquals("Empty",ui.toolLabel());
                    assertTrue(ui.camera().zoom()>=miningsim.app.PlayerCamera.MIN_PLAYER_ZOOM);
                    double sx=ui.camera().worldToScreenX(90),sy=ui.camera().worldToScreenY(81);
                    assertTrue(sx>=0 && sx<=800); assertTrue(sy>=0 && sy<=600);
                }
            });
        }
    }
}
