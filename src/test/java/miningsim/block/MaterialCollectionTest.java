package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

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
        assertEquals(4992000,store.oreTotal(Material.GRANITE_GRIT,OreId.IRON));
        assertEquals(15600,store.averagePpm(Material.GRANITE_GRIT,OreId.IRON));
        assertThrows(UnsupportedOperationException.class,()->snapshot.stacks().clear());
        collect(s,0,0,Material.GRANITE_GRIT,OreComposition.EMPTY);
        assertEquals(320,snapshot.count()); assertEquals(4,snapshot.stacks().getFirst().fractions().size());
        assertEquals(4992000.0/321,store.averagePpm(Material.GRANITE_GRIT,OreId.IRON));
        assertEquals(0,store.averagePpm(Material.SAND,OreId.IRON));
        store.clear(); assertEquals(0,store.count()); assertEquals(320,snapshot.count());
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
        var field=CollectedMaterialStore.class.getDeclaredField("count"); field.setAccessible(true); field.setLong(store,Long.MAX_VALUE);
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
        a.collectedMaterials().clear(); assertEquals(4,b.collectedMaterials().count());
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
        var stacks=(java.util.Map<?,?>)stacksField.get(s.collectedMaterials()); var stack=stacks.get(Material.STONE_GRIT);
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
}
