package miningsim.block;

import java.util.Arrays;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.simulation.Simulation;
import miningsim.world.Material;
import miningsim.world.World;

/** Exploratory timings; fixture construction is outside extraction measurements. */
public final class PhysicalExtractionBenchmark {
    private PhysicalExtractionBenchmark() { }
    public static void main(String[] args) {
        System.out.println(System.getProperty("java.runtime.version")+" world=256x65 seed=12345 warmup=20 runs=100");
        var mixed=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),
                new OreComposition.Component(OreId.COPPER,25000),
                new OreComposition.Component(OreId.SILVER,80),new OreComposition.Component(OreId.GOLD,5));
        for(int size:new int[]{4,8}) for(var ore:new OreComposition[]{OreComposition.EMPTY,mixed}) {
            long[] single=new long[100],batch=new long[100],ticks=new long[100];
            for(int n=-20;n<100;n++) {
                var world=new World(256,65,World.Mode.BEDROCK_ENABLED);
                var blocks=new FixedBlockWorld(world,size);
                int y=48-size, count=256/size;
                for(int x=0;x<256;x++) world.set(x,48,Material.WOOD);
                for(int i=0;i<count;i++) blocks.place(i*size,y,false,Material.GRANITE,ore);
                blocks.step();
                var all=blocks.blocks();
                long start=System.nanoTime();
                var first=all.getFirst();
                if(!blocks.extractMined(first.id(),first.x(),first.y(),Integer.MAX_VALUE)) throw new IllegalStateException();
                long one=System.nanoTime()-start;
                start=System.nanoTime();
                for(int i=1;i<count;i++) {
                    var b=all.get(i);
                    if(!blocks.extractMined(b.id(),b.x(),b.y(),Integer.MAX_VALUE)) throw new IllegalStateException();
                }
                long many=System.nanoTime()-start;
                for(int x=0;x<256;x++) world.set(x,48,Material.AIR);
                var sim=new Simulation(world,12345);
                start=System.nanoTime(); sim.step(); long tick=System.nanoTime()-start;
                if(n>=0) { single[n]=one; batch[n]=many; ticks[n]=tick; }
            }
            System.out.printf("size=%d ore=%s blocks=%d cells=%d single=%s batch=%s tick=%s ms mean/p95/max%n",
                    size,ore==OreComposition.EMPTY?"empty":"four",256/size,256*size,
                    stats(single),stats(batch),stats(ticks));
        }
    }
    private static String stats(long[] values) {
        Arrays.sort(values); double sum=0; for(long value:values) sum+=value;
        return String.format(java.util.Locale.ROOT,"%.3f/%.3f/%.3f",sum/values.length/1e6,values[94]/1e6,values[99]/1e6);
    }
}
