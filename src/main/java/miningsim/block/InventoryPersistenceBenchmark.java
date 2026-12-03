package miningsim.block;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Locale;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;

/** Exploratory in-memory persistence; use only through the Gradle benchmark task. */
public final class InventoryPersistenceBenchmark {
    public static void main(String[] args) throws Exception {
        var session = new FixedBlockSession(new World(128,97,World.Mode.BEDROCK_ENABLED),12345,4);
        for (int i=1;i<=10_000;i++) session.inventory().addBulk(Material.GRANITE_GRIT,
                OreComposition.of(new OreComposition.Component(OreId.IRON,i)),5);
        for (int i=0;i<5;i++) roundTrip(session);
        long write=0,read=0; int size=0;
        for (int i=0;i<20;i++) {
            long start=System.nanoTime(); var out=new ByteArrayOutputStream(); FixedSessionIO.write(session,out);
            long middle=System.nanoTime(); var bytes=out.toByteArray();
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed(); long end=System.nanoTime();
            if (loaded.inventory().count()!=50_000) throw new IllegalStateException("Lost content");
            write+=middle-start; read+=end-middle; size=bytes.length;
        }
        System.out.printf(Locale.ROOT,"128x97, 50000 cells, 10000 fractions, warmup=5 measured=20 bytes=%d write=%.3f ms read=%.3f ms%n",size,write/20_000_000.0,read/20_000_000.0);
    }
    private static void roundTrip(FixedBlockSession session) throws Exception {
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(session,out);
        FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray()));
    }
}
