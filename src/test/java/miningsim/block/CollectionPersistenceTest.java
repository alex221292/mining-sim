package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.zip.CRC32;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class CollectionPersistenceTest {
    private static byte[] write(FixedBlockSession s) throws IOException {
        var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); return out.toByteArray();
    }
    private static FixedBlockSession load(byte[] bytes) throws IOException {
        return FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed();
    }
    private static void crc(byte[] data) {
        var crc=new CRC32(); crc.update(data,0,data.length-4); ByteBuffer.wrap(data).putInt(data.length-4,(int)crc.getValue());
    }
    @FunctionalInterface interface Section { void write(DataOutputStream out) throws IOException; }
    private static byte[] section(Section section) throws IOException {
        var initial=write(new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4));
        // v7: preserve header/world/ore sections and capacity, replace the bulk section.
        int bulkOffset=36+8*9+12+21;
        var bytes=new ByteArrayOutputStream(); bytes.write(initial,0,bulkOffset);
        var data=new DataOutputStream(bytes); section.write(data); data.writeLong(1); data.writeInt(0); data.writeInt(0); data.flush();
        var result=bytes.toByteArray(); crc(result); return result;
    }
    private static void fraction(DataOutputStream out,int ppm,long count) throws IOException {
        out.writeByte(ppm==0?0:1);
        if(ppm!=0) { out.writeByte(OreId.IRON.id()); out.writeInt(ppm); }
        out.writeLong(count);
    }
    @Test void allMaterialsCompositionsAndBothSizesRoundTrip() throws Exception {
        var materials=new Material[]{Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT};
        var mixed=OreComposition.of(new OreComposition.Component(OreId.IRON,1000),new OreComposition.Component(OreId.GOLD,1));
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(24,25,World.Mode.BEDROCK_ENABLED),1,size);
            for(var material:materials) s.collectedMaterials().restoreFraction(material,OreComposition.EMPTY,material==Material.SAND?5_000_000_000L:3);
            for(var material:materials) if(material.isGrit()) s.collectedMaterials().restoreFraction(material,mixed,7);
            s.world().set(1,1,Material.GRANITE_GRIT); s.world().setGritOre(1,1,mixed);
            s.enqueue(()->s.collectionController().select(true,1,1));
            var snapshot=FixedSessionIO.capture(s);
            var path=java.nio.file.Files.createTempFile("collection-", ".msim");
            try {
                snapshot.write(path); var loaded=FixedSessionIO.read(path).fixed();
                assertEquals(s.collectedMaterials().snapshot(),loaded.collectedMaterials().snapshot());
                var beforePhysical = s.collectedMaterials().summary();
                var afterPhysical = loaded.collectedMaterials().summary();
                assertEquals(beforePhysical.massMg(), afterPhysical.massMg());
                assertEquals(beforePhysical.volumeMm3(), afterPhysical.volumeMm3());
                for (var ore : OreId.values()) assertEquals(beforePhysical.componentMassMg(ore), afterPhysical.componentMassMg(ore));
                assertEquals(mixed,loaded.world().gritOre(1,1)); assertFalse(loaded.collectionController().active());
                loaded.tick(); assertEquals(s.collectedMaterials().count(),loaded.collectedMaterials().count());
            } finally { java.nio.file.Files.deleteIfExists(path); }
        }
    }
    @Test void corruptSectionsAreRejectedWithoutMutatingExistingSession() throws Exception {
        var active=new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4);
        active.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,7);
        var before=active.collectedMaterials().snapshot();
        var cases=new java.util.ArrayList<byte[]>();
        cases.add(section(o->{o.writeInt(-1);}));
        cases.add(section(o->{o.writeInt(8);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(255);o.writeInt(1);fraction(o,0,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.WATER.id());o.writeInt(1);fraction(o,0,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.SAND.id());o.writeInt(0);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.SAND.id());o.writeInt(Integer.MAX_VALUE);fraction(o,0,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);fraction(o,0,0);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);fraction(o,0,-1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);fraction(o,1_000_001,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.SAND.id());o.writeInt(1);fraction(o,1,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(2);fraction(o,1,1);fraction(o,1,2);}));
        cases.add(section(o->{o.writeInt(2); for(int i=0;i<2;i++) {o.writeByte(Material.SAND.id());o.writeInt(1);fraction(o,0,1);} }));
        cases.add(section(o->{o.writeInt(2);o.writeByte(Material.SAND.id());o.writeInt(1);fraction(o,0,Long.MAX_VALUE);o.writeByte(Material.SOIL.id());o.writeInt(1);fraction(o,0,1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);fraction(o,2,Long.MAX_VALUE);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(2);fraction(o,1,Long.MAX_VALUE/2+1);fraction(o,2,Long.MAX_VALUE/4+2);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);o.writeByte(1);o.writeByte(255);o.writeInt(1);o.writeLong(1);}));
        cases.add(section(o->{o.writeInt(1);o.writeByte(Material.STONE_GRIT.id());o.writeInt(1);o.writeByte(2);o.writeByte(OreId.IRON.id());o.writeInt(1);o.writeByte(OreId.IRON.id());o.writeInt(1);o.writeLong(1);}));
        for(var bad:cases) { assertThrows(IOException.class,()->load(bad)); assertEquals(before,active.collectedMaterials().snapshot()); }
        var good=write(active);
        for(int n=0;n<good.length;n++) { int length=n; assertThrows(IOException.class,()->load(Arrays.copyOf(good,length))); }
        good[good.length-1]^=1; assertThrows(IOException.class,()->load(good));
    }
    @Test void v5LoadsWithEmptyStore() throws Exception {
        byte[] v8=write(new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4));
        // Remove the empty v8 profile as well as v6/v7 inventory sections.
        byte[] v5=Arrays.copyOf(v8,v8.length-41);
        ByteBuffer.wrap(v5).putInt(4,5); crc(v5);
        assertEquals(0,load(v5).collectedMaterials().count());
    }
}
