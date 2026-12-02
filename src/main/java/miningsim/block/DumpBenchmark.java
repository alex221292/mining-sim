package miningsim.block;

import java.util.Locale;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;

/** Exploratory single-process fixed-session tick measurements; run only via Gradle. */
public final class DumpBenchmark {
    private DumpBenchmark() { }
    public static void main(String[] args) {
        for(String scenario:new String[]{"inactive", "active", "many-fractions", "blocked"}) run(scenario);
    }
    private static void run(String scenario) {
        var s=new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4);
        if(scenario.equals("many-fractions")) for(int i=1;i<=10000;i++)
            s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,OreComposition.of(new OreComposition.Component(OreId.IRON,i)),5);
        else s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,OreComposition.EMPTY,50000);
        if(scenario.equals("blocked")) for(int dy=-3;dy<=3;dy++) for(int dx=-3;dx<=3;dx++)
            if(dx*dx+dy*dy<=9) s.world().set(64+dx,10+dy,Material.WOOD);
        if(!scenario.equals("inactive")) s.dumpController().select(true,64,10,Material.GRANITE_GRIT);
        for(int i=0;i<200;i++) s.tick();
        long start=System.nanoTime();
        for(int i=0;i<1000;i++) s.tick();
        System.out.printf(Locale.ROOT,"%s: 128x97, warmup 200, measured 1000 ticks, mean %.3f ms, remaining %d%n",
                scenario,(System.nanoTime()-start)/1_000_000.0/1000,s.collectedMaterials().count());
    }
}
