package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import miningsim.app.SimulationControl;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class StalledBlockMiningTest {
    private static final OreComposition ORE=OreComposition.of(new OreComposition.Component(OreId.IRON,123),new OreComposition.Component(OreId.GOLD,7));
    private static FixedBlockSession pile(int size,Material rock,boolean upper) {
        var w=new World(96,97,World.Mode.BEDROCK_ENABLED);
        var s=new FixedBlockSession(w,42,size); int x=32,y=32;
        assertTrue(s.blocks().place(x,y,false,rock,ORE));
        if(upper) assertTrue(s.blocks().place(x,y-size,false,Material.MARBLE,ORE));
        var saved=s.blocks().saveState();
        var falling=saved.blocks().stream().map(b->new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores())).toList();
        var result=new FixedBlockSession(w,42,size);
        result.blocks().restoreState(new FixedBlockWorld.SavedState(saved.nextId(),falling));
        for(int yy=0;yy<y+2*size;yy++) for(int xx=0;xx<96;xx++)
            if(!w.get(xx,yy).isFixedRock()) w.set(xx,yy,Material.SAND);
        for(int xx=0;xx<96;xx++) w.set(xx,y+2*size,Material.WOOD);
        return result;
    }
    private static void blockTick(FixedBlockSession s) { s.blocks().step(); s.mining().tick(); }
    private static int still(FixedBlockSession s,long id) { return s.blocks().diagnostics().stream().filter(d->d.id()==id).findFirst().orElseThrow().stationaryTicks(); }
    @Test void radiusLimitedBlocksBecomeMineableWithoutPhysicalSupport() {
        for(int size:new int[]{4,8}) for(var rock:new Material[]{Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE}) {
            var s=pile(size,rock,true); var b=s.blocks(); long id=b.blockAt(32,32).id(), upper=b.blockAt(32,32-size).id();
            s.mining().select(true,32,32);
            for(int t=1;t<30;t++) { blockTick(s); assertFalse(b.miningEligibleAt(32,32)); assertEquals(0,s.mining().accumulatedWork(id)); }
            assertEquals(FixedBlockWorld.Reason.GRANULAR_RADIUS_LIMIT,b.diagnostics().stream().filter(d->d.id()==id).findFirst().orElseThrow().reason());
            blockTick(s); assertEquals(30,still(s,id)); assertTrue(b.miningEligibleAt(32,32));
            assertEquals(FixedBlockWorld.State.FALLING,b.blockAt(32,32).state()); assertFalse(b.blockSupportAt(32,32).supported());
            assertFalse(b.blockSupportAt(32,32-size).supported()); assertTrue(b.miningEligibleAt(32,32-size));
            assertEquals(2,s.mining().accumulatedWork(id));
            int required=Mining.requiredWork(rock,size);
            for(int t=2;t<=required/2;t++) blockTick(s);
            assertNull(b.blockAt(32,32)); assertEquals(0,s.mining().accumulatedWork(id));
            Material grit=switch(rock) { case STONE -> Material.STONE_GRIT; case GRANITE -> Material.GRANITE_GRIT; case LIMESTONE -> Material.LIMESTONE_GRIT; case MARBLE -> Material.MARBLE_GRIT; default -> throw new AssertionError(); };
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) { assertEquals(grit,s.world().get(32+dx,32+dy)); assertEquals(ORE,s.world().gritOre(32+dx,32+dy)); }
            assertEquals(upper,b.blockAt(32,32-size).id());
        }
    }
    @Test void movingAgainResetsAllowanceAndPreservesWork() {
        for(int size:new int[]{4,8}) {
            var s=pile(size,Material.LIMESTONE,false); var b=s.blocks(); long id=b.blockAt(32,32).id();
            for(int i=0;i<30;i++) blockTick(s);
            s.mining().select(true,32,32); int required=Mining.requiredWork(Material.LIMESTONE,size);
            for(int i=0;i<required/2-1;i++) blockTick(s);
            assertEquals(required-2,s.mining().accumulatedWork(id));
            for(int dy=0;dy<size;dy++) for(int dx=1;dx<=size;dx++) { s.world().set(32-dx,32+size+dy,Material.AIR); s.world().set(32+size-1+dx,32+size+dy,Material.AIR); }
            s.mining().select(true,32,32+size); blockTick(s);
            assertEquals(id,b.blockAt(32,32+size).id()); assertEquals(0,still(s,id));
            assertFalse(b.miningEligibleAt(32,32+size)); assertEquals(required-2,s.mining().accumulatedWork(id));
            assertEquals("MOVING",b.miningIneligibilityAt(32,32+size));
            blockTick(s); assertNotNull(b.blockAt(32,32+size));
            blockTick(s); assertNull(b.blockAt(32,32+size)); // support is rebuilt on the next tick
        }
    }
    @Test void pauseStepWaitingPinnedAndIdentity() {
        for(int size:new int[]{4,8}) {
            var s=pile(size,Material.STONE,false); var c=new SimulationControl(()->blockTick(s));
            long id=s.blocks().blockAt(32,32).id(); c.togglePause();
            for(int i=0;i<40;i++) assertFalse(c.tick()); assertEquals(0,still(s,id));
            for(int i=1;i<=30;i++) { assertTrue(c.singleStep()); assertEquals(i,still(s,id)); }
            assertTrue(s.blocks().miningEligibleAt(32,32)); assertTrue(s.blocks().removeAt(32,32));
            assertTrue(s.blocks().place(32,32,true)); long next=s.blocks().blockAt(32,32).id(); assertNotEquals(id,next);
            for(int i=0;i<40;i++) c.singleStep(); assertFalse(s.blocks().miningEligibleAt(32,32)); assertEquals(0,still(s,next));
            assertFalse(s.blocks().miningEligibleAt(0,96));
            var falling=new FixedBlockSession(new World(64,65,World.Mode.BEDROCK_ENABLED),1,size);
            assertTrue(falling.blocks().place(16,16,false));
            for(int i=0;i<FixedBlockWorld.FALL_DELAY_TICKS;i++) { blockTick(falling); assertEquals(0,still(falling,1)); assertFalse(falling.blocks().miningEligibleAt(16,16)); }
            blockTick(falling); assertEquals(0,still(falling,1)); assertFalse(falling.blocks().miningEligibleAt(16,16+size));
        }
    }
    @Test void movingIntoAnotherDensePileRequiresASecondStallDelay() {
        for(int size:new int[]{4,8}) {
            var s=pile(size,Material.STONE,false); var b=s.blocks(); long id=b.blockAt(32,32).id();
            for(int i=0;i<30;i++) blockTick(s);
            assertTrue(b.miningEligibleAt(32,32));
            for(int y=32+2*size;y<96;y++) for(int x=0;x<96;x++) s.world().set(x,y,Material.SAND);
            for(int dy=0;dy<size;dy++) for(int dx=1;dx<=size;dx++) {
                s.world().set(32-dx,32+size+dy,Material.AIR); s.world().set(32+size-1+dx,32+size+dy,Material.AIR);
            }
            blockTick(s); assertEquals(id,b.blockAt(32,32+size).id()); assertEquals(0,still(s,id));
            for(int y=0;y<96;y++) for(int x=0;x<96;x++) if(!s.world().get(x,y).isFixedRock()) s.world().set(x,y,Material.SAND);
            for(int i=1;i<30;i++) { blockTick(s); assertEquals(32+size,b.blocks().getFirst().y(),"size="+size+" tick="+i+" "+b.diagnostics()); assertFalse(b.miningEligibleAt(32,32+size)); }
            blockTick(s); assertEquals(30,still(s,id)); assertTrue(b.miningEligibleAt(32,32+size));
            assertFalse(b.blockSupportAt(32,32+size).supported());
        }
    }
    @Test void reloadRebuildsTransientCounterDeterministically() throws Exception {
        for(int size:new int[]{4,8}) {
            var s=pile(size,Material.GRANITE,true); for(int i=0;i<30;i++) blockTick(s);
            var out=new ByteArrayOutputStream(); FixedSessionIO.write(s,out); byte[] bytes=out.toByteArray();
            var a=FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed(); var b=FixedSessionIO.read(new ByteArrayInputStream(bytes)).fixed();
            long id=a.blocks().blockAt(32,32).id(); assertEquals(0,still(a,id)); assertFalse(a.blocks().miningEligibleAt(32,32));
            for(int i=0;i<30;i++) { blockTick(a); blockTick(b); assertEquals(a.blocks().diagnostics(),b.blocks().diagnostics()); }
            assertTrue(a.blocks().miningEligibleAt(32,32)); assertEquals(ORE,a.blocks().blockAt(32,32).ores());
        }
    }
    @Test void f4BroadSpoilProducesMineableUnsupportedBlocks() {
        for(int size:new int[]{4,8}) {
            var s=GranularReferenceScene.create(size);
            for(int i=0;i<60;i++) s.tick();
            long stalled=s.blocks().blocks().stream().filter(b->b.x()>=40*size && b.x()<43*size)
                .filter(b->!s.blocks().blockSupportAt(b.x(),b.y()).supported() && s.blocks().miningEligibleAt(b.x(),b.y())).count();
            assertTrue(stalled>0,"size="+size+" "+s.blocks().diagnostics());
        }
    }
}
