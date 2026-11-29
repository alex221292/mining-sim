package miningsim.block;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;

/** Exploratory owner-thread block phase timings; fixture setup is not timed. */
public final class AtomicGranularBenchmark {
    private static final OreComposition ONE=OreComposition.of(new OreComposition.Component(OreId.IRON,120000));
    private static final OreComposition FOUR=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),new OreComposition.Component(OreId.COPPER,25000),new OreComposition.Component(OreId.SILVER,80),new OreComposition.Component(OreId.GOLD,5));
    private AtomicGranularBenchmark() { }
    private record Fixture(World world,FixedBlockWorld blocks) { }
    private static Fixture fixture(int size,String kind) {
        int n=kind.equals("stationary")?128:kind.equals("many") || kind.equals("cached") || kind.equals("remote")?24:1;
        var w=new World(Math.max(96,n*3*size),97,World.Mode.BEDROCK_ENABLED);
        var setup=new FixedBlockWorld(w,size); int y=32;
        var records=new java.util.ArrayList<FixedBlockWorld.SavedBlock>();
        for(int i=0;i<n;i++) {
            int x=n==1?32:(3*i+1)*size;
            if(!setup.place(x,y,false)) throw new AssertionError();
            var state=kind.equals("stationary")?FixedBlockWorld.State.STATIC:FixedBlockWorld.State.FALLING;
            records.add(new FixedBlockWorld.SavedBlock(i+1,x,y,state,0,false,Material.STONE));
            int target=y+size;
            if(kind.equals("budget") || kind.equals("stationary")) {
                for(int j=0;j<size*size/2+1;j++) w.set(x+j%size,target+j/size,Material.SAND);
            } else if(kind.equals("full") || kind.equals("ores")) {
                int index=0;
                for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx+=2) {
                    w.set(x+dx,target+dy,Material.STONE_GRIT);
                    if(kind.equals("ores")) w.setGritOre(x+dx,target+dy,index++%2==0?ONE:FOUR);
                }
            } else if(kind.equals("space") || kind.equals("cached") || kind.equals("remote")) {
                int[][] cross={{1,0},{0,1},{1,1},{2,1},{1,2}};
                for(var p:cross) w.set(x+p[0],target+p[1],Material.STONE_GRIT);
            } else w.set(x+(kind.equals("limit")?1:0),target+(kind.equals("limit")?1:0),Material.STONE_GRIT);
        }
        var blocks=kind.equals("limit")?new FixedBlockWorld(w,size,1,1):new FixedBlockWorld(w,size);
        blocks.restoreState(new FixedBlockWorld.SavedState(n+1,List.copyOf(records)));
        return new Fixture(w,blocks);
    }
    public static void main(String[] args) {
        System.out.println(System.getProperty("java.version")+" block phase, world min 96x97, many/cached/remote 24 blocks, stationary 128 blocks, warmup=20 runs=100; ms mean/p95/max; limit uses test work limits 1/1");
        for(int size:new int[]{4,8}) for(String kind:new String[]{"single","full","budget","space","limit","many","ores","stationary","cached","remote"}) {
            long[] samples=new long[100]; long attempts=0,moves=0,visits=0;
            for(int i=-20;i<samples.length;i++) {
                var f=fixture(size,kind); var b=f.blocks();
                if(kind.equals("cached") || kind.equals("remote")) b.step();
                if(kind.equals("remote")) f.world().set(0,0,Material.SAND);
                long start=System.nanoTime(); b.step(); long elapsed=System.nanoTime()-start;
                var d=b.granularDiagnostics();
                if(i>=0) { samples[i]=elapsed; attempts+=d.attempts(); moves+=d.moved(); visits+=d.visits(); }
            }
            Arrays.sort(samples);
            System.out.printf(Locale.ROOT,"size=%d %-10s %.3f/%.3f/%.3f attempts=%d moved=%d visits=%d%n",size,kind,Arrays.stream(samples).average().orElseThrow()/1e6,samples[94]/1e6,samples[99]/1e6,attempts,moves,visits);
        }
    }
}
