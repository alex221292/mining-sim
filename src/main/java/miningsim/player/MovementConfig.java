package miningsim.player;

/** Fixed movement parameters in cells, seconds and their derivatives. */
public record MovementConfig(double walkSpeed, double acceleration, double deceleration,
                             double airAcceleration, double gravity, double jumpHeight,
                             double terminalFallSpeed, int maxStep) {
    public static final MovementConfig DEFAULT = new MovementConfig(20, 160, 240, 80, 120, 4, 200, 2);
}
