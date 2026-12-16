package miningsim.player;

import miningsim.block.FixedBlockWorld;
import miningsim.world.Material;
import miningsim.world.World;

/** Read-only owner-thread geometry query; all coordinates are world cells, Y down. */
public final class BlockAccessibility {
    public enum Result { ACCESSIBLE, OUT_OF_REACH, BLOCKED, INVALID_TARGET }
    public enum Face { LEFT, RIGHT, TOP, BOTTOM }
    public static final double REACH = 15;

    private BlockAccessibility() { }

    /** Accessibility to a cell centre; occupancy and collider checks belong to the caller. */
    public static Result checkCellCentre(World world, PlayerSnapshot player, int x, int y) {
        if (world == null || player == null || !world.contains(x, y)) return Result.INVALID_TARGET;
        double ox = player.x(), oy = player.y() - (player.posture() == PlayerSnapshot.Posture.STANDING ? 13 : 8);
        if (ox < 0 || ox >= world.width() || oy < 0 || oy >= world.height()) return Result.INVALID_TARGET;
        double tx = x + 0.5, ty = y + 0.5;
        if (Math.hypot(tx - ox, ty - oy) > REACH) return Result.OUT_OF_REACH;
        return trace(world, ox, oy, tx, ty) ? Result.ACCESSIBLE : Result.BLOCKED;
    }

    /** Accessibility of an exposed cell's upper-face centre; outside the world is blocked. */
    public static Result checkUpperCell(World world, PlayerSnapshot player, int x, int y) {
        if (world == null || player == null || !world.contains(x, y)) return Result.INVALID_TARGET;
        double ox = player.x(), oy = player.y() - (player.posture() == PlayerSnapshot.Posture.STANDING ? 13 : 8);
        if (ox < 0 || ox >= world.width() || oy < 0 || oy >= world.height()) return Result.INVALID_TARGET;
        double tx = x + 0.5, ty = y;
        if (Math.hypot(tx - ox, ty - oy) > REACH) return Result.OUT_OF_REACH;
        if (!clear(world, x, y - 1)) return Result.BLOCKED;
        return trace(world, ox, oy, tx, ty) ? Result.ACCESSIBLE : Result.BLOCKED;
    }

    /** The block is a selection snapshot, not an authority; stale position or ID is rejected. */
    public static Result check(World world, FixedBlockWorld blocks, PlayerSnapshot player,
                               FixedBlockWorld.Block selected, double x, double y, Face face) {
        if (world == null || blocks == null || player == null || selected == null || face == null
                || !blocks.ownsWorld(world) || !Double.isFinite(x) || !Double.isFinite(y)) return Result.INVALID_TARGET;
        int bx = selected.x(), by = selected.y(), size = blocks.rockBlockSizeCells();
        var current = blocks.blockAt(bx, by);
        if (current == null || current.id() != selected.id() || current.x() != bx || current.y() != by
                || x < 0 || x >= world.width() || y < 0 || y >= world.height()) return Result.INVALID_TARGET;
        for (int cy = by; cy < by + size; cy++) for (int cx = bx; cx < bx + size; cx++) {
            if (!world.contains(cx, cy)) return Result.INVALID_TARGET;
            Material material = world.get(cx, cy);
            if (!material.isFixedRock() || !material.rockSubstance().equals(current.substance())) return Result.INVALID_TARGET;
        }
        boolean valid = switch (face) {
            case LEFT -> x == bx && y > by && y < by + size;
            case RIGHT -> x == bx + size && y > by && y < by + size;
            case TOP -> y == by && x > bx && x < bx + size;
            case BOTTOM -> y == by + size && x > bx && x < bx + size;
        };
        if (!valid) return Result.INVALID_TARGET;
        double ox = player.x(), oy = player.y() - (player.posture() == PlayerSnapshot.Posture.STANDING ? 13 : 8);
        if (!Double.isFinite(ox) || !Double.isFinite(oy) || ox < 0 || ox >= world.width() || oy < 0 || oy >= world.height()) return Result.INVALID_TARGET;
        if (Math.hypot(x - ox, y - oy) > REACH) return Result.OUT_OF_REACH;
        int outsideX = switch (face) { case LEFT -> bx - 1; case RIGHT -> bx + size; default -> approachCell(x, ox); };
        int outsideY = switch (face) { case TOP -> by - 1; case BOTTOM -> by + size; default -> approachCell(y, oy); };
        if (!clear(world, outsideX, outsideY)) return Result.BLOCKED;
        return trace(world, ox, oy, x, y) ? Result.ACCESSIBLE : Result.BLOCKED;
    }

    /** Cell containing the ray immediately before its endpoint, or floor for a stationary axis. */
    private static int approachCell(double target, double origin) {
        int cell = (int)Math.floor(target);
        return target == cell && origin < target ? cell - 1 : cell;
    }

    private static boolean clear(World world, int x, int y) {
        if (!world.contains(x, y)) return false;
        Material m = world.get(x, y);
        return m == Material.AIR || m == Material.WATER;
    }

    private static boolean trace(World world, double ox, double oy, double tx, double ty) {
        double dx = tx - ox, dy = ty - oy;
        int sx = Double.compare(dx, 0), sy = Double.compare(dy, 0);
        // At a starting grid line, select the cell entered by the ray.
        int x = (int)Math.floor(ox), y = (int)Math.floor(oy);
        if (sx < 0 && ox == x) x--;
        if (sy < 0 && oy == y) y--;
        if (dx == 0 && dy == 0) return true;
        double nextX = sx == 0 ? Double.POSITIVE_INFINITY : ((sx > 0 ? x + 1.0 : x) - ox) / dx;
        double nextY = sy == 0 ? Double.POSITIVE_INFINITY : ((sy > 0 ? y + 1.0 : y) - oy) / dy;
        // Reach bounds the number of grid crossings; fail closed if numerical assumptions fail.
        for (int i = 0; i < 64; i++) {
            if (!clear(world, x, y)) return false;
            double next = Math.min(nextX, nextY);
            if (next >= 1) return true;
            if (nextX == nextY) {
                if (!clear(world, x + sx, y) && !clear(world, x, y + sy)) return false;
                x += sx; y += sy;
            } else if (nextX < nextY) x += sx;
            else y += sy;
            nextX = sx == 0 ? Double.POSITIVE_INFINITY : ((sx > 0 ? x + 1.0 : x) - ox) / dx;
            nextY = sy == 0 ? Double.POSITIVE_INFINITY : ((sy > 0 ? y + 1.0 : y) - oy) / dy;
        }
        return false;
    }
}
