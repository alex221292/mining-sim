package miningsim.block;

import java.util.List;
import miningsim.item.ItemRegistry;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Exploratory microbenchmark; not a simulation tick benchmark. */
public final class InventoryBenchmark {
    private static volatile long sink;
    private static OreComposition ore(int n) { return OreComposition.of(new OreComposition.Component(OreId.IRON, n)); }
    public static void main(String[] args) {
        for (int fractions : new int[]{1, 10_000}) {
            var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), new ItemRegistry(List.of()));
            for (int i = 1; i <= fractions; i++) inv.addBulk(Material.STONE_GRIT, ore(i), 50_000 / fractions);
            var sample = ore(1);
            run(inv, sample, 20_000);
            usage(inv, 20_000);
            long u = System.nanoTime(); usage(inv, 100_000); long usageElapsed = System.nanoTime() - u;
            long t = System.nanoTime(); run(inv, sample, 100_000); long elapsed = System.nanoTime() - t;
            System.out.printf("fractions=%d warmup=20000 measured=100000 usage ns/op=%.1f usage+add+remove ns/cycle=%.1f%n", fractions, usageElapsed / 100_000.0, elapsed / 100_000.0);
        }
    }
    private static void run(Inventory inv, OreComposition sample, int iterations) {
        for (int i = 0; i < iterations; i++) {
            sink = inv.usage().totalMassMg();
            inv.addBulk(Material.STONE_GRIT, sample, 1);
            inv.removeBulkFraction(Material.STONE_GRIT, sample, 1);
        }
    }
    private static void usage(Inventory inv, int iterations) {
        for (int i = 0; i < iterations; i++) sink = inv.usage().totalMassMg();
    }
}
