package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class GranularShaftRegressionTest {
    @Test void f4ShaftReachesBedrockDuringRealTicks() {
        for(int size:new int[]{4,8}) {
            var session=GranularReferenceScene.create(size); int x=28*size;
            long id=session.blocks().blockAt(x,2*size).id();
            for(int i=0;i<20;i++) session.tick();
            assertNotNull(session.blocks().blockAt(x,7*size),session.blocks().diagnostics().toString());
            assertEquals(id,session.blocks().blockAt(x,7*size).id());
            int count=0;
            for(int y=0;y<8*size;y++) for(int dx=0;dx<size;dx++) {
                var m=session.world().get(x+dx,y);
                if(m==Material.SAND || m==Material.STONE_GRIT) count++;
            }
            assertEquals(2*size,count);
        }
    }
    @Test void f4PackedPileStabilizesBothStacksDuringRealTicks() {
        for(int size:new int[]{4,8}) {
            var session=GranularReferenceScene.create(size); int x=31*size;
            for(int i=0;i<30;i++) session.tick();
            for(int dx=0;dx<2;dx++) for(int dy=1;dy<=2;dy++) {
                int bx=x+dx*size,by=dy*size;
                assertNotNull(session.blocks().blockAt(bx,by),"size="+size+" "+session.blocks().diagnostics());
                assertTrue(session.blocks().miningEligibleAt(bx,by),"size="+size+" "+session.blocks().diagnostics());
            }
        }
    }
    @Test void openShaftDisplacesLayersIntoVacatedBlockArea() {
        var ore=OreComposition.of(new OreComposition.Component(OreId.IRON,123));
        var other=OreComposition.of(new OreComposition.Component(OreId.COPPER,456));
        for(int size:new int[]{4,8}) for(int layers:new int[]{1,2,3,size}) for(boolean grit:new boolean[]{false,true}) for(boolean partialRoof:new boolean[]{false,true}) {
            if(partialRoof && layers==size) continue;
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(world,size);
            int x=4*size,ground=96-size,top=ground-size;
            for(int y=top;y<=ground;y+=size) {
                assertTrue(setup.place(x-size,y,false));
                assertTrue(setup.place(x+size,y,false));
            }
            assertTrue(setup.place(x,top,false,Material.GRANITE));
            long id=setup.blockAt(x,top).id();
            var saved=setup.saveState();
            var records=saved.blocks().stream().map(b->b.id()==id
                ?new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()):b).toList();
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),records));
            for(int dy=0;dy<layers;dy++) for(int dx=0;dx<size;dx++) {
                world.set(x+dx,ground+size-1-dy,grit?Material.GRANITE_GRIT:Material.SAND);
                if(grit) world.setGritOre(x+dx,ground+size-1-dy,(dx+dy)%2==0?ore:other);
            }
            if(partialRoof) world.set(x,top-1,Material.WOOD);
            blocks.step();
            assertNotNull(blocks.blockAt(x,ground),"size="+size+" layers="+layers+" grit="+grit+" "+blocks.diagnostics());
            assertEquals(id,blocks.blockAt(x,ground).id());
            int count=0,first=0,second=0;
            for(int y=0;y<world.height();y++) for(int xx=0;xx<world.width();xx++) if(world.get(xx,y)==(grit?Material.GRANITE_GRIT:Material.SAND)) {
                count++;
                if(grit) { if(ore.equals(world.gritOre(xx,y))) first++; else if(other.equals(world.gritOre(xx,y))) second++; else fail("lost individual ore"); }
            }
            assertEquals(size*layers,count);
            if(grit) { assertEquals(size*layers/2,first); assertEquals(size*layers/2,second); }
        }
    }
    @Test void granularContactCanUseSupportPropagatedThroughMultipleRockBlocks() {
        for(int size:new int[]{4,8}) {
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(world,size);
            int x=32,ground=96-size,body=ground-3*size,target=body+size;
            assertTrue(setup.place(x,ground,false));
            assertTrue(setup.place(x,ground-size,false));
            assertTrue(setup.place(x,body,false,Material.GRANITE));
            for(int dy=0;dy<size;dy++) {
                world.set(x-1,target+dy,Material.WOOD); world.set(x+size,target+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) world.set(x+dx,target+dy,Material.SAND);
            }
            for(int dx=0;dx<size;dx++) world.set(x+dx,body-1,Material.WOOD);
            var saved=setup.saveState(); long id=setup.blockAt(x,body).id();
            var records=saved.blocks().stream().map(b->b.id()==id
                ?new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()):b).toList();
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),records));
            for(int i=0;i<20;i++) blocks.step();
            assertEquals(FixedBlockWorld.State.STATIC,blocks.blockAt(x,body).state(),blocks.diagnostics().toString());
            assertTrue(blocks.miningEligibleAt(x,body));
            assertTrue(blocks.removeAt(x,ground));
            blocks.step();
            assertFalse(blocks.miningEligibleAt(x,body));
        }
    }
    @Test void closedVentRejectsAtomicallyAndOpeningItAllowsFall() {
        for(int size:new int[]{4,8}) {
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED); var setup=new FixedBlockWorld(world,size);
            int x=32,ground=96-size,body=ground-size;
            for(int y=body;y<=ground;y+=size) { assertTrue(setup.place(x-size,y,false)); assertTrue(setup.place(x+size,y,false)); }
            assertTrue(setup.place(x,body,false,Material.GRANITE));
            var saved=setup.saveState(); long id=setup.blockAt(x,body).id();
            var records=saved.blocks().stream().map(b->b.id()==id
                ?new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()):b).toList();
            var blocks=new FixedBlockWorld(world,size); blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),records));
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) world.set(x+dx,ground+dy,Material.SAND);
            for(int dx=0;dx<size;dx++) world.set(x+dx,body-1,Material.WOOD);
            blocks.step();
            assertEquals(id,blocks.blockAt(x,body).id());
            assertEquals(FixedBlockWorld.State.STATIC,blocks.blockAt(x,body).state());
            assertTrue(blocks.miningEligibleAt(x,body));
            assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,blocks.diagnostics().stream().filter(d->d.id()==id).findFirst().orElseThrow().reason());
            for(int dy=0;dy<size;dy++) for(int dx=0;dx<size;dx++) {
                assertEquals(Material.SAND,world.get(x+dx,ground+dy)); assertEquals(Material.GRANITE,world.get(x+dx,body+dy));
            }
            for(int dx=0;dx<size;dx++) world.set(x+dx,body-1,Material.AIR);
            for(int i=0;i<=FixedBlockWorld.FALL_DELAY_TICKS;i++) blocks.step();
            assertEquals(id,blocks.blockAt(x,ground).id());
        }
    }
    @Test void radiusExhaustionIsNotSupportAndRetriesAfterLocalExcavation() {
        for(int size:new int[]{4,8}) {
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(world,size); int x=32,y=32,target=y+size;
            assertTrue(setup.place(x,y,false));
            var saved=setup.saveState();
            var b=saved.blocks().getFirst();
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),java.util.List.of(
                new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()))));
            for(int yy=0;yy<target+size;yy++) for(int xx=0;xx<world.width();xx++)
                if(!world.get(xx,yy).isFixedRock()) world.set(xx,yy,Material.SAND);
            for(int xx=0;xx<world.width();xx++) world.set(xx,target+size,Material.WOOD);
            blocks.step();
            assertEquals(FixedBlockWorld.Reason.GRANULAR_RADIUS_LIMIT,blocks.diagnostics().getFirst().reason());
            assertTrue(blocks.diagnostics().getFirst().visits()<FixedBlockWorld.GRANULAR_MAX_VISITS);
            assertTrue(blocks.diagnostics().getFirst().checks()<FixedBlockWorld.GRANULAR_MAX_CHECKS);
            assertTrue(blocks.diagnostics().getFirst().cached());
            assertEquals(FixedBlockWorld.State.FALLING,blocks.blockAt(x,y).state());
            assertFalse(blocks.blockSupportAt(x,y).supported());
            for(int tick=0;tick<30;tick++) {
                blocks.step(); assertEquals(0,blocks.granularDiagnostics().attempts());
                assertEquals(FixedBlockWorld.State.FALLING,blocks.blockAt(x,y).state());
            }
            assertTrue(blocks.miningEligibleAt(x,y),"stationary radius-limited block must be mineable");
            for(int dy=0;dy<size;dy++) for(int dx=1;dx<=size;dx++) {
                world.set(x-dx,target+dy,Material.AIR);
                world.set(x+size-1+dx,target+dy,Material.AIR);
            }
            blocks.step(); assertNotNull(blocks.blockAt(x,target),"size="+size+" "+blocks.diagnostics());
        }
    }
    @Test void independentCapacityProofCanStabilizeBeyondOneSourceRadius() {
        for(int size:new int[]{4,8}) {
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED); var setup=new FixedBlockWorld(world,size);
            int x=32,y=32,target=y+size,row=target+size-1,length=18-2*(size-1);
            assertTrue(setup.place(x,y,false)); var saved=setup.saveState(); var b=saved.blocks().getFirst();
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),java.util.List.of(
                new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()))));
            for(int dx=0;dx<size;dx++) world.set(x+dx,y-1,Material.WOOD);
            for(int dy=0;dy<size;dy++) {
                world.set(x-1,target+dy,Material.WOOD); world.set(x+size,target+dy,Material.WOOD);
                for(int dx=0;dx<size;dx++) world.set(x+dx,target+dy,Material.SAND);
            }
            for(int xx=x;xx<=x+size+length;xx++) world.set(xx,target+size,Material.WOOD);
            for(int i=0;i<length;i++) { world.set(x+size+i,row,Material.SAND); world.set(x+size+i,row-1,Material.WOOD); }
            world.set(x+size+length,row,Material.WOOD);
            blocks.step();
            assertEquals(FixedBlockWorld.Reason.GRANULAR_NO_SPACE,blocks.diagnostics().getFirst().reason(),blocks.diagnostics().toString());
            assertEquals(FixedBlockWorld.State.STATIC,blocks.blockAt(x,y).state());
            assertTrue(blocks.miningEligibleAt(x,y));
        }
    }
    @Test void openLayersOneThroughSixPreserveMatterAndReachSolidFloor() {
        for(int size:new int[]{4,8}) for(int layers=1;layers<=6;layers++) {
            var world=new World(96,97,World.Mode.BEDROCK_ENABLED);
            var setup=new FixedBlockWorld(world,size); int x=32,y=16,floor=96;
            assertTrue(setup.place(x,y,false,Material.GRANITE));
            var saved=setup.saveState(); var b=saved.blocks().getFirst();
            var blocks=new FixedBlockWorld(world,size);
            blocks.restoreState(new FixedBlockWorld.SavedState(saved.nextId(),java.util.List.of(
                new FixedBlockWorld.SavedBlock(b.id(),b.x(),b.y(),FixedBlockWorld.State.FALLING,0,false,b.material(),b.ores()))));
            for(int dy=1;dy<=layers;dy++) for(int dx=0;dx<size;dx++) world.set(x+dx,floor-dy,Material.SAND);
            for(int tick=0;tick<24;tick++) blocks.step();
            assertNotNull(blocks.blockAt(x,floor-size),"size="+size+" layers="+layers+" "+blocks.diagnostics());
            int grains=0;
            for(int yy=0;yy<world.height();yy++) for(int xx=0;xx<world.width();xx++) if(world.get(xx,yy)==Material.SAND) grains++;
            assertEquals(size*layers,grains);
        }
    }
}
