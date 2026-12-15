package miningsim;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import miningsim.player.PlayerSnapshot;
import miningsim.render.PlayerPresentation;
import org.junit.jupiter.api.Test;

class PlayerPresentationTest {
    @Test void resourcesAreTransparentAndValidated() {
        for (String name : new String[]{"standing", "crouching"}) {
            var image = PlayerPresentation.load(name + ".png", 48, name.equals("standing") ? 72 : 48);
            assertEquals(0, image.getRGB(0, 0) >>> 24);
            assertTrue(image.getColorModel().hasAlpha());
        }
        assertThrows(IllegalStateException.class, () -> PlayerPresentation.load("missing.png", 48, 72));
        assertThrows(IllegalStateException.class, () -> PlayerPresentation.load("broken.png", 48, 72));
        assertThrows(IllegalStateException.class, () -> PlayerPresentation.load("standing.png", 1, 1));
    }

    @Test void postureFacingAndLifecycleAreRenderedWithoutChangingSnapshot() {
        var renderer = new PlayerPresentation();
        for (var posture : PlayerSnapshot.Posture.values()) {
            BufferedImage reference = null;
            for (var lifecycle : PlayerSnapshot.Lifecycle.values()) {
                var p = new PlayerSnapshot(13, 30, PlayerSnapshot.Facing.RIGHT, posture, lifecycle);
                var right = render(renderer, p);
                var left = render(renderer, new PlayerSnapshot(13, 30, PlayerSnapshot.Facing.LEFT, posture, lifecycle));
                assertEquals(6, p.maxX() - p.minX());
                assertEquals(posture == PlayerSnapshot.Posture.STANDING ? 18 : 12, p.height());
                assertEquals(lifecycle, p.lifecycle());
                int count = 0;
                for (int y = 0; y < 100; y++) for (int x = 0; x < 100; x++) {
                    assertEquals(right.getRGB(x, y), left.getRGB(99 - x, y));
                    if ((right.getRGB(x, y) >>> 24) != 0) count++;
                    if (reference != null) assertEquals(reference.getRGB(x, y), right.getRGB(x, y));
                }
                assertTrue(count > 0);
                assertEquals(0, right.getRGB(50, 80) >>> 24);
                reference = right;
            }
        }
        var standing = render(renderer, PlayerSnapshot.standing(13, 30));
        var crouching = render(renderer, new PlayerSnapshot(13, 30, PlayerSnapshot.Facing.RIGHT, PlayerSnapshot.Posture.CROUCHING, PlayerSnapshot.Lifecycle.ACTIVE));
        assertNotEquals(standing.getRGB(50, 10), crouching.getRGB(50, 10));
    }

    private static BufferedImage render(PlayerPresentation renderer, PlayerSnapshot p) {
        var image = new BufferedImage(100, 100, BufferedImage.TYPE_INT_ARGB);
        var g = image.createGraphics();
        renderer.draw(g, p, 50, 80, 4);
        g.dispose();
        return image;
    }

    @Test void renderingDoesNotAffectDeterministicMovement() {
        var world = new miningsim.world.World(128, 100);
        for (int x = 0; x < 128; x++) world.set(x, 80, miningsim.world.Material.WOOD);
        var renderer = new PlayerPresentation();
        var withRendering = PlayerSnapshot.standing(30, 80);
        var withoutRendering = withRendering;
        for (int tick = 0; tick < 60; tick++) {
            for (int i = 0; i < 3; i++) render(renderer, withRendering);
            withRendering = miningsim.player.PlayerMovement.tick(world, withRendering, 1, tick == 10);
            withoutRendering = miningsim.player.PlayerMovement.tick(world, withoutRendering, 1, tick == 10);
            assertEquals(withoutRendering, withRendering);
        }
    }
}
