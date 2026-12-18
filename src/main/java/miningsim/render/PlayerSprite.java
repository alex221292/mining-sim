package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.player.PlayerSnapshot;

/** Immutable screen-space sprite command, with the bottom centre anchored at the feet. */
public record PlayerSprite(double x, double y, double width, double height, boolean left, boolean crouching) {
    public static PlayerSprite prepare(PlayerSnapshot player, Camera2D camera, int width, int height) {
        if (player == null) return null;
        boolean crouching = player.posture() != PlayerSnapshot.Posture.STANDING;
        double w = 12 * camera.zoom(), h = (crouching ? 12 : 18) * camera.zoom();
        double x = camera.worldToScreenX(player.x()) - w / 2;
        double y = camera.worldToScreenY(player.y()) - h;
        if (x >= width || y >= height || x + w <= 0 || y + h <= 0) return null;
        return new PlayerSprite(x, y, w, h, player.facing() == PlayerSnapshot.Facing.LEFT, crouching);
    }
}
