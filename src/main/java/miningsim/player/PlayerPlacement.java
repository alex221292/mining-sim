package miningsim.player;

import miningsim.world.Material;
import miningsim.world.World;

/** Local, half-open AABB placement check; touching an obstacle is permitted. */
public final class PlayerPlacement {
    private PlayerPlacement() { }
    public static boolean passable(Material material) { return material == Material.AIR || material == Material.WATER; }
    public static boolean canPlace(World world, double x, double y) {
        return canPlace(world, x, y, PlayerSnapshot.Posture.STANDING);
    }
    public static boolean canPlace(World world, double x, double y, PlayerSnapshot.Posture posture) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) return false;
        double left=x-PlayerSnapshot.WIDTH/2, right=x+PlayerSnapshot.WIDTH/2;
        double top=y-PlayerSnapshot.height(posture), bottom=y;
        if (left<0 || top<0 || right>world.width() || bottom>world.height()) return false;
        for (int cy=(int)Math.floor(top); cy<(int)Math.ceil(bottom); cy++)
            for (int cx=(int)Math.floor(left); cx<(int)Math.ceil(right); cx++)
                if (!passable(world.get(cx,cy))) return false;
        return true;
    }
}
