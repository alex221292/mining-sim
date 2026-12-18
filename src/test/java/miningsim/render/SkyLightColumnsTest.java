package miningsim.render;

import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SkyLightColumnsTest {
    @Test void allMaterialsAndFirstObstacle() {
        for (var material : Material.values()) {
            var world = new World(1, 4, material == Material.BEDROCK ? World.Mode.BEDROCK_ENABLED : World.Mode.LEGACY);
            int y = material == Material.BEDROCK ? 3 : 1;
            if (material != Material.BEDROCK) world.set(0, y, material);
            var sky = new SkyLightColumns(); sky.prepare(world, 0, 1);
            assertTrue(sky.ready(0));
            assertEquals(ShadowMask.opaque(material) ? y : 4, sky.firstOpaque(0), material.name());
        }
    }
    @Test void editsSwapsAndChunkSeamsInvalidateOnlyAffectedColumns() {
        var w = new World(130, 180); var sky = new SkyLightColumns();
        w.set(64, 10, Material.STONE); w.set(64, 70, Material.GRAVEL);
        sky.prepare(w, 63, 2); assertEquals(10, sky.firstOpaque(64));
        w.set(64, 10, Material.AIR); sky.prepare(w, 63, 2); assertEquals(70, sky.firstOpaque(64));
        w.swapCells(64, 70, 63, 71); sky.prepare(w, 63, 2);
        assertEquals(180, sky.firstOpaque(64)); assertEquals(71, sky.firstOpaque(63));
        w.set(64, 0, Material.SAND); sky.prepare(w, 63, 2); assertEquals(0, sky.firstOpaque(64));
        w.clear(); sky.prepare(w, 63, 2); assertEquals(180, sky.firstOpaque(64));
    }
    @Test void budgetFairnessContinuousChangesAndReplacement() {
        var w = new World(300, 1000); var sky = new SkyLightColumns();
        for (int i=0; i<30; i++) {
            w.set(0, 999, (i & 1)==0 ? Material.SAND : Material.AIR);
            sky.prepare(w, 0, 300);
            assertTrue(sky.reads() <= SkyLightColumns.CELL_BUDGET);
        }
        // A change at the bottom no longer restarts an already verified transparent prefix.
        assertTrue(sky.ready(299)); assertTrue(sky.ready(0));
        for (int i=0; i<10 && !sky.ready(0); i++) sky.prepare(w,0,300);
        assertTrue(sky.ready(0)); assertEquals(1000,sky.firstOpaque(0));
        var replacement=new World(300,1000); replacement.set(0,1,Material.STONE);
        sky.prepare(replacement,0,300); assertEquals(1,sky.firstOpaque(0));
    }
    @Test void columnTokensArePublishedBeforeCallbacksAndClear() {
        var w=new World(65,65); long before=w.columnRevision(64);
        w.setChangeSink(new World.ChangeSink() {
            public void changed(int x,int y,byte a,byte b) { assertTrue(w.columnRevision(x)>before); }
            public void invalidated() { }
        });
        w.set(64,0,Material.STONE); long changed=w.columnRevision(64);
        assertEquals(World.Mutation.NO_OP,w.set(64,0,Material.STONE)); assertEquals(changed,w.columnRevision(64));
        w.clear(); assertTrue(w.columnRevision(0)>before); assertTrue(w.columnRevision(64)>changed);
        var wide=new World(4097,1); assertFalse(wide.columnRevisionsAvailable());
        assertEquals(World.Mutation.CHANGED,wide.set(4096,0,Material.SAND));
        assertThrows(IllegalStateException.class,()->new SkyLightColumns().prepare(wide,0,1));
    }
    @Test void compositionKeepsSkyAndLocalIndependentAndHidesF9() {
        // Sky is now a propagated intensity rather than a binary first-obstacle test.
        assertEquals(1,ExperimentalLighting.channel(1,0,1,false));
        assertEquals(0,ExperimentalLighting.channel(0,0,1,false));
        assertEquals(.3,ExperimentalLighting.channel(0,.5,.6,false),1e-12);
        assertEquals(1,ExperimentalLighting.channel(1,.5,.6,false));
        // Every lit GPU layer, including F9, is multiplied by the same channel.
        assertEquals(0,255*ExperimentalLighting.channel(0,0,1,false));
    }
    @Test void cellularMotionAndWorldLoadRefreshColumns() throws Exception {
        var w=new World(4,8); w.set(1,1,Material.SAND);
        var sky=new SkyLightColumns(); sky.prepare(w,0,4); assertEquals(1,sky.firstOpaque(1));
        new miningsim.simulation.Simulation(w,123).step();
        sky.prepare(w,0,4); assertEquals(2,sky.firstOpaque(1));
        var out=new java.io.ByteArrayOutputStream(); miningsim.persistence.WorldIO.write(w,out);
        var loaded=miningsim.persistence.WorldIO.read(new java.io.ByteArrayInputStream(out.toByteArray()));
        sky.prepare(loaded,0,4); assertEquals(2,sky.firstOpaque(1));
        loaded.set(1,0,Material.STONE); sky.prepare(loaded,0,4); assertEquals(0,sky.firstOpaque(1));
    }
    @Test void batchCallbacksSeeCompleteVersionsAndRejectedBatchDoesNotChangeThem() {
        var w=new World(3,3);
        w.setChangeSink(new World.ChangeSink() {
            public void changed(int x,int y,byte a,byte b) { }
            public void invalidated() { }
            public void changedBatch(java.util.List<World.CellChange> changes) {
                assertTrue(w.columnRevision(0)>0); assertTrue(w.columnRevision(2)>0);
                assertEquals(Material.STONE,w.get(0,0)); assertEquals(Material.SAND,w.get(2,0));
            }
        });
        var changes=java.util.List.of(new World.CellChange(0,0,Material.AIR,Material.STONE),new World.CellChange(2,0,Material.AIR,Material.SAND));
        assertEquals(World.BatchResult.CHANGED,w.replaceAllIfMatches(changes));
        long revision=w.columnRevision(0);
        assertEquals(World.BatchResult.REJECTED,w.replaceAllIfMatches(changes)); assertEquals(revision,w.columnRevision(0));
    }
    @Test void generatedWorldUsesActualCellsAndPreparationIsReadOnly() {
        var config=new miningsim.generation.WorldGenerationConfig(123,64,65,4,24,4,16,4);
        var session=miningsim.generation.WorldGenerator.generate(config).session();
        var world=session.world(); var sky=new SkyLightColumns();
        long revision=world.mutationRevision(), ticks=session.cellularTicks();
        var profile=session.geologyProfile();
        sky.prepare(world,0,world.width());
        for (int x=0;x<world.width();x++) {
            int y=0;
            while(y<world.height() && !ShadowMask.opaque(world.get(x,y))) y++;
            assertEquals(y,sky.firstOpaque(x));
        }
        assertEquals(revision,world.mutationRevision()); assertEquals(ticks,session.cellularTicks());
        assertSame(profile,session.geologyProfile());
    }
    @Test void fixedBlockAndGranularTransactionsInvalidateColumns() {
        var w=new World(8,9,World.Mode.BEDROCK_ENABLED);
        var empty=miningsim.resource.OreComposition.EMPTY;
        assertTrue(w.putCollectedGranular(0,0,Material.SAND,empty));
        long version=w.columnRevision(0); assertTrue(version>0);
        var transfer=new World.MaterialTransfer(0,0,Material.SAND,empty,Material.AIR,empty);
        assertTrue(w.commitFixedBlockTransfer(java.util.List.of(transfer)));
        assertTrue(w.columnRevision(0)>version);
        for(int y=0;y<4;y++) for(int x=0;x<4;x++) w.set(x,y,Material.STONE);
        version=w.columnRevision(3);
        assertTrue(w.convertFixedRockToGrit(0,0,4,Material.STONE,Material.STONE_GRIT,empty));
        assertTrue(w.columnRevision(3)>version);
        var sky=new SkyLightColumns(); sky.prepare(w,0,8);
        assertEquals(0,sky.firstOpaque(3)); assertEquals(8,sky.firstOpaque(7));
    }
}
