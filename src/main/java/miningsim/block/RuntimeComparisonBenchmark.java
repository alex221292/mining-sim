package miningsim.block;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Locale;
import java.nio.ByteBuffer;
import java.util.zip.CRC32;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import miningsim.item.*;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;

/** Same source and scenarios are run against the baseline and feature using Gradle. */
public final class RuntimeComparisonBenchmark {
    private static volatile long sink;
    private static OreComposition ore(int n) { return OreComposition.of(new OreComposition.Component(OreId.IRON,n)); }
    public static void main(String[] args) throws Exception {
        for(boolean varied:new boolean[]{false,true}) collect(varied);
        persistence();
        if(args.length>0 && args[0].equals("v7")) itemPersistence();
        for(boolean varied:new boolean[]{false,true}) dump(varied);
    }
    private static void itemPersistence() throws Exception {
        var def=new ItemDefinition(new ItemId("bench:lamp"),"lamp",ItemCategory.TOOL,500,600,
                StoragePolicy.INDIVIDUAL,1,OptionalInt.of(100),OptionalLong.of(1000));
        var registry=new ItemRegistry(List.of(def));
        var inv=new Inventory(InventoryCapacity.limited(1_000_000,1_000_000,1000),registry);
        var s=new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4,inv);
        for(int i=0;i<1000;i++) {
            long id=s.allocateItemId();
            if(inv.addInstance(new ItemInstance(registry,id,def.id(),def.initialState())).status()!=Inventory.Status.SUCCESS) throw new IllegalStateException("item");
        }
        long[] writes=new long[20],reads=new long[20]; int bytes=0;
        for(int i=-5;i<20;i++) {
            var out=new ByteArrayOutputStream(); long start=System.nanoTime(); FixedSessionIO.write(s,out); long middle=System.nanoTime();
            byte[] data=out.toByteArray(); var loaded=FixedSessionIO.read(new ByteArrayInputStream(data),registry).fixed(); long end=System.nanoTime();
            if(loaded.inventory().usage().occupiedSlots()!=1000) throw new IllegalStateException("items");
            if(i>=0) { writes[i]=middle-start; reads[i]=end-middle; bytes=data.length; }
        }
        System.out.printf("v7-only items=1000 warmup=5 measured=20 bytes=%d write=%s read=%s ms mean/p95/max%n",bytes,stats(writes),stats(reads));
    }
    private static void collect(boolean varied) {
        var s=new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4);
        var compositions=new OreComposition[10_000];
        for(int i=0;i<compositions.length;i++) compositions[i]=varied?ore(i+1):OreComposition.EMPTY;
        for(int i=0;i<20_000;i++) collectOne(s,compositions[i%compositions.length]);
        long start=System.nanoTime();
        for(int i=0;i<50_000;i++) collectOne(s,compositions[i%compositions.length]);
        System.out.printf(Locale.ROOT,"collect varied=%s warmup=20000 measured=50000 ns/cell=%.1f accepted=%d%n",varied,(System.nanoTime()-start)/50_000.0,s.collectedMaterials().count());
    }
    private static void collectOne(FixedBlockSession s, OreComposition ore) {
        s.world().set(1,1,Material.GRANITE_GRIT); s.world().setGritOre(1,1,ore);
        if(s.collection().collect(1,1)!=MaterialCollection.Result.COLLECTED) throw new IllegalStateException("collect");
    }
    private static void persistence() throws Exception {
        var s=new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4);
        for(int i=1;i<=10_000;i++) s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,ore(i),5);
        long[] writes=new long[20],reads=new long[20],legacyReads=new long[20]; int bytes=0;
        for(int i=-5;i<20;i++) {
            var out=new ByteArrayOutputStream(); long start=System.nanoTime(); FixedSessionIO.write(s,out); long middle=System.nanoTime();
            var data=out.toByteArray(); var loaded=FixedSessionIO.read(new ByteArrayInputStream(data)).fixed(); long end=System.nanoTime();
            byte[] v6=asV6(data); long legacyStart=System.nanoTime(); var legacy=FixedSessionIO.read(new ByteArrayInputStream(v6)).fixed(); long legacyEnd=System.nanoTime();
            if(loaded.collectedMaterials().count()!=50_000) throw new IllegalStateException("persistence");
            if(legacy.collectedMaterials().count()!=50_000) throw new IllegalStateException("legacy persistence");
            if(i>=0) { writes[i]=middle-start; reads[i]=end-middle; legacyReads[i]=legacyEnd-legacyStart; bytes=data.length; }
        }
        System.out.printf("persistence cells=50000 fractions=10000 warmup=5 measured=20 bytes=%d write=%s read=%s v6read=%s ms mean/p95/max%n",bytes,stats(writes),stats(reads),stats(legacyReads));
    }
    private static byte[] asV6(byte[] data) {
        if(ByteBuffer.wrap(data).getInt(4)==6) return data;
        int capacityOffset=36+128*97+12;
        byte[] v6=new byte[data.length-33];
        System.arraycopy(data,0,v6,0,capacityOffset);
        System.arraycopy(data,capacityOffset+21,v6,capacityOffset,data.length-(capacityOffset+21)-16);
        var buffer=ByteBuffer.wrap(v6); buffer.putInt(4,6);
        var crc=new CRC32(); crc.update(v6,0,v6.length-4); buffer.putInt(v6.length-4,(int)crc.getValue());
        return v6;
    }
    private static void dump(boolean varied) {
        var s=new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4);
        if(varied) for(int i=1;i<=10_000;i++) s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,ore(i),5);
        else s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,OreComposition.EMPTY,50_000);
        s.dumpController().select(true,64,10,Material.GRANITE_GRIT);
        for(int i=0;i<200;i++) s.tick(); long[] times=new long[1000];
        for(int i=0;i<times.length;i++) { long t=System.nanoTime(); s.tick(); times[i]=System.nanoTime()-t; }
        sink=s.collectedMaterials().count();
        System.out.printf("dump varied=%s warmup=200 measured=1000 remaining=%d ms mean/p95/max=%s%n",varied,sink,stats(times));
    }
    private static String stats(long[] values) {
        Arrays.sort(values);
        return String.format(Locale.ROOT,"%.3f/%.3f/%.3f",Arrays.stream(values).average().orElseThrow()/1e6,values[(int)Math.ceil(values.length*.95)-1]/1e6,values[values.length-1]/1e6);
    }
}
