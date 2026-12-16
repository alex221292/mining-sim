package miningsim.player;

import miningsim.block.FixedBlockWorld;
import miningsim.world.World;

/** Read-only, bounded sampling of the exposed surfaces of the block under the cursor. */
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
        int size = blocks.rockBlockSizeCells();
        double minX = b.x(), maxX = b.x() + size, minY = b.y(), maxY = b.y() + size;
        if (ox >= minX && ox <= maxX && oy >= minY && oy <= maxY) return null;
        Selection best = null;
        for (var face : BlockAccessibility.Face.values()) for (int i=0; i<size; i++) {
            double x = switch(face) { case LEFT -> minX; case RIGHT -> maxX; default -> minX+i+0.5; };
            double y = switch(face) { case TOP -> minY; case BOTTOM -> maxY; default -> minY+i+0.5; };
            var result = BlockAccessibility.check(world, blocks, player, b, x, y, face);
            var candidate = new Selection(b, face, x, y, result);
            if (result == BlockAccessibility.Result.ACCESSIBLE) return candidate;
            if (best == null || rank(result) > rank(best.accessibility())) best = candidate;
        }
        return best;
    }

    private static int rank(BlockAccessibility.Result result) {
        return switch(result) { case ACCESSIBLE -> 3; case BLOCKED -> 2; case OUT_OF_REACH -> 1; case INVALID_TARGET -> 0; };
    }
}
