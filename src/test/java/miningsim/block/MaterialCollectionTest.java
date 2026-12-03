package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import java.util.Map;

class MaterialCollectionTest {
    private static OreComposition ore(int ppm) { return ppm == 0 ? OreComposition.EMPTY : OreComposition.of(new OreComposition.Component(OreId.IRON, ppm)); }
    private static FixedBlockSession session(int width, int height) { return new FixedBlockSession(new World(width,height,World.Mode.BEDROCK_ENABLED),42,4); }
    private static void collect(FixedBlockSession s,int x,int y,Material m,OreComposition o) {
        s.world().set(x,y,m);
        if(m.isGrit()) s.world().setGritOre(x,y,o);
        assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,y));
        assertEquals(Material.AIR,s.world().get(x,y));
        assertEquals(OreComposition.EMPTY,s.world().gritOre(x,y));
    }
    @Test void materialsRejectionAndOwnership() {
        var s=session(32,33);
        for(var m:new Material[]{Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT}) {
            collect(s,1,1,m,OreComposition.EMPTY); assertEquals(1,s.collectedMaterials().count(m));
            assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(1,1));
        }
        assertEquals(7,s.collectedMaterials().stackCount());
        for(var m:new Material[]{Material.AIR,Material.WATER,Material.WOOD,Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE}) {
            s.world().set(2,2,m); assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(2,2)); assertEquals(m,s.world().get(2,2));
        }
        assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(0,32));
        assertEquals(MaterialCollection.Result.OUT_OF_BOUNDS,s.collection().collect(-1,0));
        assertTrue(s.blocks().place(8,28,false));
        s.world().set(8,28,Material.SAND);
        assertEquals(MaterialCollection.Result.OWNED,s.collection().collect(8,28));
        assertEquals(Material.SAND,s.world().get(8,28));
        assertEquals(7,s.collectedMaterials().count());
    }
    @Test void fractionsAveragesAndSnapshots() {
        var s=session(16,17); var store=s.collectedMaterials();
        int[] ppm={2000,8000,25000,35000}, n={64,128,64,64};
        for(int i=0;i<4;i++) for(int j=0;j<n[i];j++) collect(s,0,0,Material.GRANITE_GRIT,ore(ppm[i]));
        var snapshot=store.snapshot();
        assertEquals(320,store.count()); assertEquals(1,store.stackCount()); assertEquals(4,store.fractionCount(Material.GRANITE_GRIT));
        for(int i=0;i<4;i++) assertEquals(n[i],store.count(Material.GRANITE_GRIT,ore(ppm[i])));
        assertEquals(4992000,store.oreTotal(Material.GRANITE_GRIT,OreId.IRON));
        assertEquals(15600,store.averagePpm(Material.GRANITE_GRIT,OreId.IRON));
        assertThrows(UnsupportedOperationException.class,()->snapshot.bulk().stacks().clear());
        collect(s,0,0,Material.GRANITE_GRIT,OreComposition.EMPTY);
        assertEquals(320,snapshot.bulk().count()); assertEquals(4,snapshot.bulk().stacks().getFirst().fractions().size());
        assertEquals(4992000.0/321,store.averagePpm(Material.GRANITE_GRIT,OreId.IRON));
        assertEquals(0,store.averagePpm(Material.SAND,OreId.IRON));
        store.clearBulk(); assertEquals(0,store.count()); assertEquals(320,snapshot.bulk().count());
    }
    @Test void miningAllRocks() {
        var rocks=new Material[]{Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
        var grits=new Material[]{Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT};
        for(int size:new int[]{4,8}) for(int i=0;i<4;i++) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),42,size); int y=32-size;
            assertTrue(s.blocks().place(0,y,false,rocks[i],ore(1234))); s.blocks().step();
            s.mining().select(true,0,y);
            for(int t=0;t<Mining.requiredWork(rocks[i],size)/Mining.WORK_PER_TICK;t++) s.mining().tick();
            assertNull(s.blocks().blockAt(0,y));
            for(int dy=0;dy<size;dy++) for(int x=0;x<size;x++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,y+dy));
            assertEquals(size*size,s.collectedMaterials().count(grits[i],ore(1234)));
            assertEquals((long)size*size*1234,s.collectedMaterials().oreTotal(grits[i],OreId.IRON));
        }
    }
    @Test void massCollection() {
        for(int variant=0;variant<5;variant++) {
            var s=session(250,201); long sum=0;
            for(int i=0;i<50000;i++) {
                Material m=variant==4 && i%2==0?Material.MARBLE_GRIT:Material.GRANITE_GRIT;
                int ppm=switch(variant) { case 0 -> 0; case 1 -> 42; case 2 -> i%256+1; case 3 -> i%10000+1; default -> 17; };
                sum+=ppm; collect(s,i%250,i/250,m,ore(ppm));
            }
            var st=s.collectedMaterials(); assertEquals(50000,st.count()); assertEquals(variant==4?2:1,st.stackCount());
            assertEquals(variant==2?256:variant==3?10000:1,st.fractionCount(Material.GRANITE_GRIT));
            assertEquals(sum,st.oreTotal(Material.GRANITE_GRIT,OreId.IRON)+st.oreTotal(Material.MARBLE_GRIT,OreId.IRON));
            if(variant==2) for(int p=1;p<=256;p++) assertEquals(50000/256+(p<=50000%256?1:0),st.count(Material.GRANITE_GRIT,ore(p)));
            if(variant==3) for(int p=1;p<=10000;p++) assertEquals(5,st.count(Material.GRANITE_GRIT,ore(p)));
            if(variant==4) { assertEquals(25000,st.count(Material.GRANITE_GRIT,ore(17))); assertEquals(25000,st.count(Material.MARBLE_GRIT,ore(17))); }
        }
    }
    @Test void multicomponentOrderSeamsAndMovement() {
        var a=session(130,20); var b=session(130,20);
        var first=OreComposition.of(new OreComposition.Component(OreId.IRON,5000),new OreComposition.Component(OreId.COPPER,7),new OreComposition.Component(OreId.SILVER,9),new OreComposition.Component(OreId.GOLD,100));
        var second=OreComposition.of(new OreComposition.Component(OreId.GOLD,200),new OreComposition.Component(OreId.IRON,5000));
        for(var s:new FixedBlockSession[]{a,b}) {
            s.world().set(63,1,Material.GRANITE_GRIT); s.world().setGritOre(63,1,first);
            s.world().set(64,1,Material.GRANITE_GRIT); s.world().setGritOre(64,1,second);
            assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(63,1));
            assertEquals(second,s.world().gritOre(64,1));
            for(int i=0;i<5;i++) s.tick();
            int x=-1,y=-1;
            for(int yy=0;yy<19;yy++) for(int xx=0;xx<130;xx++) if(s.world().get(xx,yy)==Material.GRANITE_GRIT) { x=xx; y=yy; }
            assertTrue(y>1); assertEquals(second,s.world().gritOre(x,y));
            assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,y));
        }
        assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
        assertEquals(2,a.collectedMaterials().fractionCount(Material.GRANITE_GRIT));
        assertEquals(300,a.collectedMaterials().oreTotal(Material.GRANITE_GRIT,OreId.GOLD));
        assertEquals(1,a.collectedMaterials().count(Material.GRANITE_GRIT,first));
    }
    @Test void overflowDoesNotMutateWorldOrStore() throws Exception {
        var s=session(8,9); var store=s.collectedMaterials();
        var bf=Inventory.class.getDeclaredField("bulk"); bf.setAccessible(true);
        var field=CollectedMaterialStore.class.getDeclaredField("count"); field.setAccessible(true); field.setLong(bf.get(store),Long.MAX_VALUE);
        s.world().set(0,0,Material.STONE_GRIT); s.world().setGritOre(0,0,ore(123));
        var before=store.snapshot();
        assertEquals(MaterialCollection.Result.OVERFLOW,s.collection().collect(0,0));
        assertEquals(before,store.snapshot()); assertEquals(Material.STONE_GRIT,s.world().get(0,0)); assertEquals(ore(123),s.world().gritOre(0,0));
    }
    @Test void independentStoresAndOrderIndependentJointFractions() {
        var a=session(8,9); var b=session(8,9);
        var one=OreComposition.of(new OreComposition.Component(OreId.IRON,5),new OreComposition.Component(OreId.GOLD,1));
        var equal=OreComposition.of(new OreComposition.Component(OreId.GOLD,1),new OreComposition.Component(OreId.IRON,5));
        var two=OreComposition.of(new OreComposition.Component(OreId.IRON,5),new OreComposition.Component(OreId.GOLD,2));
        for(var o:new OreComposition[]{one,two,equal,OreComposition.EMPTY}) collect(a,0,0,Material.MARBLE_GRIT,o);
        for(var o:new OreComposition[]{OreComposition.EMPTY,equal,two,one}) collect(b,0,0,Material.MARBLE_GRIT,o);
        assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
        assertEquals(2,a.collectedMaterials().count(Material.MARBLE_GRIT,equal));
        assertEquals(3,a.collectedMaterials().fractionCount(Material.MARBLE_GRIT));
        assertEquals(15,a.collectedMaterials().oreTotal(Material.MARBLE_GRIT,OreId.IRON));
        assertEquals(3.75,a.collectedMaterials().averagePpm(Material.MARBLE_GRIT,OreId.IRON));
        assertEquals(4,a.collectedMaterials().oreTotal(Material.MARBLE_GRIT,OreId.GOLD));
        a.collectedMaterials().clearBulk(); assertEquals(4,b.collectedMaterials().count());
    }
    @Test void attachedObserverIsRejectedWithoutMutation() {
        var s=session(8,9); s.world().set(0,0,Material.GRANITE_GRIT); s.world().setGritOre(0,0,ore(99));
        s.world().setChangeSink(new World.ChangeSink() {
            public void changed(int x,int y,byte previous,byte next) { fail("unexpected mutation"); }
            public void invalidated() { }
        });
        assertEquals(MaterialCollection.Result.OBSERVER_ATTACHED,s.collection().collect(0,0));
        assertEquals(Material.GRANITE_GRIT,s.world().get(0,0)); assertEquals(ore(99),s.world().gritOre(0,0));
        assertEquals(0,s.collectedMaterials().stackCount());
    }
    @Test void componentTotalOverflowIsAtomic() throws Exception {
        var s=session(8,9); collect(s,0,0,Material.STONE_GRIT,ore(1));
        var stacksField=CollectedMaterialStore.class.getDeclaredField("stacks"); stacksField.setAccessible(true);
        var bf=Inventory.class.getDeclaredField("bulk"); bf.setAccessible(true);
        var stacks=(java.util.Map<?,?>)stacksField.get(bf.get(s.collectedMaterials())); var stack=stacks.get(Material.STONE_GRIT);
        var totalsField=stack.getClass().getDeclaredField("totals"); totalsField.setAccessible(true);
        ((long[])totalsField.get(stack))[OreId.IRON.ordinal()]=Long.MAX_VALUE;
        s.world().set(0,0,Material.STONE_GRIT); s.world().setGritOre(0,0,ore(1));
        var before=s.collectedMaterials().snapshot();
        assertEquals(MaterialCollection.Result.OVERFLOW,s.collection().collect(0,0));
        assertEquals(before,s.collectedMaterials().snapshot()); assertEquals(ore(1),s.world().gritOre(0,0));
        assertEquals(Material.STONE_GRIT,s.world().get(0,0));
    }
    @Test void pileConservesDistributionAcrossWorldAndStore() {
        var s=session(16,17); var initial=new java.util.HashMap<OreComposition,Integer>();
        for(int y=8;y<12;y++) for(int x=5;x<9;x++) {
            var composition=ore((x+y)%2==0?100:200); initial.merge(composition,1,Integer::sum);
            s.world().set(x,y,Material.GRANITE_GRIT); s.world().setGritOre(x,y,composition);
        }
        for(int x=5;x<9;x++) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,11));
        for(int t=0;t<6;t++) s.tick();
        boolean moved=false;
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) if(s.world().get(x,y)==Material.GRANITE_GRIT) {
            if(y>=12) moved=true;
            var composition=s.world().gritOre(x,y);
            assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,y));
            assertTrue(initial.containsKey(composition));
        }
        assertTrue(moved); assertEquals(16,s.collectedMaterials().count());
        for(var e:initial.entrySet()) assertEquals(e.getValue().longValue(),s.collectedMaterials().count(Material.GRANITE_GRIT,e.getKey()));
    }

    private static OreComposition mixed(int iron,int copper,int silver,int gold) {
        return OreComposition.of(new OreComposition.Component(OreId.IRON,iron),
                new OreComposition.Component(OreId.COPPER,copper),
                new OreComposition.Component(OreId.SILVER,silver),
                new OreComposition.Component(OreId.GOLD,gold));
    }
    @Test void multipleMinedBlocksPreserveEachJointComposition() {
        var compositions=new OreComposition[]{mixed(2000,300,40,5),mixed(8000,200,70,9),mixed(25000,700,10,3)};
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),42,size);
            int y=32-size, cells=size*size;
            for(int i=0;i<compositions.length;i++) assertTrue(s.blocks().place(i*size,y,false,Material.GRANITE,compositions[i]));
            s.blocks().step();
            for(int i=0;i<compositions.length;i++) {
                int start=i*size;
                s.mining().select(true,start,y);
                for(int t=0;t<Mining.requiredWork(Material.GRANITE,size)/Mining.WORK_PER_TICK;t++) s.mining().tick();
                assertNull(s.blocks().blockAt(start,y));
                for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                    int x=start+dx, cy=y+dy;
                    assertEquals(Material.GRANITE_GRIT,s.world().get(x,cy));
                    assertEquals(compositions[i],s.world().gritOre(x,cy));
                    assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,cy));
                    assertEquals(Material.AIR,s.world().get(x,cy));
                    assertEquals(OreComposition.EMPTY,s.world().gritOre(x,cy));
                }
            }
            var store=s.collectedMaterials();
            assertEquals(0,s.blocks().blocks().size()); assertEquals(0,worldCount(s.world(),Material.GRANITE_GRIT));
            assertEquals((long)cells*compositions.length,store.count());
            assertEquals(1,store.stackCount()); assertEquals(compositions.length,store.fractionCount(Material.GRANITE_GRIT));
            for(var composition:compositions) assertEquals(cells,store.count(Material.GRANITE_GRIT,composition));
            for(var id:OreId.values()) {
                long expected=0; for(var composition:compositions) expected+=(long)cells*composition.ppm(id);
                assertEquals(expected,store.oreTotal(Material.GRANITE_GRIT,id));
            }
            assertEquals(compositions.length,store.snapshot().bulk().stacks().getFirst().fractions().size());
        }
    }
    private static long worldCount(World world,Material material) {
        long count=0;
        for(int y=0;y<world.height();y++) for(int x=0;x<world.width();x++) if(world.get(x,y)==material) count++;
        return count;
    }
    private static void assertReplayEqual(FixedBlockSession a,FixedBlockSession b) {
        var aw=a.world(); var bw=b.world();
        assertEquals(aw.width(),bw.width()); assertEquals(aw.height(),bw.height());
        assertEquals(aw.mutationRevision(),bw.mutationRevision()); assertEquals(aw.rigidTerrainRevision(),bw.rigidTerrainRevision());
        assertEquals(a.cellularTicks(),b.cellularTicks()); assertEquals(a.blocks().saveState(),b.blocks().saveState());
        assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
        for(int y=0;y<aw.height();y++) for(int x=0;x<aw.width();x++) {
            assertEquals(aw.get(x,y),bw.get(x,y),"material at "+x+","+y);
            assertEquals(aw.gritOre(x,y),bw.gritOre(x,y),"ore at "+x+","+y);
            assertEquals(a.blocks().blockAt(x,y),b.blocks().blockAt(x,y),"ownership at "+x+","+y);
        }
        for(var m:Material.values()) for(var id:OreId.values()) {
            assertEquals(a.collectedMaterials().count(m),b.collectedMaterials().count(m));
            assertEquals(a.collectedMaterials().fractionCount(m),b.collectedMaterials().fractionCount(m));
            assertEquals(a.collectedMaterials().oreTotal(m,id),b.collectedMaterials().oreTotal(m,id));
        }
    }
    @Test void completeReplayOfWorldOwnershipAndStore() {
        var a=session(80,33); var b=session(80,33);
        for(var s:new FixedBlockSession[]{a,b}) {
            assertTrue(s.blocks().place(8,28,false,Material.MARBLE,mixed(1000,90,7,2)));
            for(int y=4;y<8;y++) for(int x=62;x<66;x++) {
                s.world().set(x,y,Material.GRANITE_GRIT);
                s.world().setGritOre(x,y,(x+y)%2==0?mixed(2000,30,4,1):mixed(8000,90,2,3));
            }
            s.world().set(60,12,Material.WATER);
            s.world().set(61,11,Material.SAND);
        }
        assertReplayEqual(a,b);
        for(int t=0;t<12;t++) {
            if(t==0) for(var s:new FixedBlockSession[]{a,b}) assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(63,7));
            if(t==4 || t==9) for(var s:new FixedBlockSession[]{a,b}) {
                boolean collected=false;
                for(int y=0;y<32 && !collected;y++) for(int x=0;x<80 && !collected;x++)
                    if(s.world().get(x,y)==Material.GRANITE_GRIT) {
                        assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(x,y)); collected=true;
                    }
                assertTrue(collected);
            }
            a.tick(); b.tick(); assertReplayEqual(a,b);
        }
        assertEquals(3,a.collectedMaterials().count());
        assertEquals(1,a.blocks().blocks().size());
    }
    @Test void neighborsAndRejectedCellsRemainUnchanged() {
        var s=session(16,17); var composition=mixed(123,45,6,1);
        s.world().set(2,1,Material.MARBLE_GRIT); s.world().setGritOre(2,1,composition);
        for(var m:new Material[]{Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT}) {
            collect(s,1,1,m,m.isGrit()?composition:OreComposition.EMPTY);
            assertEquals(Material.MARBLE_GRIT,s.world().get(2,1)); assertEquals(composition,s.world().gritOre(2,1));
        }
        var before=s.collectedMaterials().snapshot();
        for(var m:new Material[]{Material.AIR,Material.WATER,Material.WOOD,Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE}) {
            s.world().set(3,1,m);
            assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(3,1));
            assertEquals(m,s.world().get(3,1)); assertEquals(OreComposition.EMPTY,s.world().gritOre(3,1));
            assertEquals(before,s.collectedMaterials().snapshot());
        }
        assertEquals(MaterialCollection.Result.OUT_OF_BOUNDS,s.collection().collect(16,1));
        assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(0,16));
        assertEquals(before,s.collectedMaterials().snapshot()); assertEquals(composition,s.world().gritOre(2,1));
    }
    @Test void snapshotJointFractionsAreImmutableAndFilterable() {
        var s=session(8,9); var low=mixed(5000,100,10,1); var high=mixed(25000,80,5,2);
        collect(s,0,0,Material.GRANITE_GRIT,low); collect(s,0,0,Material.GRANITE_GRIT,high);
        collect(s,0,0,Material.GRANITE_GRIT,high); collect(s,0,0,Material.MARBLE_GRIT,ore(1));
        var snap=s.collectedMaterials().snapshot(); var stack=snap.bulk().stacks().getFirst();
        assertEquals(2,stack.fractions().stream().filter(f->f.composition().ppm(OreId.IRON)>=20000).mapToLong(CollectedMaterialStore.Fraction::count).sum());
        assertThrows(UnsupportedOperationException.class,()->stack.fractions().clear());
        assertThrows(UnsupportedOperationException.class,()->stack.oreTotals().clear());
        assertEquals(55000,stack.oreTotal(OreId.IRON)); assertEquals(260,stack.oreTotal(OreId.COPPER));
        assertEquals(20,stack.oreTotal(OreId.SILVER)); assertEquals(5,stack.oreTotal(OreId.GOLD));
        assertEquals(1,s.collectedMaterials().oreTotal(Material.MARBLE_GRIT,OreId.IRON));
        collect(s,0,0,Material.GRANITE_GRIT,low); assertEquals(3,stack.count()); assertEquals(1,stack.fractions().getFirst().count());
    }
    @Test void overflowOfStackAndFractionIsAtomic() throws Exception {
        for(boolean fraction:new boolean[]{false,true}) {
            var s=session(8,9); collect(s,0,0,Material.STONE_GRIT,ore(1));
            var sf=CollectedMaterialStore.class.getDeclaredField("stacks"); sf.setAccessible(true);
            var bf=Inventory.class.getDeclaredField("bulk"); bf.setAccessible(true);
            var stack=((Map<?,?>)sf.get(bf.get(s.collectedMaterials()))).get(Material.STONE_GRIT);
            var field=stack.getClass().getDeclaredField(fraction?"fractions":"count"); field.setAccessible(true);
            if(fraction) {
                @SuppressWarnings("unchecked") var fractions=(Map<OreComposition,Long>)field.get(stack);
                fractions.put(ore(1),Long.MAX_VALUE);
            } else field.setLong(stack,Long.MAX_VALUE);
            s.world().set(0,0,Material.STONE_GRIT); s.world().setGritOre(0,0,ore(1));
            var before=s.collectedMaterials().snapshot();
            assertEquals(MaterialCollection.Result.OVERFLOW,s.collection().collect(0,0));
            assertEquals(before,s.collectedMaterials().snapshot()); assertEquals(Material.STONE_GRIT,s.world().get(0,0));
            assertEquals(ore(1),s.world().gritOre(0,0));
        }
    }
    @Test void lastOreEntryInChunkIsReleasedWithoutChangingNeighbor() throws Exception {
        var s=session(130,20); var first=ore(42); var second=ore(84);
        s.world().set(63,1,Material.STONE_GRIT); s.world().setGritOre(63,1,first);
        s.world().set(64,1,Material.STONE_GRIT); s.world().setGritOre(64,1,second);
        var field=World.class.getDeclaredField("chunks"); field.setAccessible(true);
        var chunks=(Object[])field.get(s.world());
        var ores=chunks[0].getClass().getDeclaredField("ores"); ores.setAccessible(true);
        assertNotNull(ores.get(chunks[0])); assertNotNull(ores.get(chunks[1]));
        assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(63,1));
        assertNull(ores.get(chunks[0])); assertNotNull(ores.get(chunks[1]));
        assertEquals(Material.AIR,s.world().get(63,1)); assertEquals(OreComposition.EMPTY,s.world().gritOre(63,1));
        assertEquals(Material.STONE_GRIT,s.world().get(64,1)); assertEquals(second,s.world().gritOre(64,1));
        assertEquals(MaterialCollection.Result.COLLECTED,s.collection().collect(64,1));
        assertNull(ores.get(chunks[1]));
    }
}
