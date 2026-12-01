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
    /** Closed-space fixtures have no open exchange vent under the M6.2c.2a contract. */
    private void sealVent(Fixture f) { for(int dy=1;dy<=f.size;dy++) for(int dx=0;dx<f.size;dx++) f.world.set(f.x+dx,f.y-dy,Material.WOOD); }
    @Test void fullTargetPushesGranularChainsWithoutLosingOre() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int target=f.y+size;
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                f.world.set(f.x+dx,target+dy,Material.STONE_GRIT);
                f.world.setGritOre(f.x+dx,target+dy,(dx+dy)%2==0?ONE:FOUR);
            }
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,target),"size="+size+" "+f.blocks.diagnostics());
            assertEquals(size*size,f.blocks.diagnostics().getFirst().displacedSources());
            assertTrue(f.blocks.diagnostics().getFirst().particles()>=size*size);
            int one=0,four=0;
            for(int y=0;y<f.world.height();y++) for(int x=0;x<f.world.width();x++) if(f.world.get(x,y)==Material.STONE_GRIT) {
                if(f.world.gritOre(x,y)==ONE) one++; else if(f.world.gritOre(x,y)==FOUR) four++; else fail("lost ore");
            }
            assertEquals(size*size/2,one); assertEquals(size*size/2,four);
        }
    }
    @Test void pushesExternalGritChainWithIndividualCompositions() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int y=f.y+2*size-1, x=f.x+size-1;
            f.world.set(x,y,Material.STONE_GRIT); f.world.setGritOre(x,y,ONE);
            f.world.set(x+1,y,Material.GRANITE_GRIT); f.world.setGritOre(x+1,y,FOUR);
            for(int dx=-1;dx<=size+2;dx++) f.world.set(f.x+dx,y+1,Material.WOOD);
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,f.y+size));
            assertEquals(Material.STONE_GRIT,f.world.get(x+1,y));
            assertSame(ONE,f.world.gritOre(x+1,y));
            assertEquals(Material.GRANITE_GRIT,f.world.get(x+2,y));
            assertSame(FOUR,f.world.gritOre(x+2,y));
        }
    }
    @Test void staleTransferRejectsEveryCellAndPreservesOwnership() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int x=f.x-4,y=f.y+size;
            f.world.set(x,y,Material.STONE_GRIT); f.world.setGritOre(x,y,ONE);
            String before=snapshot(f); var blocks=f.blocks.saveState();
            var changes=List.of(
                new World.MaterialTransfer(x,y,Material.STONE_GRIT,ONE,Material.AIR,OreComposition.EMPTY),
                new World.MaterialTransfer(x+1,y,Material.WATER,OreComposition.EMPTY,Material.STONE_GRIT,ONE));
            assertFalse(f.world.commitFixedBlockTransfer(changes));
            assertEquals(before,snapshot(f)); assertEquals(blocks,f.blocks.saveState());
            assertSame(ONE,f.world.gritOre(x,y));
        }
    }
    @Test void lateralExitPrecedesCloserAirBelow() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int target=f.y+size,row=target+size-1;
            f.world.set(f.x+size/2,row,Material.MARBLE_GRIT);
            f.world.setGritOre(f.x+size/2,row,ONE);
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,target));
            int count=0;
            for(int y=0;y<f.world.height();y++) for(int x=0;x<f.world.width();x++) if(f.world.get(x,y)==Material.MARBLE_GRIT) {
                count++; assertTrue(x<f.x || x>=f.x+size); assertTrue(y>=target && y<target+size); assertSame(ONE,f.world.gritOre(x,y));
            }
            assertEquals(1,count);
        }
    }
    @Test void eachSideWallAllowsDisplacementTowardOpenSide() {
        for(int size:new int[]{4,8}) for(boolean leftWall:new boolean[]{false,true}) {
            var f=falling(size); int target=f.y+size;
            int wall=leftWall?f.x-1:f.x+size;
            for(int dy=0;dy<size;dy++) {
                f.world.set(wall,target+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) { f.world.set(f.x+dx,target+dy,Material.MARBLE_GRIT); f.world.setGritOre(f.x+dx,target+dy,ONE); }
            }
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,target),"size="+size+" leftWall="+leftWall+" "+f.blocks.diagnostics());
            int count=0,lateral=0;
            for(int y=0;y<f.world.height();y++) for(int x=0;x<f.world.width();x++) if(f.world.get(x,y)==Material.MARBLE_GRIT) {
                count++; assertSame(ONE,f.world.gritOre(x,y));
                if((leftWall?x>=f.x+size:x<f.x) && y>=target && y<target+size) lateral++;
            }
            assertEquals(size*size,count);
            assertTrue(lateral>0);
            for(int dy=0;dy<size;dy++) assertEquals(Material.WOOD,f.world.get(wall,target+dy));
        }
    }
    @Test void twoBlocksCompeteForOneConnectedAirSlotWithoutLosingMatter() {
        for(int size:new int[]{4,8}) {
            int a=2*size,b=4*size,y=32,target=y+size,row=target+size-1;
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(world,size);
            assertTrue(setup.place(a,y,false)); assertTrue(setup.place(b,y,false));
            for(int dy=0;dy<size;dy++) {
                world.set(a-1,target+dy,Material.WOOD); world.set(b+size,target+dy,Material.WOOD);
                if(dy<size-1) for(int x=a+size;x<b;x++) world.set(x,target+dy,Material.WOOD);
            }
            for(int x=a-1;x<=b+size;x++) world.set(x,target+size,Material.WOOD);
            world.set(a+size-1,row,Material.STONE_GRIT); world.setGritOre(a+size-1,row,ONE);
            world.set(b,row,Material.GRANITE_GRIT); world.setGritOre(b,row,FOUR);
            for(int x=a+size;x<b-1;x++) { world.set(x,row,Material.STONE_GRIT); world.setGritOre(x,row,ONE); }
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(3,List.of(
                new FixedBlockWorld.SavedBlock(1,a,y,FixedBlockWorld.State.FALLING,0,false),
                new FixedBlockWorld.SavedBlock(2,b,y,FixedBlockWorld.State.FALLING,0,false))));
            for(int dy=1;dy<=size;dy++) for(int dx=0;dx<size;dx++) world.set(b+dx,y-dy,Material.WOOD);
            blocks.step();
            assertNotNull(blocks.blockAt(a,target));
            assertNotNull(blocks.blockAt(b,y));
            assertEquals(1,blocks.granularDiagnostics().moved());
            int stone=0,granite=0;
            for(int yy=0;yy<world.height();yy++) for(int x=0;x<world.width();x++) {
                if(world.get(x,yy)==Material.STONE_GRIT) { stone++; assertSame(ONE,world.gritOre(x,yy)); }
                if(world.get(x,yy)==Material.GRANITE_GRIT) { granite++; assertSame(FOUR,world.gritOre(x,yy)); }
            }
            assertEquals(size,stone); assertEquals(1,granite);
        }
    }
    @Test void layersMoveSidewaysWithoutPopulatingAreaAboveBlock() {
        var materials=List.of(Material.SAND,Material.GRAVEL,Material.SOIL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT);
        for(int size:new int[]{4,8}) for(int layers=1;layers<=3;layers++) {
            var f=falling(size); int target=f.y+size;
            int[] counts=new int[materials.size()];
            for(int dy=0;dy<layers;dy++) for(int dx=0;dx<size;dx++) {
                int index=(dy*size+dx)%materials.size(); var m=materials.get(index);
                int x=f.x+dx,y=target+size-1-dy;
                f.world.set(x,y,m); counts[index]++;
                if(m.isGrit()) f.world.setGritOre(x,y,(dx+dy)%2==0?ONE:FOUR);
            }
            f.blocks.step();
            assertNotNull(f.blocks.blockAt(f.x,target),"size="+size+" layers="+layers+" "+f.blocks.diagnostics());
            for(int i=0;i<materials.size();i++) {
                int found=0;
                for(int y=0;y<f.world.height();y++) for(int x=0;x<f.world.width();x++) {
                    if(f.world.get(x,y)==materials.get(i)) {
                        found++;
                        if(materials.get(i).isGrit()) assertTrue(f.world.gritOre(x,y)==ONE || f.world.gritOre(x,y)==FOUR);
                        assertFalse(x>=f.x && x<f.x+size && y>=f.y && y<f.y+size);
                    }
                }
                assertEquals(counts[i],found);
            }
        }
    }
    @Test void tickBudgetDefersOtherBlocksWithoutInventingSupport() {
        int size=8,n=48,y=32;
        var world=new World((3*n+1)*size,97,World.Mode.BEDROCK_ENABLED);
        var setup=new FixedBlockWorld(world,size);
        var saved=new java.util.ArrayList<FixedBlockWorld.SavedBlock>();
        for(int i=0;i<n;i++) {
            int x=(3*i+1)*size;
            assertTrue(setup.place(x,y,false));
            saved.add(new FixedBlockWorld.SavedBlock(i+1,x,y,FixedBlockWorld.State.FALLING,0,false));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) world.set(x+dx,y+size+dy,Material.SAND);
        }
        var blocks=new FixedBlockWorld(world,size);
        blocks.restoreState(new FixedBlockWorld.SavedState(n+1,saved));
        blocks.step();
        assertTrue(blocks.diagnostics().stream().anyMatch(d->d.reason()==FixedBlockWorld.Reason.GRANULAR_TICK_LIMIT));
        assertTrue(blocks.granularDiagnostics().visits()<=FixedBlockWorld.GRANULAR_TICK_MAX_VISITS);
        assertTrue(blocks.granularDiagnostics().checks()<=FixedBlockWorld.GRANULAR_TICK_MAX_CHECKS);
        for(var d:blocks.diagnostics()) if(d.reason()==FixedBlockWorld.Reason.GRANULAR_TICK_LIMIT) {
            var b=blocks.blocks().stream().filter(v->v.id()==d.id()).findFirst().orElseThrow();
            assertEquals(FixedBlockWorld.State.FALLING,b.state());
            assertFalse(blocks.blockSupportAt(b.x(),b.y()).supported());
        }
        for(int i=0;i<16 && blocks.blocks().stream().anyMatch(b->b.y()==y);i++) blocks.step();
        assertTrue(blocks.blocks().stream().allMatch(b->b.y()>=y+size));
        int count=0;
        for(int yy=0;yy<world.height();yy++) for(int x=0;x<world.width();x++) if(world.get(x,yy)==Material.SAND) count++;
        assertEquals(n*size*size,count);
    }
    @Test void stabilizedSupportAndMixedWorldRoundTrip() throws Exception {
        for(int size:new int[]{4,8}) {
            var session=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),72,size);
            var w=session.world(); int x=16,y=16,target=y+size;
            assertTrue(session.blocks().place(x,y,false,Material.GRANITE,FOUR));
            for(int dy=1;dy<=size;dy++) for(int dx=0;dx<size;dx++) w.set(x+dx,y-dy,Material.WOOD);
            for(int dy=0;dy<size;dy++) {
                w.set(x-1,target+dy,Material.WOOD); w.set(x+size,target+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) { w.set(x+dx,target+dy,Material.STONE_GRIT); w.setGritOre(x+dx,target+dy,(dx+dy)%2==0?ONE:FOUR); }
            }
            for(int dx=0;dx<size;dx++) w.set(x+dx,target+size,Material.WOOD);
            w.set(3,3,Material.WATER);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) session.blocks().step();
            assertTrue(session.blocks().miningEligibleAt(x,y));
            var bytes=new ByteArrayOutputStream(); FixedSessionIO.write(session,bytes);
            var loaded=FixedSessionIO.read(new ByteArrayInputStream(bytes.toByteArray())).fixed();
            assertEquals(Material.WATER,loaded.world().get(3,3));
            assertEquals(FOUR,loaded.blocks().blockAt(x,y).ores());
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                assertEquals(Material.STONE_GRIT,loaded.world().get(x+dx,target+dy));
                assertEquals((dx+dy)%2==0?ONE:FOUR,loaded.world().gritOre(x+dx,target+dy));
            }
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) loaded.blocks().step();
            assertTrue(loaded.blocks().miningEligibleAt(x,y));
            loaded.mining().select(true,x,y);
            for(int i=0;i<Mining.requiredWork(Material.GRANITE,size)/Mining.WORK_PER_TICK;i++) loaded.mining().tick();
            assertNull(loaded.blocks().blockAt(x,y));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                assertEquals(Material.GRANITE_GRIT,loaded.world().get(x+dx,y+dy));
                assertEquals(FOUR,loaded.world().gritOre(x+dx,y+dy));
            }
        }
    }
    @Test void enclosedGranularSupportStabilizesAndIsRecheckedAfterRemoval() {
        for(int size:new int[]{4,8}) for(boolean initiallyFalling:new boolean[]{false,true}) {
            var f=falling(size); int target=f.y+size;
            assertTrue(f.blocks.place(f.x,f.y-size,false));
            if(!initiallyFalling) {
                var state=f.blocks.saveState();
                var saved=state.blocks().stream().map(b->b.id()==1
                    ?new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.STATIC,0,false,b.material(),b.ores()):b).toList();
                var restored=new FixedBlockWorld(f.world,size);
                restored.restoreState(new FixedBlockWorld.SavedState(state.nextId(),saved));
                f=new Fixture(f.world,restored,size,f.x,f.y);
            }
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+dy,Material.SAND);
            for(int dy=0;dy<size;dy++) { f.world.set(f.x-1,target+dy,Material.WOOD); f.world.set(f.x+size,target+dy,Material.WOOD); }
            for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+size,Material.WOOD);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) f.blocks.step();
            assertEquals(FixedBlockWorld.State.STATIC,f.blocks.blockAt(f.x,f.y).state());
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y));
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y-size));
            f.world.set(0,0,Material.GRAVEL);
            f.blocks.step();
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y));
            assertEquals(0,f.blocks.granularDiagnostics().attempts());
            for(int i=0;i<12;i++) f.blocks.step();
            assertEquals(FixedBlockWorld.State.STATIC,f.blocks.blockAt(f.x,f.y).state());
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+dy,Material.AIR);
            f.blocks.step();
            assertFalse(f.blocks.miningEligibleAt(f.x,f.y));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+dy,Material.SAND);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) f.blocks.step();
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+dy,Material.AIR);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) f.blocks.step();
            assertEquals(1,f.blocks.blockAt(f.x,target).id());
        }
    }
    @Test void enclosedPocketWithTooFewAirSlotsCanSupportBlock() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int y=f.y+size;
            sealVent(f);
            for(int dy=0;dy<size;dy++) {
                f.world.set(f.x-2,y+dy,Material.WOOD); f.world.set(f.x-1,y+dy,Material.WOOD); f.world.set(f.x+size,y+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,y+dy,Material.SAND);
            }
            for(int dx=-2;dx<=size;dx++) f.world.set(f.x+dx,y+size,Material.WOOD);
            f.world.set(f.x-1,y+size-1,Material.AIR);
            f.blocks.step();
            assertEquals(FixedBlockWorld.State.STATIC,f.blocks.blockAt(f.x,f.y).state());
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y));
            assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
            for(int dy=0;dy<size;dy++) { f.world.set(f.x-2,y+dy,Material.AIR); f.world.set(f.x-1,y+dy,Material.AIR); }
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) f.blocks.step();
            assertEquals(1,f.blocks.blockAt(f.x,y).id());
        }
    }
    @Test void granularSupportMayRestOnDirectlyFoundedFixedRock() {
        for(int size:new int[]{4,8}) {
            var f=falling(size); int target=f.y+size,foundation=target+size;
            sealVent(f);
            assertTrue(f.blocks.place(f.x,foundation,false,Material.MARBLE,ONE));
            for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,foundation+size,Material.WOOD);
            for(int dy=0;dy<size;dy++) {
                f.world.set(f.x-1,target+dy,Material.WOOD); f.world.set(f.x+size,target+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,target+dy,Material.GRANITE_GRIT);
            }
            f.blocks.step();
            assertEquals(FixedBlockWorld.State.STATIC,f.blocks.blockAt(f.x,f.y).state());
            assertTrue(f.blocks.miningEligibleAt(f.x,f.y));
            assertTrue(f.blocks.miningEligibleAt(f.x,foundation));
            for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,foundation+size,Material.AIR);
            f.blocks.step();
            assertFalse(f.blocks.miningEligibleAt(f.x,f.y));
        }
    }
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
            assertEquals(FixedBlockWorld.State.FALLING,f.blocks.blockAt(f.x,f.y).state());
            assertFalse(f.blocks.blockSupportAt(f.x,f.y).supported());
            f.blocks.step(); assertEquals(0,f.blocks.granularDiagnostics().attempts());
            // Choose a boundary source whose first deterministic check reaches air.
            f.world.swapCells(f.x+1,y+1,f.x,y+1);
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
            sealVent(f);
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
    @Test void referenceSceneIncludesShaftAndSupportedStacks() {
        for(int size:new int[]{4,8}) {
            var s=GranularReferenceScene.create(size);
            assertEquals(33,s.blocks().size());
            assertTrue(s.world().get((3*7+1)*size,4*size-1)==Material.WATER);
            assertEquals(Material.STONE_GRIT,s.world().get((3*8+1)*size,4*size-1));
            s.tick();
            assertTrue(s.blocks().granularDiagnostics().moved()>0);
            assertEquals(0,s.blocks().granularDiagnostics().budgetFailures());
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
            sealVent(f);
            int[][] cross={{1,0},{0,1},{1,1},{2,1},{1,2}};
            for(var p:cross) f.world.set(f.x+p[0],y+p[1],Material.STONE_GRIT);
            for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,y+size,Material.WOOD);
            for(int dy=0;dy<size;dy++) { f.world.set(f.x-1,y+dy,Material.WOOD); f.world.set(f.x+size,y+dy,Material.WOOD); }
            f.blocks.step(); assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
            f.world.set(f.x-1,y,Material.AIR);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) f.blocks.step();
            assertEquals(1,f.blocks.blockAt(f.x,y).id());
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
    @Test void minedFullGritPileDoesNotPreventSupportedBlockFromFalling() {
        for(int size:new int[]{4,8}) {
            var s=new FixedBlockSession(new World(96,97,World.Mode.BEDROCK_ENABLED),13,size);
            int x=32,ground=96-size;
            assertTrue(s.blocks().place(x,ground,false,Material.GRANITE,FOUR));
            assertTrue(s.blocks().place(x,ground-size,false,Material.MARBLE,ONE));
            s.blocks().step(); long upper=s.blocks().blockAt(x,ground-size).id();
            s.mining().select(true,x,ground);
            int workTicks=Mining.requiredWork(Material.GRANITE,size)/Mining.WORK_PER_TICK;
            for(int i=0;i<workTicks+FixedBlockWorld.FALL_DELAY_TICKS+40;i++) s.tick();
            assertNotNull(s.blocks().blockAt(x,ground),"size="+size+" "+s.blocks().diagnostics());
            assertEquals(upper,s.blocks().blockAt(x,ground).id());
            int grit=0;
            for(int y=0;y<s.world().height();y++) for(int xx=0;xx<s.world().width();xx++) if(s.world().get(xx,y)==Material.GRANITE_GRIT) {
                grit++; assertSame(FOUR,s.world().gritOre(xx,y));
            }
            assertEquals(size*size,grit);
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
    @Test void rejectionIsAtomicForMixedAndEnclosure() {
        for(int size:new int[]{4,8}) for(int kind=1;kind<3;kind++) {
            var f=falling(size); int y=f.y+size;
            if(kind==1) { f.world.set(f.x,y,Material.STONE_GRIT); f.world.setGritOre(f.x,y,FOUR); f.world.set(f.x+1,y,Material.WATER); }
            if(kind==2) {
                sealVent(f);
                int[][] cross={{1,0},{0,1},{1,1},{2,1},{1,2}};
                for(var p:cross) f.world.set(f.x+p[0],y+p[1],Material.STONE_GRIT);
                f.world.setGritOre(f.x+1,y+1,ONE);
                for(int dx=0;dx<size;dx++) f.world.set(f.x+dx,y+size,Material.WOOD);
                for(int dy=0;dy<size;dy++) { f.world.set(f.x-1,y+dy,Material.WOOD); f.world.set(f.x+size,y+dy,Material.WOOD); }
            }
            String before=snapshot(f); f.blocks.step();
            assertEquals(before,snapshot(f)); assertEquals(1,f.blocks.blockAt(f.x,f.y).id());
            assertEquals(kind==1?FixedBlockWorld.Reason.MIXED_WATER_GRANULAR:FixedBlockWorld.Reason.GRANULAR_NO_SPACE,f.blocks.diagnostics().getFirst().reason());
            if(kind==1) {
                assertEquals(FixedBlockWorld.State.FALLING,f.blocks.blockAt(f.x,f.y).state());
                assertFalse(f.blocks.blockSupportAt(f.x,f.y).supported());
                f.blocks.step(); assertEquals(before,snapshot(f));
                assertEquals(0,f.blocks.granularDiagnostics().attempts());
            }
        }
    }
}
