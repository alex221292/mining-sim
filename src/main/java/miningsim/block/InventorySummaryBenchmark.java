package miningsim.block;

import java.util.List;
import miningsim.item.ItemRegistry;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;

/** Same workload as physicalSummaryBenchmark, through Inventory. */
public final class InventorySummaryBenchmark {
    private static volatile long sink;
    public static void main(String[] args) {
        for (int fractions : new int[]{1,10_000}) {
            var inv=new Inventory(InventoryCapacity.unlimitedCapacity(),new ItemRegistry(List.of()));
            for(int i=1;i<=fractions;i++) inv.addBulk(Material.GRANITE_GRIT,
                    OreComposition.of(new OreComposition.Component(OreId.IRON,fractions==1?100_000:i)),50_000/fractions);
            for(int i=0;i<20_000;i++) sink^=inv.bulkSummary().count();
            long start=System.nanoTime();
            for(int i=0;i<100_000;i++) sink^=inv.bulkSummary().count();
            double summary=(System.nanoTime()-start)/100_000.0;
            var physical=inv.bulkSummary();
            for(int i=0;i<20_000;i++) consume(physical);
            start=System.nanoTime(); for(int i=0;i<100_000;i++) consume(physical);
            double physicalNs=(System.nanoTime()-start)/100_000.0;
            for(int i=0;i<20_000;i++) consume(inv.bulkSummary());
            start=System.nanoTime(); for(int i=0;i<100_000;i++) consume(inv.bulkSummary());
            System.out.printf("fractions=%d warmup=20000 iterations=100000 summary %.1f ns/op physical %.1f ns/op combined %.1f ns/op%n",
                    fractions,summary,physicalNs,(System.nanoTime()-start)/100_000.0);
        }
    }
    private static void consume(CollectedMaterialStore.Summary s) {
        sink ^= s.massMg() ^ s.volumeMm3() ^ s.componentMassMg(OreId.IRON).longValue();
    }
}
