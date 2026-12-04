package miningsim.player;

/** Immutable player state in world cells, anchored at the centre of the feet (Y down). */
public record PlayerSnapshot(double x, double y, Facing facing, Posture posture, Lifecycle lifecycle) {
    public static final double WIDTH = 6, STANDING_HEIGHT = 18, CROUCHING_HEIGHT = 12;
    public enum Facing { LEFT, RIGHT }
    public enum Posture { STANDING }
    public enum Lifecycle { ACTIVE }

    public PlayerSnapshot {
        if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalArgumentException("Player position must be finite");
        java.util.Objects.requireNonNull(facing);
        java.util.Objects.requireNonNull(posture);
        java.util.Objects.requireNonNull(lifecycle);
    }
    public static PlayerSnapshot standing(double x, double y) {
        return new PlayerSnapshot(x, y, Facing.RIGHT, Posture.STANDING, Lifecycle.ACTIVE);
    }
    public double minX() { return x - WIDTH / 2; }
    public double maxX() { return x + WIDTH / 2; }
    public double minY() { return y - STANDING_HEIGHT; }
    public double maxY() { return y; }
}
