package miningsim.benchmark;

import java.awt.image.BufferedImage;
import miningsim.app.Camera2D;
import miningsim.generation.WorldGenerationConfig;
import miningsim.generation.WorldGenerator;
import miningsim.render.Java2DRenderer;
import miningsim.world.Material;
import miningsim.world.World;

/** Frozen pixel-buffer workloads; deliberately excludes the Swing block overlays and physics. */
public final class MaterialAppearanceBenchmark {
    public static void main(String[] args) {
        System.out.println("JVM " + System.getProperty("java.runtime.version") + "; headless seed 12345, world 800x401, viewport 800x600, zoom 2, camera 100,50, 100 warmup + 300 measured; no physics or Swing overlays");
        Material[] rocks = {Material.STONE, Material.GRANITE, Material.LIMESTONE, Material.MARBLE};
        Material[] loose = {Material.SAND, Material.SOIL, Material.GRAVEL, Material.STONE_GRIT, Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT};
        for (int size : new int[]{4, 8}) for (int scene = 0; scene < 3; scene++) {
            var session = WorldGenerator.generate(WorldGenerationConfig.preset(12345, size)).session();
            World world = scene == 2 ? session.world() : new World(800, 401);
            if (scene != 2) for (int y = 0; y < 401; y++) for (int x = 0; x < 800; x++) {
                Material[] palette = scene == 0 ? rocks : loose;
                int index = scene == 0 ? ((x / size) + (y / size) * 7) % palette.length : (x * 17 + y * 31 + (x / 7)) % palette.length;
                world.set(x, y, palette[index]);
            }
            var renderer = new Java2DRenderer(800, 401);
            var camera = new Camera2D(); camera.pan(100, 50);
            var image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
            var g = image.createGraphics(); long total = 0;
            for (int i = 0; i < 400; i++) {
                long start = System.nanoTime();
                renderer.render(g, world, camera, 800, 600, scene == 2 ? session.geologyProfile() : null);
                if (i >= 100) total += System.nanoTime() - start;
            }
            g.dispose();
            System.out.printf("block %dx%d %s: %.3f ms%n", size, size, new String[]{"dense-rock-cells", "dense-granular", "generated-mixed-background"}[scene], total / 300e6);
        }
    }
}
