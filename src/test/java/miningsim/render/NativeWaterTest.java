package miningsim.render;

import miningsim.app.Camera2D;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static miningsim.render.VisibleWorldData.*;
import static org.junit.jupiter.api.Assertions.*;

class NativeWaterTest {
    private final World world = new World(12, 12);
    private final Camera2D camera = new Camera2D();
    private final VisibleWorldData data = new VisibleWorldData();

    private void set(int x, int y, Material m) { world.set(x, y, m); }
    private void prepare() { camera.restore(new Camera2D.View(0, 0, 4)); prepareContour(world, 48, 48); }
    private void prepareContour(World source, int width, int height) {
        data.prepare(source, null, camera, width, height, WaterDetail.CONTOUR);
    }
    private int code(int x, int y) {
        return Byte.toUnsignedInt(data.cells()[(y-data.top())*data.width()+x-data.left()]);
    }
    private int flags(int x, int y) {
        int code = code(x, y);
        return code < CONTOUR_BASE ? 0 : (code - CONTOUR_BASE) % BACKGROUND_STRIDE;
    }
    private boolean edge(int x, int y) {
        return (flags(x, y) & CONTOUR_EDGE) != 0;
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
        prepareContour(bedrock, 48, 48);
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
        assertEquals(OPEN_TOP | OPEN_LEFT | OPEN_RIGHT, flags(2, 2));
        assertEquals(OPEN_LEFT | OPEN_RIGHT, flags(2, 3));
        assertEquals(OPEN_BOTTOM | OPEN_LEFT | OPEN_RIGHT, flags(2, 4));
        assertTrue(edge(5, 2)); assertTrue(edge(6, 2)); // Wide falling water can be misclassified.
        assertFalse(edge(8, 2)); assertTrue(edge(9, 2));
        assertEquals(0, flags(8, 2) & OPEN_TOP);
    }
    @Test void worldBoundsAndOffscreenNeighborsRemainActual() {
        set(0, 0, Material.WATER); set(1, 0, Material.WATER); set(0, 1, Material.STONE); set(1, 1, Material.STONE);
        set(0, 4, Material.WATER); set(1, 4, Material.WATER); set(0, 5, Material.SAND); set(1, 5, Material.SAND);
        set(10, 4, Material.WATER); set(11, 4, Material.WATER); set(10, 5, Material.SAND); set(11, 5, Material.SAND);
        prepare(); assertFalse(edge(0, 0)); assertFalse(edge(1, 0)); assertTrue(edge(0, 4)); assertTrue(edge(11, 4));
        for (double zoom : new double[]{1, 4, 16}) {
            camera.restore(new Camera2D.View(1, 4, zoom)); prepareContour(world, 1, 1);
            assertEquals(1, data.left()); assertEquals(4, data.top()); assertTrue(edge(1, 4));
            camera.restore(new Camera2D.View(10, 4, zoom)); prepareContour(world, 1, 1);
            assertTrue(edge(10, 4));
        }
        set(0, 4, Material.AIR);
        camera.restore(new Camera2D.View(1, 4, 4)); prepareContour(world, 1, 1);
        assertFalse(edge(1, 4));
    }
    @Test void editsAndWorldReplacementAreFreshAndReadOnly() {
        set(3, 3, Material.WATER); set(4, 3, Material.WATER);
        set(3, 4, Material.STONE); set(4, 4, Material.STONE);
        long revision = world.mutationRevision(); prepare(); assertTrue(edge(3, 3));
        assertEquals(revision, world.mutationRevision()); assertEquals(Material.WATER, world.get(3, 3));
        set(4, 3, Material.AIR); prepare(); assertFalse(edge(3, 3));
        World replacement = new World(12, 12); prepareContour(replacement, 48, 48);
        assertEquals(0, data.cells()[3 * data.width() + 3]); assertEquals(0, replacement.mutationRevision());
    }
    @Test void diagonallyAdjacentDropsHaveNoJoinedFacesAndCarryTheirOwnBackground() {
        set(2, 2, Material.WATER); set(3, 3, Material.WATER);
        set(0, 2, Material.WATER); set(5, 11, Material.WATER);
        prepare();
        int allOpen = OPEN_TOP | OPEN_BOTTOM | OPEN_LEFT | OPEN_RIGHT;
        assertEquals(allOpen, flags(2, 2)); assertEquals(allOpen, flags(3, 3));
        assertEquals(0, flags(0, 2) & OPEN_LEFT);
        assertEquals(0, flags(5, 11) & OPEN_BOTTOM);
        int[] surface = new int[12], stone = new int[12];
        java.util.Arrays.fill(stone, 3);
        data.prepare(world, new miningsim.world.GeologyProfile(12, surface, stone), camera, 48, 48);
        assertEquals(CONTOUR_BASE + BACKGROUND_STRIDE + allOpen, code(2, 2));
        assertEquals(CONTOUR_BASE + 2 * BACKGROUND_STRIDE + allOpen, code(3, 3));
    }
    @Test void overviewUsesPlainIdsAndFirstComparisonKeepsItsOwnEncoding() {
        set(2, 2, Material.WATER); set(3, 2, Material.WATER);
        set(2, 3, Material.SAND); set(3, 3, Material.SAND);
        camera.restore(new Camera2D.View(0, 0, 3.99));
        data.prepare(world, null, camera, 48, 48);
        assertEquals(Material.WATER.id(), code(2, 2));
        data.prepare(world, null, camera, 48, 48, WaterDetail.FIRST_EDGE);
        assertEquals(Material.WATER.id() | WATER_EDGE, code(2, 2));
        camera.zoomAt(4, 0, 0);
        data.prepare(world, null, camera, 48, 48);
        assertTrue(edge(2, 2));
    }
    @Test void oneRowStepsBevelTowardConnectedLowerWaterAndKeepTheirRim() {
        set(4, 4, Material.WATER); set(5, 4, Material.WATER);
        for (int x = 2; x <= 7; x++) set(x, 5, Material.WATER);
        long revision = world.mutationRevision();
        prepare();
        assertEquals(BEVEL_BASE + BEVEL_LEFT + BEVEL_OTHER_WATER, code(4, 4));
        assertEquals(BEVEL_BASE + BEVEL_RIGHT + BEVEL_OTHER_WATER, code(5, 4));
        assertTrue(code(3, 5) < BEVEL_BASE); // Keep the connected lower surface flat.
        assertEquals(revision, world.mutationRevision());

        camera.restore(new Camera2D.View(4, 4, 16));
        prepareContour(world, 1, 1); // The entire lower row lies outside the viewport.
        assertEquals(BEVEL_BASE + BEVEL_LEFT + BEVEL_OTHER_WATER, code(4, 4));
        set(3, 5, Material.AIR);
        prepareContour(world, 1, 1);
        assertTrue(code(4, 4) < BEVEL_BASE);
        assertTrue(edge(4, 4));
    }
    @Test void aConnectedSingleCellUsesLowBumpButObstaclesPreserveTheOneSidedBevel() {
        set(4, 4, Material.WATER);
        for (int x = 3; x <= 5; x++) set(x, 5, Material.WATER);
        prepare();
        assertEquals(BEVEL_BASE + LOW_BUMP, code(4, 4));
        assertTrue(code(3, 5) < BEVEL_BASE);
        assertTrue(code(5, 5) < BEVEL_BASE);
        set(3, 4, Material.STONE);
        prepare();
        assertEquals(BEVEL_BASE + BEVEL_RIGHT, code(4, 4));
        set(4, 3, Material.WOOD); // Under a ceiling.
        prepare();
        assertTrue(code(4, 4) < BEVEL_BASE);
        set(4, 3, Material.AIR); set(4, 5, Material.AIR); // Only diagonal water remains.
        prepare();
        assertTrue(code(4, 4) < BEVEL_BASE);
    }
    @Test void lowBumpPackingKeepsItsBackgroundAndTracksChangesOutsideTheViewport() {
        set(4, 4, Material.WATER);
        for (int x = 3; x <= 5; x++) set(x, 5, Material.WATER);
        int[] surface = new int[12], stone = new int[12];
        var profile = new miningsim.world.GeologyProfile(12, surface, stone);
        camera.restore(new Camera2D.View(4, 4, 16));
        long revision = world.mutationRevision();
        data.prepare(world, profile, camera, 1, 1);
        int rockBevelBase = BEVEL_BASE + 2 * BEVEL_BACKGROUND_STRIDE;
        assertEquals(rockBevelBase + LOW_BUMP, code(4, 4));
        assertEquals(revision, world.mutationRevision());
        assertEquals(Material.WATER, world.get(4, 4));

        set(3, 5, Material.AIR);
        data.prepare(world, profile, camera, 1, 1);
        assertEquals(rockBevelBase + BEVEL_RIGHT + BEVEL_OTHER_AIR, code(4, 4));
        set(3, 5, Material.WATER);
        camera.zoomAt(3.99, 0, 0);
        data.prepare(world, profile, camera, 1, 1);
        assertEquals(Material.WATER.id(), code(4, 4));
    }
    @Test void bevelPreservesBackgroundAndDoesNotRunOnOverviewOrAtWorldBoundary() {
        set(0, 4, Material.WATER); set(0, 5, Material.WATER); set(1, 5, Material.WATER);
        set(4, 0, Material.WATER); set(4, 1, Material.WATER); set(5, 1, Material.WATER);
        prepare();
        assertEquals(BEVEL_BASE + BEVEL_RIGHT, code(0, 4));
        assertTrue(code(4, 0) < BEVEL_BASE);
        int[] surface = new int[12], stone = new int[12];
        var profile = new miningsim.world.GeologyProfile(12, surface, stone);
        data.prepare(world, profile, camera, 48, 48);
        assertEquals(BEVEL_BASE + 2 * BEVEL_BACKGROUND_STRIDE + BEVEL_RIGHT, code(0, 4));
        camera.zoomAt(3.99, 0, 0);
        data.prepare(world, profile, camera, 48, 48);
        assertEquals(Material.WATER.id(), code(0, 4));
    }
}
