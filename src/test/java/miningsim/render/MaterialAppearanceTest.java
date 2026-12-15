package miningsim.render;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import miningsim.app.Camera2D;
import miningsim.block.FixedBlockSession;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class MaterialAppearanceTest {
    private static final Material[] MATERIALS = {Material.STONE, Material.GRANITE, Material.LIMESTONE, Material.MARBLE,
            Material.SAND, Material.SOIL, Material.GRAVEL, Material.STONE_GRIT, Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT};

    @Test void palettesAreDistinctStableAndBounded() {
        var colors = new HashSet<Integer>();
        for (var material : MATERIALS) {
            assertTrue(colors.add(Java2DRenderer.materialPixel(material, 11, 19)), material.toString());
            var variations = new HashSet<Integer>();
            for (int y = 0; y < 64; y++) for (int x = 0; x < 64; x++) {
                int pixel = Java2DRenderer.materialPixel(material, x, y);
                assertEquals(pixel, Java2DRenderer.materialPixel(material, x + 64, y + 64));
                variations.add(pixel);
                int base = Java2DRenderer.materialColor(material);
                for (int shift = 0; shift <= 16; shift += 8)
                    assertTrue(Math.abs(((pixel >>> shift) & 255) - ((base >>> shift) & 255)) <= 20);
            }
            assertTrue(variations.size() > 1, material.toString());
        }
        assertEquals(Java2DRenderer.materialColor(Material.WATER), Java2DRenderer.materialPixel(Material.WATER, 5, 9));
    }

    @Test void renderAndSavePreserveSessionAndWorldCoordinates() throws Exception {
        for (int size : new int[]{4, 8}) {
            var world = new World(64, 65, World.Mode.BEDROCK_ENABLED);
            var session = new FixedBlockSession(world, 42, size);
            assertTrue(session.blocks().place(8, 8, false, Material.GRANITE));
            var block = session.blocks().blockAt(8, 8);
            world.set(30, 30, Material.MARBLE_GRIT);
            var ore = OreComposition.of(new OreComposition.Component(OreId.IRON, 1234));
            world.setGritOre(30, 30, ore);
            var before = new ByteArrayOutputStream(); FixedSessionIO.write(session, before);
            var renderer = new Java2DRenderer(64, 65);
            var camera = new Camera2D();
            var image = new BufferedImage(128, 130, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics();
            renderer.render(g, world, camera, 128, 130, null);
            int[] first = image.getRGB(0, 0, 128, 130, null, 0, 128);
            renderer.render(g, world, camera, 128, 130, null);
            assertArrayEquals(first, image.getRGB(0, 0, 128, 130, null, 0, 128));
            assertEquals(Java2DRenderer.materialPixel(Material.GRANITE, 8, 8), image.getRGB(16, 16));
            camera.pan(4, 4); camera.zoomAt(4, 0, 0);
            renderer.render(g, world, camera, 128, 130, null);
            assertEquals(Java2DRenderer.materialPixel(Material.GRANITE, 8, 8), image.getRGB(16, 16));
            camera.pan(-100, -100); renderer.render(g, world, camera, 128, 130, null);
            camera.pan(1000, 1000); renderer.render(g, world, camera, 128, 130, null);
            assertEquals(0, session.cellularTicks());
            assertEquals(block.id(), session.blocks().blockAt(8, 8).id());
            assertEquals(ore, world.gritOre(30, 30));
            var after = new ByteArrayOutputStream(); FixedSessionIO.write(session, after);
            assertArrayEquals(before.toByteArray(), after.toByteArray());
            var loaded = FixedSessionIO.read(new ByteArrayInputStream(before.toByteArray())).fixed();
            camera.reset(); renderer.render(g, loaded.world(), camera, 128, 130, null);
            assertArrayEquals(first, image.getRGB(0, 0, 128, 130, null, 0, 128));
            world.set(31, 30, Material.SAND);
            renderer.render(g, world, camera, 128, 130, null);
            assertEquals(Java2DRenderer.materialPixel(Material.SAND, 31, 30), image.getRGB(62, 60));
            assertEquals(ore, world.gritOre(30, 30));
            g.dispose();
        }
    }
}
