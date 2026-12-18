package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;
import miningsim.render.PlayerSprite;
import org.junit.jupiter.api.Test;

class PlayerSpriteTest {
    @Test void matchesJava2dTransformAndClipsOnlyFullyOutside() {
        var camera = new Camera2D();
        for (double zoom : new double[]{0.5, 2, 9, 16}) {
            camera.restore(new Camera2D.View(4.25, 3.75, zoom));
            for (var posture : PlayerSnapshot.Posture.values()) for (var facing : PlayerSnapshot.Facing.values())
                for (var lifecycle : PlayerSnapshot.Lifecycle.values()) {
                    var player = new PlayerSnapshot(20, 25, facing, posture, lifecycle);
                    var sprite = PlayerSprite.prepare(player, camera, 1000, 1000);
                    assertNotNull(sprite);
                    assertEquals(camera.worldToScreenX(player.x()), sprite.x() + sprite.width()/2, 1e-9);
                    assertEquals(camera.worldToScreenY(player.y()), sprite.y() + sprite.height(), 1e-9);
                    assertEquals(12*zoom, sprite.width(), 1e-9);
                    assertEquals((posture == PlayerSnapshot.Posture.STANDING ? 18 : 12)*zoom, sprite.height(), 1e-9);
                    assertEquals(facing == PlayerSnapshot.Facing.LEFT, sprite.left());
                    assertEquals(posture == PlayerSnapshot.Posture.CROUCHING, sprite.crouching());
                }
        }
        assertNull(PlayerSprite.prepare(null, camera, 100, 100));
        camera.restore(new Camera2D.View(100,100,2));
        assertNull(PlayerSprite.prepare(PlayerSnapshot.standing(20,25), camera, 100, 100));
        camera.restore(new Camera2D.View(20,10,2));
        assertNotNull(PlayerSprite.prepare(PlayerSnapshot.standing(20,25), camera, 1, 100));
    }
}
