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
        if(kind.startsWith("pile")) {
            var w=new World(96,97,World.Mode.BEDROCK_ENABLED); var setup=new FixedBlockWorld(w,size);
            int x=32,y=32,target=y+size;
            for(int dx=0;dx<2;dx++) for(int dy=0;dy<2;dy++)
                if(!setup.place(x+dx*size,y-dy*size,false,Material.GRANITE)) throw new AssertionError();
            for(int dy=0;dy<size;dy++) {
                w.set(x-1,target+dy,Material.WOOD); w.set(x+2*size,target+dy,Material.WOOD);
                for(int dx=0;dx<2*size;dx++) w.set(x+dx,target+dy,Material.SAND);
            }
            for(int dx=0;dx<2*size;dx++) w.set(x+dx,target+size,Material.WOOD);
            var saved=setup.saveState();
            var records=saved.blocks().stream().map(b->new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores())).toList();
            var blocks=new FixedBlockWorld(w,size); blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),records));
            return new Fixture(w,blocks);
        }
        if(kind.equals("shaft")) {
            var w=new World(96,97,World.Mode.BEDROCK_ENABLED); var setup=new FixedBlockWorld(w,size);
            int x=32,y=32,target=y+size;
            if(!setup.place(x,y,false,Material.GRANITE)) throw new AssertionError();
            long falling=setup.blockAt(x,y).id();
            for(int yy=y;yy<=target;yy+=size) {
                if(!setup.place(x-size,yy,false) || !setup.place(x+size,yy,false)) throw new AssertionError();
            }
            for(int dx=0;dx<size;dx++) { w.set(x+dx,target+size,Material.WOOD); w.set(x+dx,target+size-1,Material.SAND); w.set(x+dx,target+size-2,Material.SAND); }
            var saved=setup.saveState();
            var records=saved.blocks().stream().map(b->b.id()==falling?new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()):b).toList();
            var blocks=new FixedBlockWorld(w,size); blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),records));
            return new Fixture(w,blocks);
        }
        int n=kind.equals("stationary")?128:kind.startsWith("many") || kind.equals("cached") || kind.equals("remote")?24:1;
        String scenario=kind.startsWith("many-")?kind.substring(5):kind;
        var w=new World(Math.max(96,n*3*size),97,World.Mode.BEDROCK_ENABLED);
        var setup=new FixedBlockWorld(w,size); int y=32;
        var records=new java.util.ArrayList<FixedBlockWorld.SavedBlock>();
        for(int i=0;i<n;i++) {
            int x=n==1?32:(3*i+1)*size;
            if(!setup.place(x,y,false)) throw new AssertionError();
            var state=kind.equals("stationary")?FixedBlockWorld.State.STATIC:FixedBlockWorld.State.FALLING;
            records.add(new FixedBlockWorld.SavedBlock(i+1,x,y,state,0,false,Material.STONE));
            int target=y+size;
            if(scenario.equals("layer1") || scenario.equals("layer2") || scenario.equals("layer3") || scenario.equals("dense")) {
                int layers=scenario.equals("dense")?size:scenario.charAt(scenario.length()-1)-'0';
                for(int dy=0;dy<layers;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,target+size-1-dy,Material.SAND);
            } else if(scenario.equals("chain")) {
                w.set(x+size-1,target+size-1,Material.STONE_GRIT);
                w.setGritOre(x+size-1,target+size-1,ONE);
                w.set(x+size,target+size-1,Material.GRANITE_GRIT);
                w.setGritOre(x+size,target+size-1,FOUR);
                for(int dx=-1;dx<=size+2;dx++) w.set(x+dx,target+size,Material.WOOD);
            } else if(scenario.equals("budget") || scenario.equals("stationary")) {
                for(int j=0;j<size*size/2+1;j++) w.set(x+j%size,target+j/size,Material.SAND);
            } else if(scenario.equals("full") || scenario.equals("ores")) {
                int index=0;
                for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx+=2) {
                    w.set(x+dx,target+dy,Material.STONE_GRIT);
                    if(scenario.equals("ores")) w.setGritOre(x+dx,target+dy,index++%2==0?ONE:FOUR);
                }
            } else if(scenario.equals("space") || scenario.equals("cached") || scenario.equals("remote")) {
                for(int dy=1;dy<=size;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,y-dy,Material.WOOD);
                for(int dy=0;dy<size;dy++) { w.set(x-1,target+dy,Material.WOOD); w.set(x+size,target+dy,Material.WOOD); for(int dx=0;dx<size;dx++) { w.set(x+dx,target+dy,Material.STONE_GRIT); w.setGritOre(x+dx,target+dy,(dx+dy)%2==0?ONE:FOUR); } }
                for(int dx=0;dx<size;dx++) w.set(x+dx,target+size,Material.WOOD);
            } else w.set(x+(kind.equals("limit")?1:0),target+(kind.equals("limit")?1:0),Material.STONE_GRIT);
        }
        var blocks=kind.equals("limit")?new FixedBlockWorld(w,size,1,1):new FixedBlockWorld(w,size);
        blocks.restoreState(new FixedBlockWorld.SavedState(n+1,List.copyOf(records)));
        return new Fixture(w,blocks);
    }
    public static void main(String[] args) {
        System.out.println(System.getProperty("java.version")+" block phase, world min 96x97, many/cached/remote 24 blocks, stationary 128 blocks, warmup=20 runs=100; ms mean/p95/max; limit uses test work limits 1/1");
        for(int size:new int[]{4,8}) for(String kind:new String[]{"single","layer1","layer2","layer3","dense","chain","shaft","pile","pile-cached","pile-remote","full","budget","space","limit","many","many-layer1","many-layer2","many-layer3","many-dense","many-chain","many-space","many-ores","ores","stationary","cached","remote"}) {
            long[] samples=new long[100]; long attempts=0,moves=0,particles=0,visits=0,checks=0,space=0,limit=0,mixed=0,budget=0;
            for(int i=-20;i<samples.length;i++) {
                var f=fixture(size,kind); var b=f.blocks();
                if(kind.equals("cached") || kind.equals("remote") || kind.equals("pile-cached") || kind.equals("pile-remote")) b.step();
                if(kind.equals("remote") || kind.equals("pile-remote")) f.world().set(0,0,Material.SAND);
                long start=System.nanoTime(); b.step(); long elapsed=System.nanoTime()-start;
                var d=b.granularDiagnostics();
                if(i>=0) { samples[i]=elapsed; attempts+=d.attempts(); moves+=d.moved(); particles+=d.particles(); visits+=d.visits(); checks+=d.checks(); space+=d.spaceFailures(); limit+=d.limitFailures(); mixed+=d.mixedFailures(); budget+=d.budgetFailures(); }
            }
            Arrays.sort(samples);
            System.out.printf(Locale.ROOT,"size=%d %-10s %.3f/%.3f/%.3f attempts=%d moved=%d particles=%d space=%d limit=%d mixed=%d budget=%d visits=%d checks=%d%n",size,kind,Arrays.stream(samples).average().orElseThrow()/1e6,samples[94]/1e6,samples[99]/1e6,attempts,moves,particles,space,limit,mixed,budget,visits,checks);
        }
    }
}
