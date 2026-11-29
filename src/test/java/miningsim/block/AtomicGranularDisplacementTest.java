package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;
import miningsim.app.SimulationControl;
import miningsim.persistence.FixedSessionIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

class AtomicGranularDisplacementTest {
    private static final OreComposition ONE=OreComposition.of(new OreComposition.Component(OreId.IRON,123));
    private static final OreComposition FOUR=OreComposition.of(new OreComposition.Component(OreId.IRON,120000),new OreComposition.Component(OreId.COPPER,25000),new OreComposition.Component(OreId.SILVER,80),new OreComposition.Component(OreId.GOLD,5));
    private record Fixture(World world,FixedBlockWorld blocks,int size,int x,int y) { }
    private Fixture falling(int size) {
        return falling(size,32,FixedBlockWorld.GRANULAR_MAX_VISITS,FixedBlockWorld.GRANULAR_MAX_CHECKS);
    }
    private Fixture falling(int size,int x,int visits,int checks) {
        var w=new World(96,97,World.Mode.BEDROCK_ENABLED);
        var setup=new FixedBlockWorld(w,size); int y=32;
        assertTrue(setup.place(x,y,false,Material.GRANITE,FOUR));
        var blocks=new FixedBlockWorld(w,size,visits,checks);
        blocks.restoreState(new FixedBlockWorld.SavedState(2,List.of(new FixedBlockWorld.SavedBlock(1,x,y,FixedBlockWorld.State.FALLING,0,false,Material.GRANITE,FOUR))));
        return new Fixture(w,blocks,size,x,y);
    }
    @Test void limitRejectsWithoutMutationAndCanRetryAfterChange() {
        for(int size:new int[]{4,8}) {
            var f=falling(size,32,1,1); int y=f.y+size;
            f.world.set(f.x+1,y+1,Material.STONE_GRIT); f.world.setGritOre(f.x+1,y+1,FOUR);
            String before=snapshot(f); f.blocks.step();
            assertEquals(before,snapshot(f));
            assertEquals(FixedBlockWorld.Reason.GRANULAR_SEARCH_LIMIT,f.blocks.diagnostics().getFirst().reason());
            f.blocks.step(); assertEquals(0,f.blocks.granularDiagnostics().attempts());
            f.world.swapCells(f.x+1,y+1,f.x,y);
            f.blocks.step(); assertEquals(1,f.blocks.granularDiagnostics().moved());
        }
    }
    @Test void chunkBoundaryAndRepeatedMovesPreserveIndividualOre() {
        for(int size:new int[]{4,8}) {
            var f=falling(size,64,FixedBlockWorld.GRANULAR_MAX_VISITS,FixedBlockWorld.GRANULAR_MAX_CHECKS);
            for(int step=0;step<2;step++) {
                int y=f.y+(step+1)*size;
                f.world.set(64,y,Material.STONE_GRIT); f.world.setGritOre(64,y,step==0?ONE:FOUR);
                f.blocks.step(); assertEquals(1,f.blocks.blockAt(64,y).id());
            }
            assertSame(ONE,f.world.gritOre(63,f.y+size));
            assertSame(FOUR,f.world.gritOre(63,f.y+2*size));
        }
    }
    @Test void physicalTickAfterDelayDisplacesStationaryGrit() {
        for(int size:new int[]{4,8}) {
            var session=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),51,size);
            var w=session.world(); int x=16,y=16,target=y+size;
            assertTrue(session.blocks().place(x,y,false));
            int gy=target+size-1;
            for(int dx=-1;dx<=1;dx++) w.set(x+dx,gy+1,Material.WOOD);
            w.set(x,gy,Material.STONE_GRIT); w.setGritOre(x,gy,FOUR);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) session.tick();
            assertEquals(1,session.blocks().blockAt(x,target).id());
            int n=0; for(int yy=0;yy<65;yy++) for(int xx=0;xx<64;xx++) if(w.get(xx,yy)==Material.STONE_GRIT) { n++; assertSame(FOUR,w.gritOre(xx,yy)); }
            assertEquals(1,n);
        }
    }
    @Test void mixedMaterialsAndEmptyOresConserved() {
        var materials=List.of(Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT);
        for(int size:new int[]{4,8}) {
            var f=falling(size);
            for(int i=0;i<materials.size();i++) f.world.set(f.x+i%size,f.y+size+i/size,materials.get(i));
            f.blocks.step(); assertNotNull(f.blocks.blockAt(f.x,f.y+size));
            for(var material:materials) {
                int count=0;
                for(int y=0;y<97;y++) for(int x=0;x<96;x++) {
                    var m=f.world.get(x,y); var ore=f.world.gritOre(x,y);
                    if(m==material) count++;
                    if(!m.isGrit()) assertTrue(ore.components().isEmpty());
                }
                assertEquals(1,count);
            }
        }
    }
    @Test void obstaclesAndBlockOwnershipRejectAtomically() {
        for(int size:new int[]{4,8}) for(int kind=0;kind<2;kind++) {
            var f=falling(size); int target=f.y+size;
            if(kind==0) f.world.set(f.x+1,target+1,Material.WOOD);
            else assertTrue(f.blocks.place(f.x,target,false,Material.MARBLE));
            if(kind==0) f.world.set(f.x,target,Material.STONE_GRIT);
            String before=snapshot(f); var blocks=f.blocks.saveState();
            f.blocks.step();
            assertEquals(before,snapshot(f));
            assertEquals(blocks.blocks().size(),f.blocks.size());
            assertEquals(1,f.blocks.blockAt(f.x,f.y).id());
        }
    }
    @Test void pauseStepAndRoundTrip() throws Exception {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),9,size);
            var w=s.world(); int x=16,y=16,gy=y+2*size-1;
            assertTrue(s.blocks().place(x,y,false));
            for(int dx=-1;dx<=1;dx++) w.set(x+dx,gy+1,Material.WOOD);
            w.set(x,gy,Material.STONE_GRIT); w.setGritOre(x,gy,ONE);
            var control=new SimulationControl(s::tick); control.togglePause();
            assertFalse(control.tick()); assertEquals(0,s.cellularTicks());
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) assertTrue(control.singleStep());
            assertNotNull(s.blocks().blockAt(x,y+size));
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
            assertEquals(s.blocks().saveState(),loaded.blocks().saveState());
            for(int yy=0;yy<65;yy++) for(int xx=0;xx<64;xx++) { assertEquals(w.get(xx,yy),loaded.world().get(xx,yy)); assertEquals(w.gritOre(xx,yy),loaded.world().gritOre(xx,yy)); }
        }
    }
    @Test void wallsAndCompetingDestinationsRejectAtomically() {
        for(int size:new int[]{4,8}) for(boolean singleOpening:new boolean[]{false,true}) {
            var f=falling(size); int x=f.x,y=f.y+size;
            for(int dx=0;dx<size;dx++) f.world.set(x+dx,y,Material.STONE_GRIT);
            f.world.set(x+1,y+size-1,Material.STONE_GRIT);
            if(singleOpening) f.world.set(x+2,y+size-1,Material.STONE_GRIT);
            for(int dy=0;dy<size;dy++) { f.world.set(x-1,y+dy,Material.WOOD); f.world.set(x+size,y+dy,Material.WOOD); }
            for(int dx=-1;dx<=size;dx++) f.world.set(x+dx,y+size,Material.WOOD);
            if(singleOpening) { f.world.set(x+1,y+size,Material.AIR); f.world.set(x+1,y+size+1,Material.WOOD); f.world.set(x,y+size+1,Material.WOOD); f.world.set(x+2,y+size+1,Material.WOOD); }
            String before=snapshot(f); f.blocks.step();
            assertEquals(before,snapshot(f)); assertEquals(1,f.blocks.blockAt(x,f.y).id());
            assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
        }
    }
    @Test void repeatedPhysicalTicksReplayDeterministically() {
        for(int size:new int[]{4,8}) {
            var a=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),43,size);
            var b=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),43,size);
            for(var s:List.of(a,b)) {
                assertTrue(s.blocks().place(16,16,false));
                int gy=16+2*size-1;
                for(int dx=-1;dx<=1;dx++) s.world().set(16+dx,gy+1,Material.WOOD);
                s.world().set(16,gy,Material.STONE_GRIT); s.world().setGritOre(16,gy,FOUR);
            }
            for(int i=0;i<24;i++) { a.tick(); b.tick(); assertEquals(a.blocks().saveState(),b.blocks().saveState()); }
            for(int y=0;y<65;y++) for(int x=0;x<64;x++) { assertEquals(a.world().get(x,y),b.world().get(x,y)); assertEquals(a.world().gritOre(x,y),b.world().gritOre(x,y)); }
        }
    }
    @Test void referenceSceneIncludesAllNineBlocks() {
        for(int size:new int[]{4,8}) {
            var s=GranularReferenceScene.create(size);
            assertEquals(9,s.blocks().size());
            assertTrue(s.world().get((3*7+1)*size,4*size-1)==Material.WATER);
            assertEquals(Material.STONE_GRIT,s.world().get((3*8+1)*size,4*size-1));
            s.tick();
            assertTrue(s.blocks().granularDiagnostics().moved()>0);
            assertEquals(1,s.blocks().granularDiagnostics().budgetFailures());
            assertEquals(1,s.blocks().granularDiagnostics().mixedFailures());
            assertTrue(s.blocks().granularDiagnostics().spaceFailures()>0);
            assertEquals(1,s.blocks().tickDiagnostics().waterAttempts());
        }
    }
    @Test void boundaryAndTwoIndependentBlocks() {
        for(int size:new int[]{4,8}) {
            var w=new World(64,65,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(w,size);
            assertTrue(setup.place(0,64-size,false));
            var bottom=new FixedBlockWorld(w,size);
            bottom.restoreState(new FixedBlockWorld.SavedState(2,List.of(new FixedBlockWorld.SavedBlock(1,0,64-size,FixedBlockWorld.State.FALLING,0,false,Material.STONE))));
            bottom.step(); assertEquals(1,bottom.blockAt(0,64-size).id());
            for(int x=0;x<64;x++) assertEquals(Material.BEDROCK,w.get(x,64));

            w=new World(64,65,World.Mode.BEDROCK_ENABLED); setup=new FixedBlockWorld(w,size);
            assertTrue(setup.place(8,16,false)); assertTrue(setup.place(32,16,false));
            w.set(8,16+size,Material.SAND); w.set(32,16+size,Material.GRAVEL);
            var blocks=new FixedBlockWorld(w,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(3,List.of(new FixedBlockWorld.SavedBlock(1,8,16,FixedBlockWorld.State.FALLING,0,false,Material.STONE),new FixedBlockWorld.SavedBlock(2,32,16,FixedBlockWorld.State.FALLING,0,false,Material.STONE))));
            blocks.step(); assertEquals(1,blocks.blockAt(8,16+size).id()); assertEquals(2,blocks.blockAt(32,16+size).id());
            assertEquals(2,blocks.granularDiagnostics().moved());
        }
    }
    @Test void blockedSearchRetriesWhenGranularBarrierChanges() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int y=f.y+size;
            int[][] cross={{1,0},{0,1},{1,1},{2,1},{1,2}};
            for(var p:cross) f.world.set(f.x+p[0],y+p[1],Material.STONE_GRIT);
            f.blocks.step(); assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
            f.world.swapCells(f.x+1,y,f.x+20,y);
            f.blocks.step(); assertEquals(1,f.blocks.blockAt(f.x,y).id());
        }
    }
    @Test void miningSupportThenRealTickDisplacesRemainingGrit() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),7,size);
            int ground=64-size;
            assertTrue(s.blocks().place(0,ground,false,Material.GRANITE,FOUR));
            assertTrue(s.blocks().place(0,ground-size,false,Material.MARBLE,ONE));
            s.blocks().step(); long upper=s.blocks().blockAt(0,ground-size).id();
            s.mining().select(true,0,ground);
            int ticks=Mining.requiredWork(Material.GRANITE,size)/Mining.WORK_PER_TICK;
            for(int i=0;i<ticks;i++) s.tick();
            assertNull(s.blocks().blockAt(0,ground));
            int relocated=0;
            for(int yy=ground-size;yy<64;yy++) for(int xx=0;xx<2*size;xx++)
                if((xx!=0 || yy!=63) && s.world().get(xx,yy)==Material.GRANITE_GRIT) {
                    s.world().swapCells(xx,yy,32+relocated%size,relocated/size); relocated++;
                }
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) s.tick();
            assertNotNull(s.blocks().blockAt(0,ground),"size="+size+" blocks="+s.blocks().blocks()+" diagnostics="+s.blocks().diagnostics());
            assertEquals(upper,s.blocks().blockAt(0,ground).id());
            int count=0;
            for(int y=0;y<65;y++) for(int x=0;x<64;x++) if(s.world().get(x,y)==Material.GRANITE_GRIT) { count++; assertSame(FOUR,s.world().gritOre(x,y)); }
            assertEquals(size*size,count);
        }
    }
    private String snapshot(Fixture f) {
        var b=new StringBuilder();
        for(int y=0;y<f.world.height();y++) for(int x=0;x<f.world.width();x++) b.append(f.world.get(x,y)).append('/').append(f.world.gritOre(x,y)).append(';');
        return b.toString();
    }
    @Test void eachMaterialAndIndividualOresSurvive() {
        var materials=List.of(Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT);
        for(int size:new int[]{4,8}) for(var material:materials) {
            var f=falling(size); int y=f.y+size;
            f.world.set(f.x,y,material);
            if(material.isGrit()) f.world.setGritOre(f.x,y,ONE);
            f.blocks.step();
            assertEquals(1,f.blocks.blockAt(f.x,y).id());
            assertEquals(FOUR,f.blocks.blockAt(f.x,y).ores());
            int count=0;
            for(int yy=0;yy<97;yy++) for(int xx=0;xx<96;xx++) if(f.world.get(xx,yy)==material) { count++; if(material.isGrit()) assertSame(ONE,f.world.gritOre(xx,yy)); assertNull(f.blocks.blockAt(xx,yy)); }
            assertEquals(1,count);
            assertEquals(1,f.blocks.granularDiagnostics().particles());
        }
    }
    @Test void exactBudgetMixedAndDistinctCompositions() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int count=size*size/2;
            int i=0;
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) if(dx%2==0) {
                int x=f.x+dx,y=f.y+size+dy;
                f.world.set(x,y,Material.STONE_GRIT); f.world.setGritOre(x,y,i++%2==0?ONE:FOUR);
            }
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,f.y+size));
            int one=0,four=0;
            for(int y=0;y<97;y++) for(int x=0;x<96;x++) if(f.world.get(x,y)==Material.STONE_GRIT) { if(f.world.gritOre(x,y)==ONE) one++; else if(f.world.gritOre(x,y)==FOUR) four++; }
            assertEquals(count/2,one); assertEquals(count/2,four);
        }
    }
    @Test void rejectionIsAtomicForBudgetMixedAndEnclosure() {
        for(int size:new int[]{4,8}) for(int kind=0;kind<3;kind++) {
            var f=falling(size); int y=f.y+size;
            if(kind==0) for(int i=0;i<size*size/2+1;i++) f.world.set(f.x+i%size,y+i/size,Material.SAND);
            if(kind==1) { f.world.set(f.x,y,Material.STONE_GRIT); f.world.setGritOre(f.x,y,FOUR); f.world.set(f.x+1,y,Material.WATER); }
            if(kind==2) {
                int[][] cross={{1,0},{0,1},{1,1},{2,1},{1,2}};
                for(var p:cross) f.world.set(f.x+p[0],y+p[1],Material.STONE_GRIT);
                f.world.setGritOre(f.x+1,y+1,ONE);
            }
            String before=snapshot(f); f.blocks.step();
            assertEquals(before,snapshot(f)); assertEquals(1,f.blocks.blockAt(f.x,f.y).id());
            assertEquals(kind==0?FixedBlockWorld.Reason.GRANULAR_BUDGET:kind==1?FixedBlockWorld.Reason.MIXED_WATER_GRANULAR:FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
        }
    }
}
