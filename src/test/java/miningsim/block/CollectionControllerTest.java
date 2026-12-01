package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import java.util.ArrayList;
import java.util.Comparator;

class CollectionControllerTest {
    @Test void queueAndBarrierDoNotCollectAndTicksAreBounded() {
        var world = new World(32, 33, World.Mode.BEDROCK_ENABLED);
        var session = new FixedBlockSession(world, 1, 4);
        for (int y = 26; y < 32; y++) for (int x = 4; x < 12; x++) world.set(x, y, Material.SAND);
        session.enqueue(() -> session.collectionController().select(true, 8, 29));
        assertEquals(0, session.collectedMaterials().count());
        session.applyCommandsAtSaveBarrier();
        assertEquals(0, session.collectedMaterials().count());
        session.tick();
        assertEquals(4, session.collectedMaterials().count());
        session.tick();
        assertEquals(8, session.collectedMaterials().count());
        session.enqueue(() -> session.collectionController().stop());
        session.tick();
        assertEquals(8, session.collectedMaterials().count());
    }

    @Test void exactStorageRoundTripsWithoutStartingCollection() throws Exception {
        var session = new FixedBlockSession(new World(32, 33, World.Mode.BEDROCK_ENABLED), 1, 4);
        var composition = OreComposition.of(new OreComposition.Component(OreId.values()[0], 123));
        session.collectedMaterials().restoreFraction(Material.SAND, OreComposition.EMPTY, 5_000_000_000L);
        session.collectedMaterials().restoreFraction(Material.STONE_GRIT, composition, 17);
        var bytes = new java.io.ByteArrayOutputStream();
        FixedSessionIO.write(session, bytes);
        var loaded = FixedSessionIO.read(new java.io.ByteArrayInputStream(bytes.toByteArray())).fixed();
        assertEquals(session.collectedMaterials().snapshot(), loaded.collectedMaterials().snapshot());
        assertFalse(loaded.collectionController().active());
    }

    @Test void geometryAndNearestFirstOrderIncludingBounds() {
        var s=new FixedBlockSession(new World(20,21,World.Mode.BEDROCK_ENABLED),1,4);
        var offsets=new ArrayList<int[]>();
        miningsim.app.ToolGeometry.cells(0,0,3,(x,y)->offsets.add(new int[]{x,y}));
        assertEquals(29,offsets.size());
        offsets.sort(Comparator.comparingInt((int[] p)->p[0]*p[0]+p[1]*p[1]).thenComparingInt(p->p[1]).thenComparingInt(p->p[0]));
        for(var p:offsets) s.world().set(10+p[0],10+p[1],Material.SAND);
        s.collectionController().select(true,10,10);
        for(int tick=0;tick<8;tick++) {
            s.collectionController().tick();
            int removed=Math.min(29,4*(tick+1));
            assertEquals(removed,s.collectedMaterials().count());
            for(int i=0;i<offsets.size();i++) {
                var p=offsets.get(i);
                assertEquals(i<removed?Material.AIR:Material.SAND,s.world().get(10+p[0],10+p[1]));
            }
        }
        s.world().set(0,0,Material.SAND);
        s.collectionController().select(true,-2,0); s.collectionController().tick();
        assertEquals(Material.AIR,s.world().get(0,0));
        s.collectionController().select(true,Integer.MAX_VALUE,Integer.MIN_VALUE); s.collectionController().tick();
        assertEquals(30,s.collectedMaterials().count());
    }

    @Test void mixedTargetsAndNoAccumulatedBudget() {
        var s=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        var w=s.world();
        s.collectionController().select(true,8,8);
        for(int i=0;i<10;i++) s.collectionController().tick();
        w.set(8,8,Material.WATER); w.set(8,7,Material.WOOD);
        var materials=new Material[]{Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT};
        int[][] positions={{7,8},{9,8},{8,9},{7,7},{9,7},{7,9},{9,9}};
        for(int i=0;i<materials.length;i++) w.set(positions[i][0],positions[i][1],materials[i]);
        s.collectionController().tick(); assertEquals(4,s.collectedMaterials().count());
        s.collectionController().tick(); assertEquals(7,s.collectedMaterials().count());
        assertEquals(Material.WATER,w.get(8,8)); assertEquals(Material.WOOD,w.get(8,7));
        for(var material:materials) assertEquals(1,s.collectedMaterials().count(material));
    }

    @Test void prolongedCollectionAndReplayConserveMaterial() {
        var a=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),47,4);
        var b=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),47,4);
        var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,100),new OreComposition.Component(OreId.GOLD,1));
        for(var s:new FixedBlockSession[]{a,b}) {
            for(int y=40;y<64;y++) for(int x=0;x<64;x++) { s.world().set(x,y,Material.GRANITE_GRIT); s.world().setGritOre(x,y,ore); }
            s.enqueue(()->s.collectionController().select(true,32,55));
        }
        for(int tick=0;tick<200;tick++) {
            long before=a.collectedMaterials().count(); a.tick(); b.tick();
            assertTrue(a.collectedMaterials().count()-before<=4);
            assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
            for(int y=0;y<64;y++) for(int x=0;x<64;x++) {
                assertEquals(a.world().get(x,y),b.world().get(x,y));
                assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
            }
        }
        long remaining=0;
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) if(a.world().get(x,y)==Material.GRANITE_GRIT) {
            remaining++; assertEquals(ore,a.world().gritOre(x,y));
        }
        assertEquals(64*24,remaining+a.collectedMaterials().count());
        assertEquals(a.collectedMaterials().count(),a.collectedMaterials().count(Material.GRANITE_GRIT,ore));
    }

    @Test void compactSummaryIsIndependentAndUsesExactAggregates() {
        var store=new CollectedMaterialStore();
        assertTrue(store.summary().stacks().isEmpty());
        store.restoreFraction(Material.GRANITE_GRIT,OreComposition.EMPTY,99);
        store.restoreFraction(Material.GRANITE_GRIT,OreComposition.of(new OreComposition.Component(OreId.GOLD,1)),1);
        var summary=store.summary();
        assertEquals(100,summary.count()); assertEquals(.01,summary.stacks().getFirst().averagePpm(OreId.GOLD));
        store.clear(); assertEquals(100,summary.count());
        assertThrows(UnsupportedOperationException.class,()->summary.stacks().clear());
    }

    @Test void queuedMiningThenQueuedCollectionForBothBlockSizes() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(48,33,World.Mode.BEDROCK_ENABLED),19,size);
            var ores=new OreComposition[]{
                OreComposition.of(new OreComposition.Component(OreId.IRON,1000),new OreComposition.Component(OreId.GOLD,1)),
                OreComposition.of(new OreComposition.Component(OreId.IRON,2000),new OreComposition.Component(OreId.COPPER,5))};
            for(int i=0;i<2;i++) assertTrue(s.blocks().place(i*size,32-size,false,Material.LIMESTONE,ores[i]));
            for(int i=0;i<2;i++) {
                int x=i*size, y=32-size;
                s.enqueue(()-> { s.collectionController().stop(); s.mining().select(true,x,y); });
                for(int tick=0;tick<Mining.requiredWork(Material.LIMESTONE,size)/Mining.WORK_PER_TICK;tick++) s.tick();
                assertNull(s.blocks().blockAt(x,y));
                int guard=0;
                while(s.collectedMaterials().count(Material.LIMESTONE_GRIT,ores[i])<size*size && guard++<size*size*4) {
                    int foundX=-1,foundY=-1;
                    outer: for(int cy=0;cy<32;cy++) for(int cx=0;cx<48;cx++)
                        if(s.world().get(cx,cy)==Material.LIMESTONE_GRIT && s.world().gritOre(cx,cy).equals(ores[i])) { foundX=cx; foundY=cy; break outer; }
                    assertTrue(foundX>=0,"grit must remain in world until collected");
                    int tx=foundX,ty=foundY;
                    s.enqueue(()-> { s.mining().stop(); s.collectionController().select(true,tx,ty); });
                    s.tick();
                }
                assertEquals(size*size,s.collectedMaterials().count(Material.LIMESTONE_GRIT,ores[i]));
                s.enqueue(()->s.collectionController().stop()); s.applyCommands();
            }
            assertEquals(2L*size*size,s.collectedMaterials().count());
            assertEquals(2,s.collectedMaterials().fractionCount(Material.LIMESTONE_GRIT));
        }
    }

    @Test void collectingBottomOfPileAllowsExistingPhysicsToMoveRemainingGrit() {
        var s=new FixedBlockSession(new World(20,33,World.Mode.BEDROCK_ENABLED),5,4);
        var ore=OreComposition.of(new OreComposition.Component(OreId.GOLD,5));
        for(int y=20;y<24;y++) for(int x=8;x<12;x++) {
            s.world().set(x,y,Material.STONE_GRIT); s.world().setGritOre(x,y,ore);
        }
        s.enqueue(()->s.collectionController().select(true,9,23)); s.tick();
        assertEquals(4,s.collectedMaterials().count());
        int remaining=0; boolean moved=false;
        for(int y=0;y<32;y++) for(int x=0;x<20;x++) if(s.world().get(x,y)==Material.STONE_GRIT) {
            remaining++; moved|=y>23; assertEquals(ore,s.world().gritOre(x,y));
        }
        assertTrue(moved); assertEquals(16,remaining+s.collectedMaterials().count());
    }

    @Test void repeatedInputEventsDoNotIncreaseTickBudget() {
        var a=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),3,4);
        var b=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),3,4);
        for(var s:new FixedBlockSession[]{a,b}) {
            for(int y=20;y<32;y++) for(int x=0;x<32;x++) s.world().set(x,y,Material.GRAVEL);
            s.enqueue(()->s.collectionController().select(true,16,27));
        }
        for(int tick=0;tick<20;tick++) {
            for(int i=0;i<50;i++) b.enqueue(()->b.collectionController().select(true,16,27));
            a.tick(); b.tick(); assertEquals(a.collectedMaterials().snapshot(),b.collectedMaterials().snapshot());
            for(int y=0;y<33;y++) for(int x=0;x<32;x++) assertEquals(a.world().get(x,y),b.world().get(x,y));
        }
    }

    @Test void attachedObserverIsNotBypassedByController() {
        var s=new FixedBlockSession(new World(8,9,World.Mode.BEDROCK_ENABLED),1,4);
        s.world().set(3,3,Material.SOIL);
        s.world().setChangeSink(new World.ChangeSink() {
            public void changed(int x,int y,byte previous,byte next) { fail("unexpected change"); }
            public void invalidated() { }
        });
        s.collectionController().select(true,3,3); s.collectionController().tick();
        assertEquals(0,s.collectedMaterials().count()); assertEquals(Material.SOIL,s.world().get(3,3));
    }
}
