package miningsim.player;

import miningsim.world.World;
import miningsim.world.Material;

/** Local, deterministic axis sweeps in cells; world bounds are solid. */
public final class PlayerMovement {
    public static final double DT = 1.0 / 60.0;
    private static final MovementConfig CONFIG = MovementConfig.DEFAULT;
    private static final double HALF_WIDTH = PlayerSnapshot.WIDTH / 2;
    private static final double IMMERSION_EPSILON = 1e-12;
    private static final double MAX_ESCAPE_BURIAL = 0.01;
    private PlayerMovement() { }

    public static boolean grounded(World world, double x, double y) {
        if (y != Math.floor(y)) return false;
        if (y == world.height()) return true;
        int row = (int)y;
        if (row < 0 || row >= world.height()) return false;
        for (int col = (int)Math.floor(x - HALF_WIDTH); col < (int)Math.ceil(x + HALF_WIDTH); col++)
            if (col >= 0 && col < world.width() && !PlayerPlacement.passable(world.get(col, row))) return true;
        return false;
    }

    /** Sweeps one axis through every crossed cell boundary; exact touching is allowed. */
    private static double sweepX(World w, double x, double y, double dx, double height) {
        double result = Math.max(HALF_WIDTH, Math.min(w.width() - HALF_WIDTH, x + dx));
        if (dx > 0) {
            for (int col = (int)Math.floor(x + HALF_WIDTH); col < Math.ceil(result + HALF_WIDTH); col++)
                for (int row = (int)Math.floor(y - height); row < Math.ceil(y); row++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return col - HALF_WIDTH;
        } else if (dx < 0) {
            for (int col = (int)Math.ceil(x - HALF_WIDTH) - 1; col >= Math.floor(result - HALF_WIDTH); col--)
                for (int row = (int)Math.floor(y - height); row < Math.ceil(y); row++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return col + 1 + HALF_WIDTH;
        }
        return result;
    }

    private static double sweepY(World w, double x, double y, double dy, double height) {
        double result = Math.max(height, Math.min(w.height(), y + dy));
        if (dy > 0) {
            for (int row = (int)Math.floor(y); row < Math.ceil(result); row++)
                for (int col = (int)Math.floor(x - HALF_WIDTH); col < Math.ceil(x + HALF_WIDTH); col++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return row;
        } else if (dy < 0) {
            for (int row = (int)Math.ceil(y - height) - 1; row >= Math.floor(result - height); row--)
                for (int col = (int)Math.floor(x - HALF_WIDTH); col < Math.ceil(x + HALF_WIDTH); col++)
                    if (!PlayerPlacement.passable(w.get(col, row))) return row + 1 + height;
        }
        return result;
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, boolean jump) {
        return tick(world, p, direction, jump, false);
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, boolean jump, boolean runRequested) {
        return tick(world, p, direction, jump, runRequested, false);
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, boolean jump, boolean runRequested, boolean crouchRequested) {
        return tick(world, p, direction, 0, jump, runRequested, crouchRequested);
    }

    public static PlayerSnapshot tick(World world, PlayerSnapshot p, int direction, int vertical, boolean jump, boolean runRequested, boolean crouchRequested) {
        if (p.lifecycle() != PlayerSnapshot.Lifecycle.ACTIVE)
            return new PlayerSnapshot(p.x(), p.y(), p.facing(), p.posture(), p.lifecycle(), 0, 0, false,
                    !PlayerPlacement.canPlace(world, p.x(), p.y(), p.posture()), p.locomotionMode());
        direction = Integer.compare(direction, 0);
        vertical = Integer.compare(vertical, 0);
        if (!PlayerPlacement.canPlace(world, p.x(), p.y(), p.posture()))
            return escapeGranularOverlap(world,p,direction);
        var posture = crouchRequested ? PlayerSnapshot.Posture.CROUCHING :
                PlayerPlacement.canPlace(world, p.x(), p.y()) ? PlayerSnapshot.Posture.STANDING : p.posture();
        double height = PlayerSnapshot.height(posture);
        double immersion = PlayerImmersion.calculate(world, p.x(), p.y(), posture);
        var mode = p.locomotionMode();
        if (mode == PlayerSnapshot.LocomotionMode.NORMAL && immersion >= CONFIG.swimEnter() - IMMERSION_EPSILON) mode = PlayerSnapshot.LocomotionMode.SWIMMING;
        else if (mode == PlayerSnapshot.LocomotionMode.SWIMMING && immersion <= CONFIG.swimExit() + IMMERSION_EPSILON) mode = PlayerSnapshot.LocomotionMode.NORMAL;
        if (mode == PlayerSnapshot.LocomotionMode.SWIMMING)
            return swim(world, p, posture, direction, vertical);
        boolean onGround = p.velocityY() >= 0 && grounded(world, p.x(), p.y());
        var facing = direction < 0 ? PlayerSnapshot.Facing.LEFT : direction > 0 ? PlayerSnapshot.Facing.RIGHT : p.facing();
        double target = targetSpeed(direction, runRequested, posture);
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
        boolean jumping = jump && p.posture() == PlayerSnapshot.Posture.STANDING && posture == PlayerSnapshot.Posture.STANDING && onGround && p.lifecycle() == PlayerSnapshot.Lifecycle.ACTIVE;
        if (jumping) { vy = -Math.sqrt(2 * CONFIG.gravity() * CONFIG.jumpHeight()); onGround = false; }
        double x = p.x(), y = p.y();
        double intendedX = x + vx * DT;
        double movedX = sweepX(world, x, y, vx * DT, height);
        if (movedX != intendedX && onGround && direction != 0 && !jumping) {
            for (int step = 1; step <= CONFIG.maxStep(); step++) {
                double raised = sweepY(world, x, y, -step, height);
                if (raised != y - step) break;
                double across = sweepX(world, x, raised, vx * DT, height);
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
        double movedY = sweepY(world, x, y, dy, height);
        if (movedY != y + dy) nextVy = 0;
        y = movedY;
        boolean supported = nextVy >= 0 && grounded(world, x, y);
        if (supported) nextVy = 0;
        return new PlayerSnapshot(x, y, facing, posture, p.lifecycle(), vx, nextVy, supported, false, mode);
    }

    /** Escape a tiny granular overlap without entering any new obstacle or increasing overlap. */
    private static PlayerSnapshot escapeGranularOverlap(World w, PlayerSnapshot p, int direction) {
        double height=PlayerSnapshot.height(p.posture());
        double area=PlayerBurial.calculate(w,p.x(),p.y(),p.posture());
        double x=p.x(), vx=0;
        if (area>0 && area<=MAX_ESCAPE_BURIAL && direction!=0) {
            double candidate=x+direction*CONFIG.crouchSpeed()*DT;
            if (escapeClear(w,x,p.y(),candidate,height) &&
                    PlayerBurial.calculate(w,candidate,p.y(),p.posture())<=area+1e-12) {
                x=candidate; vx=direction*CONFIG.crouchSpeed();
            }
        }
        var facing=direction<0?PlayerSnapshot.Facing.LEFT:direction>0?PlayerSnapshot.Facing.RIGHT:p.facing();
        return new PlayerSnapshot(x,p.y(),facing,p.posture(),p.lifecycle(),vx,0,
                grounded(w,x,p.y()),!PlayerPlacement.canPlace(w,x,p.y(),p.posture()),p.locomotionMode());
    }

    private static boolean escapeClear(World w,double oldX,double y,double newX,double height) {
        double left=newX-HALF_WIDTH,right=newX+HALF_WIDTH,top=y-height;
        if(left<0 || right>w.width() || top<0 || y>w.height()) return false;
        for(int cy=(int)Math.floor(top);cy<Math.ceil(y);cy++) for(int cx=(int)Math.floor(left);cx<Math.ceil(right);cx++) {
            var material=w.get(cx,cy);
            if(PlayerPlacement.passable(material)) continue;
            if(material.category()!=Material.Category.GRANULAR || cx+1<=oldX-HALF_WIDTH || cx>=oldX+HALF_WIDTH) return false;
        }
        return true;
    }

    private static PlayerSnapshot swim(World world, PlayerSnapshot p, PlayerSnapshot.Posture posture, int direction, int vertical) {
        double vx = p.velocityX(), vy = p.velocityY();
        double speed = Math.hypot(vx, vy);
        if (speed > CONFIG.swimSpeed()) { vx *= CONFIG.swimSpeed() / speed; vy *= CONFIG.swimSpeed() / speed; }
        double length = Math.hypot(direction, vertical);
        double tx = length == 0 ? 0 : direction * CONFIG.swimSpeed() / length;
        double ty = length == 0 ? 0 : vertical * CONFIG.swimSpeed() / length;
        double dx = tx - vx, dy = ty - vy, delta = Math.hypot(dx, dy);
        double limit = (length == 0 ? CONFIG.swimDeceleration() : CONFIG.swimAcceleration()) * DT;
        if (delta > 0) { double factor = Math.min(1, limit / delta); vx += dx * factor; vy += dy * factor; }
        double x = sweepX(world, p.x(), p.y(), vx * DT, PlayerSnapshot.height(posture));
        if (x != p.x() + vx * DT) vx = 0;
        double y = sweepY(world, x, p.y(), vy * DT, PlayerSnapshot.height(posture));
        if (y != p.y() + vy * DT) vy = 0;
        var facing = direction < 0 ? PlayerSnapshot.Facing.LEFT : direction > 0 ? PlayerSnapshot.Facing.RIGHT : p.facing();
        return new PlayerSnapshot(x, y, facing, posture, p.lifecycle(), vx, vy, vy >= 0 && grounded(world, x, y), false, PlayerSnapshot.LocomotionMode.SWIMMING);
    }

    public static double targetSpeed(int direction, boolean runRequested) {
        return targetSpeed(direction, runRequested, PlayerSnapshot.Posture.STANDING);
    }
    public static double targetSpeed(int direction, boolean runRequested, PlayerSnapshot.Posture posture) {
        return Integer.compare(direction, 0) * (posture == PlayerSnapshot.Posture.CROUCHING ? CONFIG.crouchSpeed() : runRequested ? CONFIG.runSpeed() : CONFIG.walkSpeed());
    }
}
