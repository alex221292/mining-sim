package miningsim.block;

import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Headless aggregate benchmark; measures only compact summaries and derived values. */
public final class PhysicalSummaryBenchmark {
    private static volatile long sink;
    private static void run(String name, CollectedMaterialStore store) {
        int warmup = 20_000, measured = 100_000;
        for (int i = 0; i < warmup; i++) sink ^= store.summary().count();
        long start = System.nanoTime();
        for (int i = 0; i < measured; i++) sink ^= store.summary().count();
        double summaryNs = (double)(System.nanoTime() - start) / measured;
        var summary = store.summary();
        for (int i = 0; i < warmup; i++) physical(summary);
        start = System.nanoTime();
        for (int i = 0; i < measured; i++) physical(summary);
        double physicalNs = (double)(System.nanoTime() - start) / measured;
        for (int i = 0; i < warmup; i++) sample(store);
        start = System.nanoTime();
        for (int i = 0; i < measured; i++) sample(store);
        System.out.printf("%s: %d cells, %d fractions, warmup=%d iterations=%d, summary %.1f ns/op, physical %.1f ns/op, combined %.1f ns/op%n",
                name, store.count(), store.fractionCount(Material.GRANITE_GRIT), warmup, measured,
                summaryNs, physicalNs, (double)(System.nanoTime() - start) / measured);
    }
    private static void sample(CollectedMaterialStore store) {
        physical(store.summary());
    }
    private static void physical(CollectedMaterialStore.Summary summary) {
        sink ^= summary.massMg() ^ summary.volumeMm3() ^ summary.componentMassMg(OreId.IRON).longValue();
    }
    public static void main(String[] args) {
        var ordinary = new CollectedMaterialStore();
        ordinary.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 100_000)), 50_000);
        var many = new CollectedMaterialStore();
        for (int i = 1; i <= 10_000; i++)
            many.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, i)), 5);
        run("ordinary", ordinary);
        run("many fractions", many);
    }
}
