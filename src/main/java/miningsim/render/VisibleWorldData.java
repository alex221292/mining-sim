package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.GeologyProfile;
import miningsim.world.Material;
import miningsim.world.World;

/** Reusable viewport-bounded IDs; bit 6 marks water edges or sky, bit 7 rock background. */
public final class VisibleWorldData {
    public static final int WATER_EDGE = 64;
    private byte[] cells = new byte[0];
    private int left, top, width, height;
    public void prepare(World world, GeologyProfile profile, Camera2D camera, int viewportWidth, int viewportHeight) {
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
            if (material == Material.WATER && waterEdge(world, x, y)) id |= WATER_EDGE;
            cells[i++] = (byte) id;
        }
    }
    // This local presentation heuristic does not determine whether water is moving.
    private static boolean waterEdge(World world, int x, int y) {
        if (y == 0 || y + 1 >= world.height() || world.get(x, y - 1) != Material.AIR) return false;
        if (!((x > 0 && world.get(x - 1, y) == Material.WATER)
                || (x + 1 < world.width() && world.get(x + 1, y) == Material.WATER))) return false;
        Material below = world.get(x, y + 1);
        return below == Material.WATER || below.category() == Material.Category.STATIC
                || below.category() == Material.Category.GRANULAR;
    }
    public byte[] cells() { return cells; }
    public int left() { return left; }
    public int top() { return top; }
    public int width() { return width; }
    public int height() { return height; }
    public int size() { return width * height; }
}
