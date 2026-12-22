package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import miningsim.app.SimulationControl;
import miningsim.persistence.FixedSessionIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import org.junit.jupiter.api.Test;

class PhysicalExtractionTest {
    @Test void exactVolumeAndSharedCompositionAtTransferBoundary() {
        var ores=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),
                new OreComposition.Component(OreId.COPPER,25000),
                new OreComposition.Component(OreId.SILVER,80),
                new OreComposition.Component(OreId.GOLD,5));
        Material[] rocks={Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
        Material[] grits={Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT};
        var one=OreComposition.of(new OreComposition.Component(OreId.IRON,120000));
        for(int size:new int[]{4,8}) for(int i=0;i<rocks.length;i++) for(var composition:new OreComposition[]{OreComposition.EMPTY,one,ores}) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),42,size);
            int y=32-size;
            assertTrue(s.blocks().place(0,y,false,rocks[i],composition));
            s.blocks().step();
            long id=s.blocks().blockAt(0,y).id();
            s.mining().select(true,0,y);
            int ticks=Mining.requiredWork(rocks[i],size)/Mining.WORK_PER_TICK;
            for(int t=1;t<ticks;t++) s.mining().tick();
            assertNotNull(s.blocks().blockAt(0,y));
            s.mining().tick();
            assertNull(s.blocks().blockAt(0,y));
            assertEquals(0,s.mining().accumulatedWork(id));
            assertFalse(s.blocks().extractMined(id,0,y,Integer.MAX_VALUE));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                assertEquals(grits[i],s.world().get(dx,y+dy));
                assertSame(composition,s.world().gritOre(dx,y+dy));
            }
        }
    }
    @Test void invalidWorldDoesNotPartiallyConvert() {
        var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),42,4);
        assertTrue(s.blocks().place(0,28,false));
        s.blocks().step();
        long id=s.blocks().blockAt(0,28).id();
        s.world().set(2,29,Material.WATER);
        assertFalse(s.blocks().extractMined(id,0,28,120));
        assertEquals(id,s.blocks().blockAt(0,28).id());
        assertEquals(Material.WATER,s.world().get(2,29));
        assertEquals(Material.STONE,s.world().get(1,29));
        s.mining().select(true,2,29);
        assertDoesNotThrow(()->s.mining().tick());
        assertEquals(0,s.mining().accumulatedWork(id));
    }
    @Test void insufficientWorkPinnedAndWrongIdAreRejected() {
        var s=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        assertTrue(s.blocks().place(0,12,true));
        s.blocks().step();
        long id=s.blocks().blockAt(0,12).id();
        assertFalse(s.blocks().extractMined(id,0,12,120));
        s.blocks().releaseStroke(); s.blocks().step();
        assertFalse(s.blocks().extractMined(id,0,12,119));
        assertFalse(s.blocks().extractMined(id+1,0,12,120));
        assertEquals(id,s.blocks().blockAt(0,12).id());
        assertEquals(16,count(s.world(),Material.STONE));
        assertEquals(0,count(s.world(),Material.STONE_GRIT));
    }
    @Test void newGritMovesDuringCompletionTick() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(32,33,World.Mode.BEDROCK_ENABLED),17,size);
            int y=16-size;
            for(int x=size;x<2*size;x++) s.world().set(x,16,Material.WOOD);
            assertTrue(s.blocks().place(size,y,false));
            assertTrue(s.blocks().place(0,y,false,Material.LIMESTONE));
            s.mining().select(true,0,y);
            int ticks=Mining.requiredWork(Material.LIMESTONE,size)/Mining.WORK_PER_TICK;
            for(int t=1;t<ticks;t++) s.tick();
            assertNotNull(s.blocks().blockAt(0,y));
            s.tick();
            assertNull(s.blocks().blockAt(0,y));
            assertEquals(size*size,count(s.world(),Material.LIMESTONE_GRIT));
            boolean moved=false;
            for(int x=0;x<size;x++) if(s.world().get(x,16)==Material.LIMESTONE_GRIT) moved=true;
            assertTrue(moved);
        }
    }
    @Test void extractionReferenceSceneCoversRocksAndCompositions() {
        for(int size:new int[]{4,8}) {
            var s=ExtractionReferenceScene.create(size);
            var rocks=new Material[]{Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE};
            for(int i=0;i<4;i++) {
                int x=(2+3*i)*size,y=96-size;
                assertEquals(rocks[i],s.world().get(x,y));
                assertEquals(i==0?0:i==1?1:4,s.blocks().blockAt(x,y).ores().components().size());
            }
            assertTrue(count(s.world(),Material.WATER)>0);
            s.tick();
        }
    }

    private static final OreComposition MIXED=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),
            new OreComposition.Component(OreId.COPPER,25000),new OreComposition.Component(OreId.SILVER,80),
            new OreComposition.Component(OreId.GOLD,5));
    private static void mineAtBoundary(FixedBlockSession s,int x,int y) {
        var p=s.mining().progressAt(x,y);
        s.mining().select(true,x,y);
        for(int i=0;i<p.requiredWork()/Mining.WORK_PER_TICK;i++) s.mining().tick();
        assertNull(s.blocks().blockAt(x,y));
    }
    private static long count(World w,Material m) {
        long count=0; for(int y=0;y<w.height();y++) for(int x=0;x<w.width();x++) if(w.get(x,y)==m) count++;
        return count;
    }
    private static void equalWorlds(FixedBlockSession a,FixedBlockSession b) {
        assertEquals(a.blocks().saveState(),b.blocks().saveState());
        for(int y=0;y<a.world().height();y++) for(int x=0;x<a.world().width();x++) {
            assertEquals(a.world().get(x,y),b.world().get(x,y));
            assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y));
            assertEquals(a.blocks().blockAt(x,y),b.blocks().blockAt(x,y));
        }
    }
    @Test void miningIntoWaterConservesOreAndReplaysForBothSizes() throws Exception {
        for(int size:new int[]{4,8}) {
            var a=new FixedBlockSession(new World(48,49,World.Mode.BEDROCK_ENABLED),981,size);
            var b=new FixedBlockSession(new World(48,49,World.Mode.BEDROCK_ENABLED),981,size);
            for(var s:new FixedBlockSession[]{a,b}) {
                int y=24-size;
                for(int x=0;x<size;x++) s.world().set(x,24,Material.WOOD);
                assertTrue(s.blocks().place(0,y,false,Material.GRANITE,MIXED));
                assertTrue(s.blocks().place(2*size,y,false,Material.MARBLE,OreComposition.of(new OreComposition.Component(OreId.GOLD,7))));
                assertTrue(s.blocks().place(32,48-size,false,Material.STONE,OreComposition.of(new OreComposition.Component(OreId.COPPER,300))));
                for(int x=2*size;x<3*size;x++) s.world().set(x,24,Material.WOOD);
                for(int x=0;x<48;x++) for(int yy=30;yy<40;yy++) s.world().set(x,yy,Material.WATER);
                s.blocks().step();
                mineAtBoundary(s,0,y); mineAtBoundary(s,2*size,y);
                for(int x=0;x<size;x++) s.world().set(x,24,Material.AIR);
                for(int x=2*size;x<3*size;x++) s.world().set(x,24,Material.AIR);
            }
            long water=count(a.world(),Material.WATER);
            for(int t=0;t<65;t++) { a.tick(); b.tick(); }
            equalWorlds(a,b);
            assertEquals(water,count(a.world(),Material.WATER));
            assertEquals(size*size,count(a.world(),Material.GRANITE_GRIT));
            assertEquals(size*size,count(a.world(),Material.MARBLE_GRIT));
            long iron=0,copper=0,silver=0,gold=0;
            for(int y=0;y<49;y++) for(int x=0;x<48;x++) {
                var ore=a.world().gritOre(x,y);
                iron+=ore.ppm(OreId.IRON); copper+=ore.ppm(OreId.COPPER);
                silver+=ore.ppm(OreId.SILVER); gold+=ore.ppm(OreId.GOLD);
                if(a.world().get(x,y).isGrit()) assertNull(a.blocks().blockAt(x,y));
            }
            long cells=(long)size*size;
            assertEquals(cells*120000,iron); assertEquals(cells*25000,copper);
            assertEquals(cells*80,silver); assertEquals(cells*12,gold);
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(a,out);
            assertEquals(10,java.nio.ByteBuffer.wrap(out.toByteArray()).getInt(4));
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
            equalWorlds(a,loaded);
            assertNotNull(loaded.blocks().blockAt(32,48-size));
            assertNull(loaded.mining().progressAt(0,24-size));
            assertEquals(a.blocks().saveState().nextId(),loaded.blocks().saveState().nextId());
        }
    }
    @Test void completedMiningSingleStepAndNewId() {
        var s=new FixedBlockSession(new World(16,17,World.Mode.BEDROCK_ENABLED),1,4);
        assertTrue(s.blocks().place(0,12,false,Material.LIMESTONE));
        var control=new SimulationControl(s::tick); s.mining().select(true,0,12);
        for(int i=0;i<29;i++) control.tick();
        long id=s.blocks().blockAt(0,12).id(); control.togglePause();
        assertFalse(control.tick()); assertNotNull(s.blocks().blockAt(0,12));
        assertTrue(control.singleStep()); assertNull(s.blocks().blockAt(0,12));
        assertEquals(0,s.mining().accumulatedWork(id));
        for(int y=12;y<16;y++) for(int x=0;x<4;x++) s.world().set(x,y,Material.AIR);
        assertTrue(s.blocks().place(0,12,false,Material.LIMESTONE));
        assertNotEquals(id,s.blocks().blockAt(0,12).id());
        assertEquals(0,s.mining().progressAt(0,12).accumulatedWork());
        assertTrue(control.singleStep()); assertEquals(0,s.mining().progressAt(0,12).accumulatedWork());
    }
    @Test void lossAndRestorationOfVerticalAndHorizontalSupport() {
        for(int size:new int[]{4,8}) for(boolean restore:new boolean[]{false,true}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,size);
            int y=64-2*size;
            assertTrue(s.blocks().place(0,64-size,false));
            assertTrue(s.blocks().place(0,y,false,Material.STONE,MIXED));
            assertTrue(s.blocks().place(0,y-size,false));
            assertTrue(s.blocks().place(size,y,false));
            s.blocks().step();
            assertTrue(s.blocks().blockSupportAt(0,y-size).supported());
            assertTrue(s.blocks().blockSupportAt(size,y).supported());
            mineAtBoundary(s,0,y);
            // Move the complete grit volume to free cells; no substance is deleted.
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++)
                s.world().swapCells(dx,y+dy,4*size+dx,dy);
            for(int t=0;t<FixedBlockWorld.FALL_DELAY_TICKS;t++) {
                if(restore && t==3) assertTrue(s.blocks().place(0,y,false));
                s.blocks().step();
                assertNotNull(s.blocks().blockAt(0,y-size));
                assertNotNull(s.blocks().blockAt(size,y));
                assertEquals(restore && t>=3,s.blocks().blockSupportAt(0,y-size).supported());
                assertEquals(restore && t>=3,s.blocks().blockSupportAt(size,y).supported());
            }
            s.blocks().step();
            if(!restore) {
                assertNull(s.blocks().blockAt(0,y-size));
                assertNull(s.blocks().blockAt(size,y));
            }
            assertEquals(size*size,count(s.world(),Material.STONE_GRIT));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++)
                assertSame(MIXED,s.world().gritOre(4*size+dx,dy));
        }
    }
    @Test void fallingBlockDisplacesSparseMinedGrit() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),2,size);
            int ground=64-size;
            assertTrue(s.blocks().place(0,ground,false,Material.GRANITE,MIXED));
            assertTrue(s.blocks().place(0,ground-2*size,false,Material.MARBLE));
            long upper=s.blocks().blockAt(0,ground-2*size).id();
            s.blocks().step(); mineAtBoundary(s,0,ground);
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++)
                if(dx!=0 || dy!=size-1) s.world().swapCells(dx,ground+dy,3*size+dx,dy);
            for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS+4;i++) s.blocks().step();
            var block=s.blocks().blockAt(0,ground);
            assertNotNull(block); assertEquals(upper,block.id());
            assertEquals(size*size,count(s.world(),Material.GRANITE_GRIT));
            long composed=0;
            for(int y=0;y<65;y++) for(int x=0;x<64;x++) if(s.world().get(x,y)==Material.GRANITE_GRIT) { assertSame(MIXED,s.world().gritOre(x,y)); composed++; }
            assertEquals(size*size,composed);
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                assertNull(s.blocks().blockAt(3*size+dx,dy));
                if(dx!=0 || dy!=size-1) assertSame(MIXED,s.world().gritOre(3*size+dx,dy));
            }
        }
    }
}
