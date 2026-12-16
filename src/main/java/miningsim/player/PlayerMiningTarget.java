package miningsim.player;

import miningsim.block.FixedBlockWorld;
import miningsim.world.World;

/** Read-only selection of the first surface of the block under a world-space cursor. */
public final class PlayerMiningTarget {
    public record Selection(FixedBlockWorld.Block block, BlockAccessibility.Face face, double x, double y,
                            BlockAccessibility.Result accessibility) { }
    private PlayerMiningTarget() { }

    public static Selection select(World world, FixedBlockWorld blocks, PlayerSnapshot player, double cx, double cy) {
        if (world == null || blocks == null || player == null || !Double.isFinite(cx) || !Double.isFinite(cy)
                || cx < 0 || cy < 0 || cx >= world.width() || cy >= world.height()) return null;
        var b = blocks.blockAt((int)Math.floor(cx), (int)Math.floor(cy));
        if (b == null) return null;
        double ox = player.x(), oy = player.y() - (player.posture() == PlayerSnapshot.Posture.STANDING ? 13 : 8);
        double dx = cx - ox, dy = cy - oy;
        int size = blocks.rockBlockSizeCells();
        double minX = b.x(), maxX = b.x() + size, minY = b.y(), maxY = b.y() + size;
        if (ox >= minX && ox <= maxX && oy >= minY && oy <= maxY) return null;
        double tx = dx > 0 ? (minX - ox) / dx : dx < 0 ? (maxX - ox) / dx : Double.NEGATIVE_INFINITY;
        double ty = dy > 0 ? (minY - oy) / dy : dy < 0 ? (maxY - oy) / dy : Double.NEGATIVE_INFINITY;
        double t = Math.max(tx, ty);
        if (!Double.isFinite(t) || t < 0 || t > 1 || tx == ty) return null;
        BlockAccessibility.Face face;
        double x, y;
        if (tx > ty) {
            face = dx > 0 ? BlockAccessibility.Face.LEFT : BlockAccessibility.Face.RIGHT;
            x = dx > 0 ? minX : maxX; y = oy + t * dy;
        } else {
            face = dy > 0 ? BlockAccessibility.Face.TOP : BlockAccessibility.Face.BOTTOM;
            x = ox + t * dx; y = dy > 0 ? minY : maxY;
        }
        var result = BlockAccessibility.check(world, blocks, player, b, x, y, face);
        return new Selection(b, face, x, y, result);
    }
}
