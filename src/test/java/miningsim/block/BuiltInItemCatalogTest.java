package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import miningsim.item.*;
import miningsim.generation.WorldGenerator;
import miningsim.generation.WorldGenerationConfig;
import miningsim.persistence.FixedSessionIO;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.world.World;
import org.junit.jupiter.api.Test;

class BuiltInItemCatalogTest {
    private static ItemDefinition def(String name) {
        return BuiltInItemCatalog.registry().require(new ItemId("miningsim:" + name));
    }

    @Test void catalogPropertiesAndStates() {
        var r = BuiltInItemCatalog.registry();
        assertEquals(Set.of("miningsim:iron_pickaxe", "miningsim:iron_shovel", "miningsim:wooden_beam",
                "miningsim:steel_plate", "miningsim:headlamp", "miningsim:respirator"),
                r.definitions().keySet().stream().map(ItemId::value).collect(Collectors.toSet()));
        String[] names = {"iron_pickaxe", "iron_shovel", "wooden_beam", "steel_plate", "headlamp", "respirator"};
        long[] masses = {2_500_000, 1_800_000, 6_000_000, 3_925_000, 150_000, 350_000};
        long[] volumes = {3_000_000, 4_000_000, 10_000_000, 500_000, 300_000, 800_000};
        for (int i = 0; i < names.length; i++) {
            assertEquals(masses[i], def(names[i]).baseMassMilligrams());
            assertEquals(volumes[i], def(names[i]).volumeMm3());
        }
        for (String tool : List.of("iron_pickaxe", "iron_shovel")) {
            assertEquals(1000, def(tool).maxDurability().orElseThrow());
            assertEquals(1000, def(tool).initialState().get(DurabilityState.class).orElseThrow().remaining());
        }
        assertEquals(36_000_000, def("headlamp").maxChargeMillijoules().orElseThrow());
        assertEquals(36_000_000, def("headlamp").initialState().get(ChargeState.class).orElseThrow().millijoules());
        assertTrue(def("respirator").initialState().components().isEmpty());
        for (String material : List.of("wooden_beam", "steel_plate")) {
            var d = def(material);
            int limit = material.equals("wooden_beam") ? 10 : 20;
            assertEquals(limit, d.maxStackSize());
            var stack = new ItemStack(r, d.id(), limit);
            var parts = stack.split(3);
            assertEquals(stack, parts.first().merge(parts.second()));
            assertThrows(IllegalArgumentException.class, () -> new ItemStack(r, d.id(), limit + 1));
        }
    }

    @Test void builtInRuntimeRoundTripAndAllocator() throws Exception {
        var session = new FixedBlockSession(new World(8, 9, World.Mode.BEDROCK_ENABLED), 1, 4);
        var inv = session.inventory();
        var r = inv.registry();
        assertSame(BuiltInItemCatalog.registry(), r);
        assertTrue(inv.snapshot().slots().isEmpty());
        for (String name : List.of("respirator", "iron_pickaxe", "iron_pickaxe", "iron_shovel", "headlamp", "respirator")) {
            var d = def(name);
            var state = d.initialState();
            if (name.equals("iron_pickaxe") && session.itemAllocatorState() == 2)
                state = new ItemState(List.of(new DurabilityState(123)));
            if (name.equals("headlamp")) state = new ItemState(List.of(new ChargeState(456)));
            assertEquals(Inventory.Status.SUCCESS, inv.addInstance(new ItemInstance(r, session.allocateItemId(), d.id(), state)).status());
        }
        inv.addStack(def("wooden_beam"), 7);
        inv.addStack(def("steel_plate"), 12);
        inv.removeInstance(0);
        assertEquals(0, inv.count());
        var ore = OreComposition.of(new OreComposition.Component(OreId.IRON, 1200),
                new OreComposition.Component(OreId.COPPER, 3400));
        inv.addBulk(Material.GRANITE_GRIT, ore, 2);
        var out = new ByteArrayOutputStream();
        FixedSessionIO.write(session, out);
        var loaded = FixedSessionIO.read(new ByteArrayInputStream(out.toByteArray())).fixed();
        assertEquals(inv.snapshot(), loaded.inventory().snapshot());
        assertEquals(session.itemAllocatorState(), loaded.allocateItemId());
    }

    @Test void ordinaryItemsShareBudgetsButNotBulkOrDump() {
        var r = BuiltInItemCatalog.registry();
        var inv = new Inventory(InventoryCapacity.limited(20_000_000, 11_000_000, 3), r);
        var session = new FixedBlockSession(new World(8, 9, World.Mode.BEDROCK_ENABLED), 1, 4, inv);
        assertEquals(Inventory.Status.SUCCESS, inv.addStack(def("wooden_beam"), 1).status());
        assertEquals(0, inv.count());
        assertEquals(MaterialDump.Result.EMPTY, session.dump().dump(1, 1, Material.SAND));
        assertEquals(Inventory.Status.SUCCESS, inv.addBulk(Material.SAND, OreComposition.EMPTY, 1).status());
        assertEquals(Inventory.Status.NO_VOLUME, inv.addStack(def("steel_plate"), 1).status());
        assertEquals(1, inv.count());
        var massLimited = new Inventory(InventoryCapacity.limited(6_000_000, 20_000_000, 3), r);
        assertEquals(Inventory.Status.SUCCESS, massLimited.addBulk(Material.SAND, OreComposition.EMPTY, 1).status());
        assertEquals(Inventory.Status.NO_MASS, massLimited.addStack(def("wooden_beam"), 1).status());
    }

    @Test void generatedAndDiagnosticSessionsUseCatalogAtBothSizes() {
        for (int size : new int[]{4, 8}) {
            var config = new WorldGenerationConfig(123, 64, 65, size, 24, 0, 32, 4);
            var generated = WorldGenerator.generate(config).session();
            var diagnostic = ExtractionReferenceScene.create(size);
            for (var session : List.of(generated, diagnostic)) {
                assertSame(BuiltInItemCatalog.registry(), session.inventory().registry());
                assertTrue(session.inventory().snapshot().slots().isEmpty());
            }
        }
    }
}
