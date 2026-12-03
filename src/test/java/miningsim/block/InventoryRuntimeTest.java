package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import miningsim.item.*;
import miningsim.resource.OreComposition;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class InventoryRuntimeTest {
    @Test void limitedCapacityCollectDumpAndRefusal() {
        var inv = new Inventory(InventoryCapacity.limited(3_200_000, 10_000_000, 0), new ItemRegistry(List.of()));
        var world = new World(16, 17, World.Mode.BEDROCK_ENABLED);
        var session = new FixedBlockSession(world, 42, 4, inv);
        for (int x = 1; x <= 3; x++) world.set(x, 1, Material.SAND);
        assertSame(inv, session.inventory());
        assertEquals(MaterialCollection.Result.COLLECTED, session.collection().collect(1, 1));
        assertEquals(MaterialCollection.Result.COLLECTED, session.collection().collect(2, 1));
        var before = inv.snapshot();
        long revision = world.mutationRevision();
        assertEquals(MaterialCollection.Result.NO_MASS, session.collection().collect(3, 1));
        assertEquals(before, inv.snapshot());
        assertEquals(revision, world.mutationRevision());
        assertEquals(Material.SAND, world.get(3, 1));
        assertEquals(MaterialDump.Result.DUMPED, session.dump().dump(5, 1, Material.SAND));
        assertEquals(MaterialCollection.Result.COLLECTED, session.collection().collect(3, 1));
        assertEquals(2, inv.count());
        assertEquals(3_200_000, inv.usage().totalMassMg());
        assertEquals(OreComposition.EMPTY, world.gritOre(5, 1));
    }
    @Test void volumeLimitLeavesCellIntact() {
        var inv = new Inventory(InventoryCapacity.limited(Long.MAX_VALUE, 0, 0), new ItemRegistry(List.of()));
        var world = new World(8, 9, World.Mode.BEDROCK_ENABLED);
        var session = new FixedBlockSession(world, 1, 4, inv);
        world.set(1, 1, Material.SOIL);
        assertEquals(MaterialCollection.Result.NO_VOLUME, session.collection().collect(1, 1));
        assertEquals(Material.SOIL, world.get(1, 1));
        assertEquals(0, inv.count());
    }
    @Test void itemMassSharesBudgetWhileFullItemSlotsDoNotBlockBulk() {
        var def = new ItemDefinition(new ItemId("test:tool"),"tool",ItemCategory.TOOL,1_600_000,1,
                StoragePolicy.STACKABLE,2,OptionalInt.empty(),OptionalLong.empty());
        var inv = new Inventory(InventoryCapacity.limited(3_200_000,10_000_000,1),new ItemRegistry(List.of(def)));
        var world = new World(8,9,World.Mode.BEDROCK_ENABLED);
        var session = new FixedBlockSession(world,1,4,inv);
        assertEquals(1,inv.addStack(def,1).accepted());
        world.set(1,1,Material.SAND); world.set(2,1,Material.SAND);
        assertEquals(MaterialCollection.Result.COLLECTED,session.collection().collect(1,1));
        assertEquals(MaterialCollection.Result.NO_MASS,session.collection().collect(2,1));
        assertEquals(0,inv.addStack(def,1).accepted());
        assertEquals(1,inv.usage().occupiedSlots());
        assertEquals(Material.SAND,world.get(2,1));
    }
    @Test void controllerSkipsTooHeavyCandidateAndCollectsLighterOne() {
        var inv=new Inventory(InventoryCapacity.limited(2_800_000,10_000_000,0),new ItemRegistry(List.of()));
        var world=new World(16,17,World.Mode.BEDROCK_ENABLED);
        var session=new FixedBlockSession(world,1,4,inv);
        assertEquals(1,inv.addBulk(Material.SOIL,OreComposition.EMPTY,1).accepted());
        world.set(5,5,Material.GRANITE_GRIT); world.set(5,4,Material.SOIL);
        session.enqueue(()->session.collectionController().select(true,5,5));
        session.applyCommands(); session.collectionController().tick();
        assertEquals(Material.GRANITE_GRIT,world.get(5,5));
        assertEquals(Material.AIR,world.get(5,4));
        assertEquals(2,inv.count(Material.SOIL));
    }
    @Test void refusedTransfersPreserveRevisionsActivityAndBothSides() {
        var inv=new Inventory(InventoryCapacity.limited(0,0,0),new ItemRegistry(List.of()));
        var world=new World(16,17,World.Mode.BEDROCK_ENABLED);
        var session=new FixedBlockSession(world,1,4,inv);
        var ore=OreComposition.of(new OreComposition.Component(miningsim.resource.OreId.IRON,42));
        world.set(1,1,Material.GRANITE_GRIT); world.setGritOre(1,1,ore);
        world.setActivityTracking(true);
        var activity=new boolean[world.activityTileColumns()*world.activityTileRows()];
        world.collectActivity(activity);
        long revision=world.mutationRevision(), terrain=world.rigidTerrainRevision();
        var snapshot=inv.snapshot();
        assertEquals(MaterialCollection.Result.NO_MASS,session.collection().collect(1,1));
        assertEquals(MaterialCollection.Result.OUT_OF_BOUNDS,session.collection().collect(-1,1));
        assertEquals(MaterialDump.Result.EMPTY,session.dump().dump(2,1,Material.GRANITE_GRIT));
        assertEquals(MaterialDump.Result.OUT_OF_BOUNDS,session.dump().dump(-1,1,Material.GRANITE_GRIT));
        java.util.Arrays.fill(activity,false); world.collectActivity(activity);
        for(boolean changed:activity) assertFalse(changed);
        assertEquals(revision,world.mutationRevision()); assertEquals(terrain,world.rigidTerrainRevision());
        assertEquals(Material.GRANITE_GRIT,world.get(1,1)); assertEquals(ore,world.gritOre(1,1));
        assertEquals(snapshot,inv.snapshot());
    }
    @Test void allReachableTransferRefusalsPreserveWorldInventoryAndActivity() throws Exception {
        for(int variant=0;variant<15;variant++) {
            var cap=variant==4?InventoryCapacity.limited(0,10_000_000,0)
                    :variant==5?InventoryCapacity.limited(Long.MAX_VALUE,0,0):InventoryCapacity.unlimitedCapacity();
            var inv=new Inventory(cap,new ItemRegistry(List.of()));
            var world=new World(16,17,World.Mode.BEDROCK_ENABLED);
            var s=new FixedBlockSession(world,1,4,inv);
            world.set(1,1,Material.SAND);
            if(variant>=6 && variant!=8) assertEquals(1,inv.addBulk(Material.SAND,OreComposition.EMPTY,1).accepted());
            if(variant==14) assertEquals(Long.MAX_VALUE/1_600_000-1,
                    inv.addBulk(Material.SAND,OreComposition.EMPTY,Long.MAX_VALUE/1_600_000-1).accepted());
            if(variant==2 || variant==9) assertTrue(s.blocks().place(4,4,false,Material.STONE));
            if(variant==2) world.set(4,4,Material.SAND);
            if(variant==3 || variant==10) world.setChangeSink(new World.ChangeSink() {
                public void changed(int x,int y,byte a,byte b) { fail("callback"); }
                public void invalidated() { }
            });
            if(variant==11 || variant==13) { var f=World.class.getDeclaredField("mutationRevision"); f.setAccessible(true); f.setLong(world,Long.MAX_VALUE); }
            world.setActivityTracking(true); var mask=new boolean[world.activityTileColumns()*world.activityTileRows()]; world.collectActivity(mask);
            long rev=world.mutationRevision(), terrain=world.rigidTerrainRevision(); var before=inv.snapshot();
            var cells=new Material[world.width()*world.height()]; var ores=new OreComposition[cells.length];
            for(int y=0;y<world.height();y++) for(int x=0;x<world.width();x++) { int i=y*world.width()+x; cells[i]=world.get(x,y); ores[i]=world.gritOre(x,y); }
            switch(variant) {
                case 0 -> assertEquals(MaterialCollection.Result.OUT_OF_BOUNDS,s.collection().collect(-1,0));
                case 1 -> assertEquals(MaterialCollection.Result.UNSUPPORTED,s.collection().collect(2,2));
                case 2 -> assertEquals(MaterialCollection.Result.OWNED,s.collection().collect(4,4));
                case 3 -> assertEquals(MaterialCollection.Result.OBSERVER_ATTACHED,s.collection().collect(1,1));
                case 4 -> assertEquals(MaterialCollection.Result.NO_MASS,s.collection().collect(1,1));
                case 5 -> assertEquals(MaterialCollection.Result.NO_VOLUME,s.collection().collect(1,1));
                case 6 -> assertEquals(MaterialDump.Result.OUT_OF_BOUNDS,s.dump().dump(-1,0,Material.SAND));
                case 7 -> assertEquals(MaterialDump.Result.UNSUPPORTED,s.dump().dump(2,2,Material.WATER));
                case 8 -> assertEquals(MaterialDump.Result.EMPTY,s.dump().dump(2,2,Material.SAND));
                case 9 -> assertEquals(MaterialDump.Result.OWNED,s.dump().dump(4,4,Material.SAND));
                case 10 -> assertEquals(MaterialDump.Result.OBSERVER_ATTACHED,s.dump().dump(2,2,Material.SAND));
                case 11 -> assertEquals(MaterialDump.Result.OVERFLOW,s.dump().dump(2,2,Material.SAND));
                case 12 -> assertEquals(MaterialDump.Result.OCCUPIED,s.dump().dump(1,1,Material.SAND));
                case 13 -> assertEquals(MaterialCollection.Result.OVERFLOW,s.collection().collect(1,1));
                case 14 -> assertEquals(MaterialCollection.Result.OVERFLOW,s.collection().collect(1,1));
            }
            java.util.Arrays.fill(mask,false); world.collectActivity(mask); for(boolean changed:mask) assertFalse(changed,"variant "+variant);
            assertEquals(rev,world.mutationRevision()); assertEquals(terrain,world.rigidTerrainRevision()); assertEquals(before,inv.snapshot());
            for(int y=0;y<world.height();y++) for(int x=0;x<world.width();x++) { int i=y*world.width()+x; assertEquals(cells[i],world.get(x,y)); assertEquals(ores[i],world.gritOre(x,y)); }
        }
    }
}
