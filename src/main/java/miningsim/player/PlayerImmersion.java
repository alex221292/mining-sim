package miningsim.player;

import miningsim.world.Material;
import miningsim.world.World;

/** Water intersection area of a half-open player AABB; outside the world is dry. */
public final class PlayerImmersion {
    private PlayerImmersion() { }

    public static double calculate(World world, double x, double y, PlayerSnapshot.Posture posture) {
        double left = x - PlayerSnapshot.WIDTH / 2, right = x + PlayerSnapshot.WIDTH / 2;
        double height = PlayerSnapshot.height(posture), top = y - height;
        double area = 0;
        for (int cy = Math.max(0, (int)Math.floor(top)); cy < Math.min(world.height(), (int)Math.ceil(y)); cy++) {
            double h = Math.min(y, cy + 1.0) - Math.max(top, cy);
            for (int cx = Math.max(0, (int)Math.floor(left)); cx < Math.min(world.width(), (int)Math.ceil(right)); cx++) {
                if (world.get(cx, cy) == Material.WATER)
                    area += h * (Math.min(right, cx + 1.0) - Math.max(left, cx));
            }
        }
        return Math.max(0, Math.min(1, area / (PlayerSnapshot.WIDTH * height)));
    }
}
