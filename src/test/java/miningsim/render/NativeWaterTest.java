package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeWaterTest {
    private final World world = new World(12, 12);
    private final Camera2D camera = new Camera2D();
    private final VisibleWorldData data = new VisibleWorldData();

    private void set(int x, int y, Material m) { world.set(x, y, m); }
    private void prepare() { camera.restore(new Camera2D.View(0, 0, 2)); data.prepare(world, null, camera, 24, 24); }
    private boolean edge(int x, int y) {
        return (Byte.toUnsignedInt(data.cells()[(y-data.top())*data.width()+x-data.left()]) & VisibleWorldData.WATER_EDGE) != 0;
    }
    @Test void allSupportCategoriesAndTwoCellPuddles() {
        for (Material below : Material.values()) {
            if (below == Material.BEDROCK) continue; // Immutable: tested using the generated bottom row below.
            world.clear();
            set(4, 4, Material.WATER); set(5, 4, Material.WATER);
            set(4, 5, below); set(5, 5, below); prepare();
            boolean supported = below == Material.WATER || below.category() == Material.Category.STATIC
                    || below.category() == Material.Category.GRANULAR;
            assertEquals(supported, edge(4, 4), below.toString());
            assertEquals(supported, edge(5, 4), below.toString());
        }
        World bedrock = new World(12, 12, World.Mode.BEDROCK_ENABLED);
        bedrock.set(4, 10, Material.WATER); bedrock.set(5, 10, Material.WATER);
        data.prepare(bedrock, null, camera, 24, 24);
        assertTrue(edge(4, 10)); assertTrue(edge(5, 10));
    }
    @Test void isolatedColumnCeilingAndWideFall() {
        set(2, 2, Material.WATER); set(2, 3, Material.WATER); set(2, 4, Material.WATER);
        set(5, 2, Material.WATER); set(6, 2, Material.WATER);
        set(5, 3, Material.WATER); set(6, 3, Material.WATER);
        set(8, 2, Material.WATER); set(9, 2, Material.WATER);
        set(8, 3, Material.STONE); set(9, 3, Material.STONE); set(8, 1, Material.WOOD);
        prepare();
        assertFalse(edge(2, 2)); assertFalse(edge(2, 3)); assertFalse(edge(2, 4));
        assertTrue(edge(5, 2)); assertTrue(edge(6, 2)); // Wide falling water can be misclassified.
        assertFalse(edge(8, 2)); assertTrue(edge(9, 2));
    }
    @Test void worldBoundsAndOffscreenNeighborsRemainActual() {
        set(0, 0, Material.WATER); set(1, 0, Material.WATER); set(0, 1, Material.STONE); set(1, 1, Material.STONE);
        set(0, 4, Material.WATER); set(1, 4, Material.WATER); set(0, 5, Material.SAND); set(1, 5, Material.SAND);
        set(10, 4, Material.WATER); set(11, 4, Material.WATER); set(10, 5, Material.SAND); set(11, 5, Material.SAND);
        prepare(); assertFalse(edge(0, 0)); assertFalse(edge(1, 0)); assertTrue(edge(0, 4)); assertTrue(edge(11, 4));
        for (double zoom : new double[]{1, 4, 16}) {
            camera.restore(new Camera2D.View(1, 4, zoom)); data.prepare(world, null, camera, 1, 1);
            assertEquals(1, data.left()); assertEquals(4, data.top()); assertTrue(edge(1, 4));
            camera.restore(new Camera2D.View(10, 4, zoom)); data.prepare(world, null, camera, 1, 1);
            assertTrue(edge(10, 4));
        }
        set(0, 4, Material.AIR);
        camera.restore(new Camera2D.View(1, 4, 4)); data.prepare(world, null, camera, 1, 1);
        assertFalse(edge(1, 4));
    }
    @Test void editsAndWorldReplacementAreFreshAndReadOnly() {
        set(3, 3, Material.WATER); set(4, 3, Material.WATER);
        set(3, 4, Material.STONE); set(4, 4, Material.STONE);
        long revision = world.mutationRevision(); prepare(); assertTrue(edge(3, 3));
        assertEquals(revision, world.mutationRevision()); assertEquals(Material.WATER, world.get(3, 3));
        set(4, 3, Material.AIR); prepare(); assertFalse(edge(3, 3));
        World replacement = new World(12, 12); data.prepare(replacement, null, camera, 24, 24);
        assertEquals(0, data.cells()[3 * data.width() + 3]); assertEquals(0, replacement.mutationRevision());
    }
}
