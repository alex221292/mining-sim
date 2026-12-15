package miningsim.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import miningsim.player.PlayerSnapshot;

/** Cached presentation only. Image pixels represent one quarter of a world cell. */
public final class PlayerPresentation {
    private final BufferedImage standing;
    private final BufferedImage crouching;

    public PlayerPresentation() {
        this(load("standing.png", 48, 72), load("crouching.png", 48, 48));
    }

    private PlayerPresentation(BufferedImage standing, BufferedImage crouching) {
        this.standing = standing;
        this.crouching = crouching;
    }

    public static BufferedImage load(String name, int width, int height) {
        String path = "/miningsim/player/" + name;
        try (InputStream input = PlayerPresentation.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing player image: " + path);
            BufferedImage image = ImageIO.read(input);
            if (image == null || image.getWidth() != width || image.getHeight() != height || !image.getColorModel().hasAlpha())
                throw new IllegalStateException("Invalid player image: " + path);
            return image;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load player image: " + path, e);
        }
    }

    public void draw(Graphics2D graphics, PlayerSnapshot player, double feetX, double feetY, double zoom) {
        BufferedImage image = player.posture() == PlayerSnapshot.Posture.STANDING ? standing : crouching;
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            AffineTransform transform = new AffineTransform();
            transform.translate(feetX, feetY);
            transform.scale((player.facing() == PlayerSnapshot.Facing.RIGHT ? 1 : -1) * zoom / 4, zoom / 4);
            transform.translate(-image.getWidth() / 2.0, -image.getHeight());
            g.drawImage(image, transform, null);
        } finally {
            g.dispose();
        }
    }
}
