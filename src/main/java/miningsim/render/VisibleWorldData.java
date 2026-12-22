package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.GeologyProfile;
import miningsim.world.Material;
import miningsim.world.World;

/** Reusable viewport-bounded material and presentation codes, one byte per cell. */
public final class VisibleWorldData {
    public enum WaterDetail { FLAT, FIRST_EDGE, CONTOUR }
    public static final int WATER_EDGE = 64;
    public static final int CONTOUR_BASE = 129;
    public static final int OPEN_TOP = 1, OPEN_BOTTOM = 2, OPEN_LEFT = 4, OPEN_RIGHT = 8, CONTOUR_EDGE = 16;
    public static final int BACKGROUND_STRIDE = 32;
    public static final double CONTOUR_MIN_ZOOM = 4.0;
    private byte[] cells = new byte[0];
    private int left, top, width, height;
    public void prepare(World world, GeologyProfile profile, Camera2D camera, int viewportWidth, int viewportHeight) {
        prepare(world, profile, camera, viewportWidth, viewportHeight, waterDetail(camera.zoom()));
    }
    public static WaterDetail waterDetail(double zoom) {
        return zoom < CONTOUR_MIN_ZOOM ? WaterDetail.FLAT : WaterDetail.CONTOUR;
    }
    public void prepare(World world, GeologyProfile profile, Camera2D camera, int viewportWidth, int viewportHeight,
                        WaterDetail detail) {
        if (profile != null && (profile.width() != world.width() || profile.height() != world.height()))
            throw new IllegalArgumentException("Profile/world dimensions mismatch");
        var rect = camera.visibleCells(viewportWidth, viewportHeight, world.width(), world.height());
        left = rect.left(); top = rect.top(); width = rect.right() - left; height = rect.bottom() - top;
        int size = Math.multiplyExact(width, height);
        if (cells.length < size) cells = new byte[size];
        int i = 0;
        for (int y = top; y < rect.bottom(); y++) for (int x = left; x < rect.right(); x++) {
            Material material = world.get(x, y);
            int id = Byte.toUnsignedInt(material.id());
            if (material == Material.AIR && profile != null) id |= profile.rockAt(x, y + 0.5) ? 128 : 64;
            if (detail != WaterDetail.FLAT && material == Material.WATER) {
                if (detail == WaterDetail.CONTOUR) id = contour(world, profile, x, y, id);
                else if (waterEdge(world, x, y)) id |= WATER_EDGE;
            }
            cells[i++] = (byte) id;
        }
    }
    // This local presentation heuristic does not determine whether water is moving.
    private static boolean waterEdge(World world, int x, int y) {
        if (y == 0 || y + 1 >= world.height() || world.get(x, y - 1) != Material.AIR) return false;
        if (!((x > 0 && world.get(x - 1, y) == Material.WATER)
                || (x + 1 < world.width() && world.get(x + 1, y) == Material.WATER))) return false;
        Material below = world.get(x, y + 1);
        return edgeSupport(below);
    }
    private static boolean edgeSupport(Material below) {
        return below != null && (below == Material.WATER || below.category() == Material.Category.STATIC
                || below.category() == Material.Category.GRANULAR);
    }
    private static int contour(World world, GeologyProfile profile, int x, int y, int waterId) {
        Material top = y > 0 ? world.get(x, y - 1) : null;
        Material bottom = y + 1 < world.height() ? world.get(x, y + 1) : null;
        Material left = x > 0 ? world.get(x - 1, y) : null;
        Material right = x + 1 < world.width() ? world.get(x + 1, y) : null;
        int flags = (top == Material.AIR ? OPEN_TOP : 0) | (bottom == Material.AIR ? OPEN_BOTTOM : 0)
                | (left == Material.AIR ? OPEN_LEFT : 0) | (right == Material.AIR ? OPEN_RIGHT : 0);
        if (flags == 0) return waterId;
        if (top == Material.AIR && (left == Material.WATER || right == Material.WATER) && edgeSupport(bottom))
            flags |= CONTOUR_EDGE;
        int background = profile == null ? 0 : profile.rockAt(x, y + 0.5) ? 2 : 1;
        return CONTOUR_BASE + background * BACKGROUND_STRIDE + flags;
    }
    public byte[] cells() { return cells; }
    public int left() { return left; }
    public int top() { return top; }
    public int width() { return width; }
    public int height() { return height; }
    public int size() { return width * height; }
}
