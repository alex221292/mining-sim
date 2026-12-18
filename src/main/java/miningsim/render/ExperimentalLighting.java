package miningsim.render;

import miningsim.player.PlayerSnapshot;

/** Visual-only lighting rules. Coordinates and radius are in world cells, with y down. */
public final class ExperimentalLighting {
    public static final double RADIUS = 48.0;
    public static final double INTENSITY = 0.65;
    public static final double RED = 1.0, GREEN = 0.92, BLUE = 0.80;
    public static final double SANDBOX_FLOOR = 0.15;

    private ExperimentalLighting() { }

    public record Source(double x, double y, double radius, double intensity,
                         double red, double green, double blue) {
        public Source {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(radius)
                    || !Double.isFinite(intensity) || !Double.isFinite(red)
                    || !Double.isFinite(green) || !Double.isFinite(blue)
                    || radius <= 0 || intensity < 0 || red < 0 || green < 0 || blue < 0)
                throw new IllegalArgumentException("Invalid visual light");
        }
    }

    public static Source playerSource(PlayerSnapshot player) {
        return player == null ? null : new Source(player.x(), player.y() - player.height() / 2, RADIUS, INTENSITY, RED, GREEN, BLUE);
    }

    public static double falloff(Source source, double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Invalid light sample");
        if (source == null) return 0;
        double t = Math.max(0, 1 - Math.hypot(x - source.x(), y - source.y()) / source.radius());
        return source.intensity() * t * t * (3 - 2 * t);
    }

    /** Reference composition for a single color channel; unknown sky is supplied as zero. */
    public static double channel(double sky, double local, double color, boolean sandbox) {
        if (!Double.isFinite(sky) || !Double.isFinite(local) || !Double.isFinite(color)
                || sky < 0 || local < 0 || color < 0) throw new IllegalArgumentException("Invalid light contribution");
        return Math.min(1, sky + (sandbox ? SANDBOX_FLOOR : 0) + local * color);
    }

}
