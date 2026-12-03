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
}
