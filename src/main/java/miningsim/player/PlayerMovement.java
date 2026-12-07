package miningsim.player;

import miningsim.world.World;

/** Local, deterministic axis sweeps in cells; world bounds are solid. */
public final class PlayerMovement {
    public static final double DT = 1.0 / 60.0;
    private static final MovementConfig CONFIG = MovementConfig.DEFAULT;
    private PlayerMovement() { }

    public static boolean grounded(World world, double x, double y) {
        if (y != Math.floor(y)) return false;
        if (y == world.height()) return true;
        int row = (int)y;
        if (row < 0 || row >= world.height()) return false;
        for (int col = (int)Math.floor(x - 3); col < (int)Math.ceil(x + 3); col++)
            if (col >= 0 && col < world.width() && !PlayerPlacement.passable(world.get(col, row))) return true;
        return false;
    }

    /** Sweeps one axis through every crossed cell boundary; exact touching is allowed. */
    private static double sweepX(World w, double x, double y, double dx) {
        double result = Math.max(3, Math.min(w.width() - 3, x + dx));
        if (dx > 0) {
            for (int col = (int)Math.floor(x + 3); col < Math.ceil(result + 3); col++)
                for (int row = (int)Math.floor(y - 18); row < Math.ceil(y); row++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return col - 3;
        } else if (dx < 0) {
            for (int col = (int)Math.ceil(x - 3) - 1; col >= Math.floor(result - 3); col--)
                for (int row = (int)Math.floor(y - 18); row < Math.ceil(y); row++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return col + 4;
        }
        return result;
    }

    private static double sweepY(World w, double x, double y, double dy) {
        double result = Math.max(18, Math.min(w.height(), y + dy));
        if (dy > 0) {
            for (int row = (int)Math.floor(y); row < Math.ceil(result); row++)
                for (int col = (int)Math.floor(x - 3); col < Math.ceil(x + 3); col++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return row;
        } else if (dy < 0) {
            for (int row = (int)Math.ceil(y - 18) - 1; row >= Math.floor(result - 18); row--)
                for (int col = (int)Math.floor(x - 3); col < Math.ceil(x + 3); col++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return row + 19;
        }
        return result;
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, boolean jump) {
        return tick(world, p, direction, jump, false);
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, boolean jump, boolean runRequested) {
        direction = Integer.compare(direction, 0);
        if (!PlayerPlacement.canPlace(world, p.x(), p.y()))
            return new PlayerSnapshot(p.x(), p.y(), p.facing(), p.posture(), p.lifecycle(), 0, 0, false, true);
        boolean onGround = p.velocityY() >= 0 && grounded(world, p.x(), p.y());
        var facing = direction < 0 ? PlayerSnapshot.Facing.LEFT : direction > 0 ? PlayerSnapshot.Facing.RIGHT : p.facing();
        double target = targetSpeed(direction, runRequested);
        double acceleration = onGround ? CONFIG.acceleration() : CONFIG.airAcceleration();
        double vx = p.velocityX();
        double remaining = DT;
        if (direction != 0 && vx * direction < 0) {
            double brakingTime = Math.min(remaining, Math.abs(vx) / CONFIG.deceleration());
            vx += direction * CONFIG.deceleration() * brakingTime;
            remaining -= brakingTime;
            if (brakingTime < DT) vx = 0;
        }
        double rate = direction == 0 || vx * direction > Math.abs(target) ? CONFIG.deceleration() : acceleration;
        vx += Math.max(-rate * remaining, Math.min(rate * remaining, target - vx));
        double vy = p.velocityY();
        boolean jumping = jump && onGround && p.lifecycle() == PlayerSnapshot.Lifecycle.ACTIVE;
        if (jumping) { vy = -Math.sqrt(2 * CONFIG.gravity() * CONFIG.jumpHeight()); onGround = false; }
        double x = p.x(), y = p.y();
        double intendedX = x + vx * DT;
        double movedX = sweepX(world, x, y, vx * DT);
        if (movedX != intendedX && onGround && direction != 0 && !jumping) {
            for (int height = 1; height <= CONFIG.maxStep(); height++) {
                double raised = sweepY(world, x, y, -height);
                if (raised != y - height) break;
                double across = sweepX(world, x, raised, vx * DT);
                if (across == intendedX && grounded(world, across, raised)) {
                    y = raised; movedX = across; break;
                }
            }
        }
        if (movedX != intendedX) vx = 0;
        x = movedX;
        if (onGround && vy >= 0) vy = 0;
        double nextVy = Math.min(CONFIG.terminalFallSpeed(), vy + CONFIG.gravity() * DT);
        double dy = (vy + nextVy) * 0.5 * DT;
        double movedY = sweepY(world, x, y, dy);
        if (movedY != y + dy) nextVy = 0;
        y = movedY;
        boolean supported = nextVy >= 0 && grounded(world, x, y);
        if (supported) nextVy = 0;
        return new PlayerSnapshot(x, y, facing, p.posture(), p.lifecycle(), vx, nextVy, supported, false);
    }

    public static double targetSpeed(int direction, boolean runRequested) {
        return Integer.compare(direction, 0) * (runRequested ? CONFIG.runSpeed() : CONFIG.walkSpeed());
    }
}
