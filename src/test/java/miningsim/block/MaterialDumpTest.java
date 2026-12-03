package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.resource.PhysicalMaterials;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import miningsim.persistence.FixedSessionIO;

class MaterialDumpTest {
    @Test void exactFractionsAndRejections() {
        var s = new FixedBlockSession(new World(20, 20, World.Mode.BEDROCK_ENABLED), 42, 4);
        var a = OreComposition.of(new OreComposition.Component(OreId.IRON, 123), new OreComposition.Component(OreId.COPPER, 456));
        var b = OreComposition.of(new OreComposition.Component(OreId.IRON, 789));
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT, a, 2);
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT, b, 3);
        var before = s.collectedMaterials().snapshot();
        var physicalBefore = s.collectedMaterials().summary();
        assertEquals(MaterialDump.Result.OUT_OF_BOUNDS, s.dump().dump(-1, 0, Material.GRANITE_GRIT));
        assertEquals(MaterialDump.Result.UNSUPPORTED, s.dump().dump(0, 0, Material.WATER));
        s.world().set(0, 0, Material.WATER);
        assertEquals(MaterialDump.Result.OCCUPIED, s.dump().dump(0, 0, Material.GRANITE_GRIT));
        assertEquals(before, s.collectedMaterials().snapshot());
        assertEquals(physicalBefore, s.collectedMaterials().summary());
        int ac = 0, bc = 0;
        for (int x = 1; x <= 5; x++) {
            assertEquals(MaterialDump.Result.DUMPED, s.dump().dump(x, 0, Material.GRANITE_GRIT));
            var ore = s.world().gritOre(x, 0);
            if (ore.equals(a)) ac++; else if (ore.equals(b)) bc++; else fail("unexpected composition");
        }
        assertEquals(2, ac); assertEquals(3, bc);
        assertEquals(0, s.collectedMaterials().count());
        assertEquals(0, s.collectedMaterials().stackCount());
        assertEquals(MaterialDump.Result.EMPTY, s.dump().dump(6, 0, Material.GRANITE_GRIT));
    }
    @Test void commandsAndPhysicalLimit() {
        var s = new FixedBlockSession(new World(20, 20, World.Mode.BEDROCK_ENABLED), 42, 4);
        s.collectedMaterials().restoreFraction(Material.SAND, OreComposition.EMPTY, 10);
        s.enqueue(() -> s.dumpController().select(true, 10, 2, Material.SAND));
        s.applyCommands();
        assertEquals(10, s.collectedMaterials().count());
        s.tick(); assertEquals(6, s.collectedMaterials().count());
        s.enqueue(() -> s.dumpController().stop());
        s.tick(); assertEquals(6, s.collectedMaterials().count());
    }
    @Test void allSevenMaterialsAndRepeatedCollection() {
        for (var material : new Material[]{Material.SAND, Material.SOIL, Material.GRAVEL, Material.STONE_GRIT,
                Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT}) {
            var s = new FixedBlockSession(new World(16, 17, World.Mode.BEDROCK_ENABLED), 1, 4);
            var ore = material.isGrit() ? OreComposition.of(new OreComposition.Component(OreId.GOLD, 1)) : OreComposition.EMPTY;
            s.world().set(1,1,material); if(material.isGrit()) s.world().setGritOre(1,1,ore);
            for(int cycle=0;cycle<5;cycle++) {
                assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(1,1));
                assertEquals(PhysicalMaterials.cellMassMg(material), s.collectedMaterials().summary().massMg());
                assertEquals(PhysicalMaterials.CELL_VOLUME_MM3, s.collectedMaterials().summary().volumeMm3());
                assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(1,1,material));
                assertEquals(0, s.collectedMaterials().summary().massMg());
                assertEquals(0, s.collectedMaterials().summary().volumeMm3());
                assertEquals(ore,s.world().gritOre(1,1)); assertEquals(0,s.collectedMaterials().count());
            }
        }
    }
    @Test void collisionOrderAndPersistence() throws Exception {
        var a=OreComposition.of(new OreComposition.Component(OreId.IRON,1),new OreComposition.Component(OreId.COPPER,32));
        var b=OreComposition.of(new OreComposition.Component(OreId.IRON,2),new OreComposition.Component(OreId.COPPER,1));
        var s=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        var reversed=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,a,3); s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,b,3);
        reversed.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,b,3); reversed.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,a,3);
        assertEquals(2,s.collectedMaterials().fractionCount(Material.GRANITE_GRIT));
        assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(1,1,Material.GRANITE_GRIT));
        assertEquals(MaterialDump.Result.DUMPED,reversed.dump().dump(1,1,Material.GRANITE_GRIT));
        assertEquals(s.world().gritOre(1,1),reversed.world().gritOre(1,1));
        s.enqueue(()->s.dumpController().select(true,5,5,Material.GRANITE_GRIT));
        s.applyCommandsAtSaveBarrier();
        var bytes=new ByteArrayOutputStream(); FixedSessionIO.write(s,bytes);
        var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes.toByteArray())).fixed();
        assertFalse(loaded.dumpController().active());
        assertEquals(s.world().gritOre(1,1),loaded.world().gritOre(1,1));
        assertEquals(s.collectedMaterials().snapshot(),loaded.collectedMaterials().snapshot());
        for(int x=2;x<7;x++) {
            assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(x,1,Material.GRANITE_GRIT));
            assertEquals(MaterialDump.Result.DUMPED,loaded.dump().dump(x,1,Material.GRANITE_GRIT));
            assertEquals(s.world().gritOre(x,1),loaded.world().gritOre(x,1));
        }
        bytes.reset(); FixedSessionIO.write(loaded,bytes);
        assertEquals(0,FixedSessionIO.read(new ByteArrayInputStream(bytes.toByteArray())).fixed().collectedMaterials().count());
    }
    @Test void observersOwnershipAndRevision() {
        var s=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,2);
        assertTrue(s.blocks().place(0,12,false));
        var snapshot=s.collectedMaterials().snapshot();
        assertEquals(MaterialDump.Result.OWNED,s.dump().dump(0,12,Material.SAND));
        s.world().setChangeSink(new World.ChangeSink() { public void changed(int x,int y,byte a,byte b) { } public void invalidated() { } });
        assertEquals(MaterialDump.Result.OBSERVER_ATTACHED,s.dump().dump(1,1,Material.SAND));
        assertEquals(snapshot,s.collectedMaterials().snapshot()); assertEquals(Material.AIR,s.world().get(1,1));
        s.world().setChangeSink(null); long terrain=s.world().rigidTerrainRevision(), revision=s.world().mutationRevision();
        assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(1,1,Material.SAND));
        assertEquals(revision+1,s.world().mutationRevision()); assertEquals(terrain,s.world().rigidTerrainRevision());
    }
    @Test void manyFractionsAndMaterialsConserveTotals() {
        var s=new FixedBlockSession(new World(250,201,World.Mode.BEDROCK_ENABLED),1,4);
        for(int i=1;i<=10000;i++) s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,
                OreComposition.of(new OreComposition.Component(OreId.IRON,i)),5);
        var original=s.collectedMaterials().snapshot();
        for(int i=0;i<50000;i++) assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(i%250,i/250,Material.GRANITE_GRIT));
        assertEquals(0,s.collectedMaterials().count());
        for(int i=0;i<50000;i++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(i%250,i/250));
        assertEquals(original,s.collectedMaterials().snapshot());
    }
    @Test void largeStoresSingleRepeatedAndMultipleMaterials() {
        for(int variant=0;variant<3;variant++) {
            var s=new FixedBlockSession(new World(250,201,World.Mode.BEDROCK_ENABLED),1,4);
            for(int i=0;i<50000;i++) {
                var material=variant==2 && (i&1)==0?Material.MARBLE_GRIT:Material.GRANITE_GRIT;
                var ore=variant==0?OreComposition.EMPTY:OreComposition.of(new OreComposition.Component(OreId.IRON,1+i%64));
                assertEquals(Inventory.Status.SUCCESS,s.collectedMaterials().addBulk(material,ore,1).status());
            }
            var before=s.collectedMaterials().snapshot();
            for(int i=0;i<50000;i++) {
                var material=variant==2 && (i&1)==0?Material.MARBLE_GRIT:Material.GRANITE_GRIT;
                assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(i%250,i/250,material));
            }
            assertEquals(0,s.collectedMaterials().count());
            for(int i=0;i<50000;i++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(i%250,i/250));
            assertEquals(before,s.collectedMaterials().snapshot());
        }
    }
    @Test void miningCollectionDumpAndRecollectionBothBlockSizes() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),1,size);
            var a=OreComposition.of(new OreComposition.Component(OreId.IRON,50000),new OreComposition.Component(OreId.COPPER,25000));
            var b=OreComposition.of(new OreComposition.Component(OreId.IRON,250000),new OreComposition.Component(OreId.GOLD,7));
            for(int i=0;i<2;i++) {
                int x=i*size,y=32-size; var ore=i==0?a:b;
                assertTrue(s.blocks().place(x,y,false,Material.GRANITE,ore)); s.blocks().step();
                s.mining().select(true,x,y);
                for(int t=0;t<Mining.requiredWork(Material.GRANITE,size)/Mining.WORK_PER_TICK;t++) s.mining().tick();
                assertNull(s.blocks().blockAt(x,y));
                for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++)
                    assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x+dx,y+dy));
            }
            var before=s.collectedMaterials().snapshot();
            assertEquals(size*size,s.collectedMaterials().count(Material.GRANITE_GRIT,a));
            assertEquals(size*size,s.collectedMaterials().count(Material.GRANITE_GRIT,b));
            long mass = s.collectedMaterials().summary().massMg(), volume = s.collectedMaterials().summary().volumeMm3();
            for (int cycle = 0; cycle < 3; cycle++) {
                for(int i=0;i<2*size*size;i++) assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(i%32,i/32,Material.GRANITE_GRIT));
                assertEquals(0, s.collectedMaterials().summary().massMg());
                for(int i=0;i<2*size*size;i++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(i%32,i/32));
                assertEquals(before,s.collectedMaterials().snapshot());
                assertEquals(mass, s.collectedMaterials().summary().massMg());
                assertEquals(volume, s.collectedMaterials().summary().volumeMm3());
            }
        }
    }
    @Test void allRockMassAndOreSurviveMiningAtBothSizes() {
        var rocks = new Material[]{Material.STONE, Material.GRANITE, Material.LIMESTONE, Material.MARBLE};
        var grit = new Material[]{Material.STONE_GRIT, Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT};
        var ore = OreComposition.of(new OreComposition.Component(OreId.IRON, 12345));
        for (int size : new int[]{4, 8}) for (int i = 0; i < rocks.length; i++) {
            var s = new FixedBlockSession(new World(32, 33, World.Mode.BEDROCK_ENABLED), 1, size);
            int y = 32-size;
            assertTrue(s.blocks().place(0, y, false, rocks[i], ore));
            s.blocks().step();
            s.mining().select(true, 0, y);
            for (int t = 0; t < Mining.requiredWork(rocks[i], size) / Mining.WORK_PER_TICK; t++) s.mining().tick();
            for (int dy = 0; dy < size; dy++) for (int dx = 0; dx < size; dx++) {
                assertEquals(grit[i], s.world().get(dx, y+dy));
                assertEquals(ore, s.world().gritOre(dx, y+dy));
                assertEquals(MaterialCollection.Result.COLLECTED, s.collection().collect(dx, y+dy));
            }
            assertEquals(PhysicalMaterials.massMg(rocks[i], size*size), s.collectedMaterials().summary().massMg());
            assertEquals(PhysicalMaterials.volumeMm3(size*size), s.collectedMaterials().summary().volumeMm3());
        }
    }
    @Test void allRocksAndMulticomponentOresSurviveFullCycle() {
        var rocks=new Material[]{Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
        var grits=new Material[]{Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT};
        var ores=new OreComposition[]{
                OreComposition.of(new OreComposition.Component(OreId.IRON,10000),new OreComposition.Component(OreId.COPPER,20000)),
                OreComposition.of(new OreComposition.Component(OreId.GOLD,19),new OreComposition.Component(OreId.SILVER,29))};
        for(int size:new int[]{4,8}) for(int r=0;r<rocks.length;r++) for(var ore:ores) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),1,size);
            int y=32-size; assertTrue(s.blocks().place(0,y,false,rocks[r],ore)); s.blocks().step();
            s.mining().select(true,0,y);
            for(int t=0;t<Mining.requiredWork(rocks[r],size)/Mining.WORK_PER_TICK;t++) s.mining().tick();
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++)
                assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(dx,y+dy));
            var expected=s.inventory().snapshot();
            for(int i=0;i<size*size;i++) assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(i%32,i/32,grits[r]));
            for(int i=0;i<size*size;i++) {
                assertEquals(ore,s.world().gritOre(i%32,i/32));
                assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(i%32,i/32));
            }
            assertEquals(expected,s.inventory().snapshot());
        }
    }
    @Test void fullAndPartialDiskAndNoAccumulatedBudget() {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,30);
        for(int dy=-3;dy<=3;dy++) for(int dx=-3;dx<=3;dx++)
            if(dx*dx+dy*dy<=9) s.world().set(10+dx,10+dy,Material.WOOD);
        s.enqueue(()->s.dumpController().select(true,10,10,Material.SAND));
        for(int i=0;i<3;i++) s.tick();
        assertEquals(30,s.collectedMaterials().count());
        for(int dx=-1;dx<=1;dx++) s.world().set(10+dx,10,Material.AIR);
        s.tick(); assertEquals(27,s.collectedMaterials().count());
    }
    @Test void identicalQueuedTicksReplayAndFall() {
        var a=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),91,4);
        var b=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),91,4);
        for(var s:new FixedBlockSession[]{a,b}) {
            s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,20);
            s.enqueue(()->s.dumpController().select(true,10,1,Material.SAND));
        }
        for(int tick=0;tick<8;tick++) {
            a.tick(); b.tick(); assertEquals(a.cellularTicks(),b.cellularTicks());
            assertEquals(a.world().mutationRevision(),b.world().mutationRevision());
            assertEquals(a.blocks().blocks(),b.blocks().blocks());
            assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
            for(int y=0;y<21;y++) for(int x=0;x<20;x++) {
                assertEquals(a.world().get(x,y),b.world().get(x,y));
                assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
                assertEquals(a.blocks().blockAt(x,y),b.blocks().blockAt(x,y));
            }
        }
        boolean fallen=false;
        for(int y=3;y<20;y++) for(int x=0;x<20;x++) if(a.world().get(x,y)==Material.SAND) fallen=true;
        assertTrue(fallen);
    }
    @Test void depletionStopsEvenAtExactBudgetAndDoesNotResume() {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,4);
        s.enqueue(()->s.dumpController().select(true,10,5,Material.SAND));
        s.tick(); assertEquals(0,s.collectedMaterials().count()); assertFalse(s.dumpController().active());
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,4);
        s.tick(); assertEquals(4,s.collectedMaterials().count());
    }
    @Test void dumpedSandSettlesIntoPile() {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,40);
        s.enqueue(()->s.dumpController().select(true,10,2,Material.SAND));
        for(int i=0;i<100;i++) s.tick();
        assertEquals(0,s.collectedMaterials().count());
        int total=0,bottom=0,above=0;
        for(int y=0;y<20;y++) for(int x=0;x<20;x++) if(s.world().get(x,y)==Material.SAND) {
            total++; if(y==19) bottom++; else above++;
        }
        assertEquals(40,total); assertTrue(bottom>0); assertTrue(above>0);
    }
    @Test void repeatedMixedOreCyclesPreserveAveragesAndFractions() {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        var a=OreComposition.of(new OreComposition.Component(OreId.IRON,50000),new OreComposition.Component(OreId.COPPER,25000));
        var b=OreComposition.of(new OreComposition.Component(OreId.IRON,250000),new OreComposition.Component(OreId.GOLD,7));
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,a,7);
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,b,9);
        var snapshot=s.collectedMaterials().snapshot();
        for(int cycle=0;cycle<4;cycle++) {
            for(int x=0;x<16;x++) assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(x,0,Material.GRANITE_GRIT));
            for(int x=0;x<16;x++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,0));
            assertEquals(snapshot,s.collectedMaterials().snapshot());
        }
    }
    @Test void partialSaveWithMultipleMaterialsAndFractions() throws Exception {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,50000),new OreComposition.Component(OreId.SILVER,19));
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,ore,3);
        s.collectedMaterials().restoreFraction(Material.GRANITE_GRIT,OreComposition.EMPTY,2);
        s.collectedMaterials().restoreFraction(Material.SAND,OreComposition.EMPTY,3);
        assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(1,1,Material.GRANITE_GRIT));
        assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(2,1,Material.SAND));
        long remainingOreCells=3-(s.world().gritOre(1,1).equals(ore)?1:0);
        assertEquals(remainingOreCells,s.collectedMaterials().count(Material.GRANITE_GRIT,ore));
        assertEquals(remainingOreCells*50000,s.collectedMaterials().oreTotal(Material.GRANITE_GRIT,OreId.IRON));
        assertEquals(remainingOreCells*19,s.collectedMaterials().oreTotal(Material.GRANITE_GRIT,OreId.SILVER));
        assertEquals(remainingOreCells*50000.0/4,s.collectedMaterials().averagePpm(Material.GRANITE_GRIT,OreId.IRON));
        var bytes=new ByteArrayOutputStream(); FixedSessionIO.write(s,bytes);
        var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes.toByteArray())).fixed();
        assertEquals(s.collectedMaterials().snapshot(),loaded.collectedMaterials().snapshot());
        for(int x=1;x<=2;x++) { assertEquals(s.world().get(x,1),loaded.world().get(x,1)); assertEquals(s.world().gritOre(x,1),loaded.world().gritOre(x,1)); }
        for(int x=3;x<7;x++) {
            assertEquals(MaterialDump.Result.DUMPED,s.dump().dump(x,1,Material.GRANITE_GRIT));
            assertEquals(MaterialDump.Result.DUMPED,loaded.dump().dump(x,1,Material.GRANITE_GRIT));
            assertEquals(s.world().gritOre(x,1),loaded.world().gritOre(x,1));
        }
        assertEquals(s.collectedMaterials().snapshot(),loaded.collectedMaterials().snapshot());
    }
}
