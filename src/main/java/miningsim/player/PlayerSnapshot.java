package miningsim.player;

/** Immutable player state in world cells, anchored at the centre of the feet (Y down). */
public record PlayerSnapshot(double x, double y, Facing facing, Posture posture, Lifecycle lifecycle,
                             double velocityX, double velocityY, boolean grounded, boolean overlap, LocomotionMode locomotionMode) {
    public static final double WIDTH = 6, STANDING_HEIGHT = 18, CROUCHING_HEIGHT = 12;
    public enum Facing { LEFT, RIGHT }
    public enum Posture { STANDING, CROUCHING }
    public enum Lifecycle { ACTIVE, BURIED, CRUSHED }
    public enum LocomotionMode { NORMAL, SWIMMING }

    public PlayerSnapshot {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(velocityX) || !Double.isFinite(velocityY)) throw new IllegalArgumentException("Player state must be finite");
        java.util.Objects.requireNonNull(facing);
        java.util.Objects.requireNonNull(posture);
        java.util.Objects.requireNonNull(lifecycle);
        java.util.Objects.requireNonNull(locomotionMode);
    }
    public PlayerSnapshot(double x, double y, Facing facing, Posture posture, Lifecycle lifecycle,
                          double velocityX, double velocityY, boolean grounded, boolean overlap) {
        this(x, y, facing, posture, lifecycle, velocityX, velocityY, grounded, overlap, LocomotionMode.NORMAL);
    }
    public PlayerSnapshot(double x, double y, Facing facing, Posture posture, Lifecycle lifecycle) {
        this(x, y, facing, posture, lifecycle, 0, 0, false, false);
    }
    public static PlayerSnapshot standing(double x, double y) {
        return new PlayerSnapshot(x, y, Facing.RIGHT, Posture.STANDING, Lifecycle.ACTIVE);
    }
    public double minX() { return x - WIDTH / 2; }
    public double maxX() { return x + WIDTH / 2; }
    public double height() { return height(posture); }
    public static double height(Posture posture) { return posture == Posture.STANDING ? STANDING_HEIGHT : CROUCHING_HEIGHT; }
    public double minY() { return y - height(); }
    public double maxY() { return y; }
}
