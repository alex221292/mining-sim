package miningsim.block;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;
import miningsim.item.*;
import miningsim.resource.*;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class InventoryTest {
    static final ItemDefinition STACK = new ItemDefinition(new ItemId("test:stack"), "stack", ItemCategory.TOOL,
            100, 200, StoragePolicy.STACKABLE, 3, OptionalInt.empty(), OptionalLong.empty());
    static final ItemDefinition LAMP = new ItemDefinition(new ItemId("test:lamp"), "lamp", ItemCategory.TOOL,
            500, 600, StoragePolicy.INDIVIDUAL, 1, OptionalInt.of(10), OptionalLong.of(20));
    static final ItemRegistry REG = new ItemRegistry(List.of(STACK, LAMP));
    static Inventory inventory(long mass, long volume, int slots) { return new Inventory(InventoryCapacity.limited(mass, volume, slots), REG); }
    static final OreComposition EMPTY = OreComposition.EMPTY;
    static OreComposition ore(int n) { return OreComposition.of(new OreComposition.Component(OreId.IRON, n), new OreComposition.Component(OreId.COPPER, 1)); }

    @Test void compactViewPreservesSparseSlotsAndAggregatesWithoutFractions() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        inv.addStack(STACK, 1);
        var lamp = new ItemInstance(REG, 10, LAMP.id(), new ItemState(List.of(new DurabilityState(4), new ChargeState(7))));
        inv.addInstance(lamp);
        inv.removeStack(0, 1);
        for (int i = 1; i <= 10_000; i++) inv.addBulk(Material.STONE_GRIT, ore(i), 5);
        var view = inv.view();
        assertEquals(1, view.slots().getFirst().index());
        assertEquals(lamp, view.slots().getFirst().instance());
        var details = miningsim.app.InventoryPresentation.itemDetails(view.slots().getFirst());
        assertTrue(details.contains("Durability: 4 / 10"));
        assertTrue(details.contains("Charge: 35% (<0.001 / <0.001 Wh)"));
        assertEquals(1, view.bulk().stacks().size());
        assertEquals(50_000, view.bulk().count());
        assertEquals(inv.oreTotal(Material.STONE_GRIT, OreId.IRON), view.bulk().stacks().getFirst().oreTotals().get(OreId.IRON));
        var bulkDetails = miningsim.app.InventoryPresentation.bulkDetails(view.bulk().stacks().getFirst());
        assertTrue(bulkDetails.stream().anyMatch(line -> line.contains("Average Fe") && line.contains("theoretical")));
        assertTrue(bulkDetails.stream().anyMatch(line -> line.contains("Average Cu")));
        assertEquals(inv.usage(), view.usage());
        assertThrows(UnsupportedOperationException.class, () -> view.slots().clear());
        inv.removeInstance(1);
        assertEquals(1, view.slots().size());
    }

    @Test void presentationUsesRealComponentsAndExactOreMass() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        var composition=OreComposition.of(new OreComposition.Component(OreId.IRON,100_000),new OreComposition.Component(OreId.GOLD,20));
        inv.addBulk(Material.STONE_GRIT,composition,2);
        var stack=inv.view().bulk().stacks().getFirst();
        var details=miningsim.app.InventoryPresentation.bulkDetails(stack);
        assertTrue(details.stream().anyMatch(line->line.contains("Average Fe 10%")));
        assertTrue(details.stream().anyMatch(line->line.contains("Average Au 20 ppm")));
        assertEquals(0,java.math.BigDecimal.valueOf(PhysicalMaterials.cellMassMg(Material.STONE_GRIT)).multiply(new java.math.BigDecimal("0.2")).compareTo(stack.componentMassMg(OreId.IRON)));
        inv.addStack(STACK,1);
        var item=miningsim.app.InventoryPresentation.itemDetails(inv.view().slots().getFirst());
        assertTrue(item.stream().noneMatch(line->line.startsWith("Durability:") || line.startsWith("Charge:")));
    }

    @Test void limitsSharedSlotsAndAtomicity() {
        var inv = inventory(3_200_000, 2_000_000, 1);
        assertEquals(0, inv.usage().totalMassMg());
        assertEquals(3_200_000, inv.usage().remainingMassMg().orElseThrow());
        assertEquals(2, inv.addStack(STACK, 2).accepted());
        assertEquals(1, inv.addStack(STACK, 5).accepted());
        assertEquals(Inventory.Status.NO_SLOTS, inv.addStack(STACK, 1).status());
        assertEquals(1, inv.addBulk(Material.SAND, EMPTY, 3).accepted());
        var snapshot = inv.snapshot();
        assertEquals(Inventory.Status.NO_MASS, inv.addBulk(Material.SAND, EMPTY, 1).status());
        assertEquals(snapshot, inv.snapshot());
        assertEquals(Inventory.Status.SUCCESS, inv.removeStack(0, 2).status());
        assertEquals(1, inv.addStack(STACK, 1).accepted());
        assertEquals(Inventory.Status.SUCCESS, inv.removeBulk(Material.SAND, 1).status());
        assertEquals(1, inv.addBulk(Material.SAND, EMPTY, 2).accepted());
    }
    @Test void volumeAndZero() {
        var inv = inventory(Long.MAX_VALUE, 2_000_000, 0);
        assertEquals(2, inv.addBulk(Material.SAND, EMPTY, 3).accepted());
        assertEquals(Inventory.Status.NO_VOLUME, inv.addBulk(Material.SOIL, EMPTY, 1).status());
        assertEquals(Inventory.Status.NO_SLOTS, inventory(Long.MAX_VALUE, Long.MAX_VALUE, 0).addStack(STACK, 1).status());
        assertThrows(IllegalArgumentException.class, () -> InventoryCapacity.limited(-1, 0, 0));
        assertEquals(Inventory.Status.NO_MASS, inventory(0, 0, 0).addBulk(Material.SAND, EMPTY, 1).status());
    }
    @Test void identityStateAndStableSlots() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        var state = new ItemState(List.of(new DurabilityState(4), new ChargeState(7)));
        var lamp = new ItemInstance(REG, 10, LAMP.id(), state);
        inv.addStack(STACK, 1);
        assertEquals(Inventory.Status.SUCCESS, inv.addInstance(lamp).status());
        var before = inv.snapshot();
        assertEquals(Inventory.Status.ID_CONFLICT, inv.addInstance(new ItemInstance(REG, 10, LAMP.id(), state)).status());
        assertEquals(before, inv.snapshot());
        inv.removeStack(0, 1);
        assertEquals(1, inv.snapshot().slots().getFirst().index());
        inv.addStack(STACK, 1);
        assertEquals(0, inv.snapshot().slots().getFirst().index());
        var removed = inv.removeInstance(1).value();
        assertEquals(10, removed.instanceId()); assertEquals(state, removed.state());
        assertEquals(Inventory.Status.SUCCESS, inv.addInstance(removed).status());
        assertThrows(UnsupportedOperationException.class, () -> before.slots().clear());
        assertEquals(2, before.slots().size());
    }
    @Test void exactFractionsAndMaterials() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        long mass = 0;
        for (var m : List.of(Material.SAND, Material.SOIL, Material.GRAVEL, Material.STONE_GRIT,
                Material.GRANITE_GRIT, Material.LIMESTONE_GRIT, Material.MARBLE_GRIT)) {
            assertEquals(1, inv.addBulk(m, EMPTY, 1).accepted());
            mass += PhysicalMaterials.cellMassMg(m);
            assertEquals(mass, inv.usage().bulkMassMg());
        }
        assertEquals(7_000_000, inv.usage().bulkVolumeMm3());
        assertEquals(0, inv.usage().occupiedSlots());
        inv.addBulk(Material.GRANITE_GRIT, ore(1), 2);
        inv.addBulk(Material.GRANITE_GRIT, ore(2), 3);
        var snap = inv.snapshot();
        var removed = inv.removeBulk(Material.GRANITE_GRIT, 6).value();
        assertEquals(6, removed.stream().mapToLong(CollectedMaterialStore.Fraction::count).sum());
        assertTrue(removed.stream().anyMatch(f -> f.composition().equals(ore(1)) && f.count() == 2));
        assertEquals(6, snap.bulk().stacks().stream().filter(s -> s.material() == Material.GRANITE_GRIT).findFirst().orElseThrow().count());
    }
    @Test void scaleAndOverflow() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        for (int i = 1; i <= 10_000; i++) assertEquals(5, inv.addBulk(Material.STONE_GRIT, ore(i), 5).accepted());
        assertEquals(50_000_000_000L, inv.usage().bulkVolumeMm3());
        assertEquals(10_000, inv.snapshot().bulk().stacks().getFirst().fractions().size());
        assertEquals(Inventory.Status.SUCCESS, inv.removeBulk(Material.STONE_GRIT, 50_000).status());
        assertEquals(0, inv.usage().totalMassMg());
        var huge = new ItemDefinition(new ItemId("test:huge"), "huge", ItemCategory.TOOL,
                Long.MAX_VALUE, 1, StoragePolicy.STACKABLE, 2, OptionalInt.empty(), OptionalLong.empty());
        var h = new Inventory(InventoryCapacity.unlimitedCapacity(), new ItemRegistry(List.of(huge)));
        assertEquals(1, h.addStack(huge, 2).accepted());
        assertEquals(Inventory.Status.OVERFLOW, h.addStack(huge, 1).status());
    }
    @Test void reverseSharedBudgetAndExactMass() {
        var inv = inventory(1_600_200, 2_000_000, 2);
        assertEquals(1, inv.addBulk(Material.SAND, EMPTY, 1).accepted());
        assertEquals(2, inv.addStack(STACK, 3).accepted());
        assertEquals(1_600_200, inv.usage().totalMassMg());
        assertEquals(Inventory.Status.NO_MASS, inv.addStack(STACK, 1).status());
        assertEquals(2, inv.removeStack(0).value().quantity());
        assertEquals(2, inv.addStack(STACK, 2).accepted());
    }
    @Test void fractionsPartialSnapshotsAndReplay() {
        var a = inventory(13_000_000, 10_000_000, 3);
        var b = inventory(13_000_000, 10_000_000, 3);
        for (var inv : List.of(a, b)) {
            assertEquals(3, inv.addBulk(Material.STONE_GRIT, ore(12), 3).accepted());
            var partial = inv.addBulk(Material.STONE_GRIT, ore(15), 5);
            assertEquals(2, partial.accepted()); assertEquals(3, partial.remainder());
            assertEquals(Inventory.Status.PARTIAL, partial.status());
            inv.removeBulkFraction(Material.STONE_GRIT, ore(12), 1);
            inv.addInstance(new ItemInstance(REG, 20, LAMP.id(), LAMP.initialState()));
            inv.addStack(STACK, 4);
        }
        assertEquals(a.snapshot(), b.snapshot());
        var old = a.snapshot();
        assertEquals(Inventory.Status.NOT_FOUND, a.removeBulk(Material.STONE_GRIT, 100).status());
        assertEquals(Inventory.Status.NOT_FOUND, a.removeStack(1, 200).status());
        assertEquals(old, a.snapshot());
        a.removeBulk(Material.STONE_GRIT, 1);
        assertNotEquals(old, a.snapshot());
    }
    @Test void incompatibleDefinitionsAndIndividualCapacity() {
        var inv = inventory(499, 10_000, 2);
        var lamp = new ItemInstance(REG, 1, LAMP.id(), LAMP.initialState());
        var snapshot = inv.snapshot();
        assertEquals(Inventory.Status.NO_MASS, inv.addInstance(lamp).status());
        var altered = new ItemDefinition(STACK.id(), "different", ItemCategory.TOOL, 100, 200,
                StoragePolicy.STACKABLE, 3, OptionalInt.empty(), OptionalLong.empty());
        assertEquals(Inventory.Status.INCOMPATIBLE_DEFINITION, inv.addStack(altered, 1).status());
        assertEquals(snapshot, inv.snapshot());
    }
    @Test void singleFractionAndRepeatedFractionsScale() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        assertEquals(50_000, inv.addBulk(Material.GRANITE_GRIT, ore(1), 50_000).accepted());
        assertEquals(1, inv.snapshot().bulk().stacks().getFirst().fractions().size());
        assertEquals(Inventory.Status.SUCCESS, inv.removeBulk(Material.GRANITE_GRIT, 50_000).status());
        for (int i = 0; i < 50_000; i++) inv.addBulk(Material.GRANITE_GRIT, ore(i % 10 + 1), 1);
        assertEquals(10, inv.snapshot().bulk().stacks().getFirst().fractions().size());
        assertEquals(135_000_000_000L, inv.usage().bulkMassMg());
    }
    @Test void exactOreTotalsAndAtomicOverflow() {
        var inv = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        var composition = OreComposition.of(new OreComposition.Component(OreId.IRON, 900_000),
                new OreComposition.Component(OreId.COPPER, 100_000));
        assertEquals(3, inv.addBulk(Material.STONE_GRIT, composition, 3).accepted());
        var stack = inv.snapshot().bulk().stacks().getFirst();
        assertEquals(2_700_000, stack.oreTotal(OreId.IRON));
        assertEquals(300_000, stack.oreTotal(OreId.COPPER));
        assertEquals(Inventory.Status.SUCCESS, inv.removeBulkFraction(Material.STONE_GRIT, composition, 2).status());
        assertEquals(900_000, inv.snapshot().bulk().stacks().getFirst().oreTotal(OreId.IRON));
        var before = inv.snapshot();
        assertEquals(Inventory.Status.INVALID_REQUEST, inv.addBulk(Material.SAND, composition, 1).status());
        assertEquals(Inventory.Status.NOT_FOUND, inv.removeBulkFraction(Material.STONE_GRIT, composition, 2).status());
        assertEquals(before, inv.snapshot());
        assertThrows(UnsupportedOperationException.class, () -> before.bulk().stacks().getFirst().fractions().clear());
    }
    @Test void restorationPreservesSparseUnmergedSlotsAndRejectsInvalidData() {
        var empty = new Inventory(InventoryCapacity.unlimitedCapacity(), REG).snapshot().bulk();
        var stack = new miningsim.item.ItemStack(REG, STACK.id(), 1);
        var instance = new ItemInstance(REG, 10, LAMP.id(), LAMP.initialState());
        var slots = List.of(new Inventory.Slot(2, stack, null), new Inventory.Slot(4, stack, null),
                new Inventory.Slot(5, null, instance));
        var inv = Inventory.restore(InventoryCapacity.limited(10_000, 10_000, 6), REG, empty, slots);
        assertEquals(slots, inv.snapshot().slots());
        assertEquals(700, inv.usage().itemMassMg());
        assertThrows(IllegalArgumentException.class, () -> Inventory.restore(InventoryCapacity.limited(10_000, 10_000, 5), REG, empty, slots));
        assertThrows(IllegalArgumentException.class, () -> Inventory.restore(InventoryCapacity.unlimitedCapacity(), REG, empty,
                List.of(new Inventory.Slot(1, null, instance), new Inventory.Slot(2, null, instance))));
        assertThrows(IllegalArgumentException.class, () -> Inventory.restore(InventoryCapacity.unlimitedCapacity(), REG, empty,
                List.of(new Inventory.Slot(1, stack, null), new Inventory.Slot(1, stack, null))));
        var source = new Inventory(InventoryCapacity.unlimitedCapacity(), REG);
        source.addBulk(Material.GRANITE_GRIT, ore(3), 5);
        source.addBulk(Material.GRANITE_GRIT, ore(4), 7);
        var original = source.snapshot().bulk();
        var restored = Inventory.restore(InventoryCapacity.unlimitedCapacity(), REG, original, slots);
        assertEquals(original, restored.snapshot().bulk());
        assertEquals(12, restored.bulkSummary().count());
        assertThrows(IllegalArgumentException.class, () -> Inventory.restore(InventoryCapacity.limited(1, 1, 10), REG, original, slots));
        var fraction = original.stacks().getFirst().fractions().getFirst();
        var duplicate = new CollectedMaterialStore.StackSnapshot(Material.GRANITE_GRIT, 10,
                List.of(fraction, fraction), java.util.Map.of());
        assertThrows(IllegalArgumentException.class, () -> Inventory.restore(InventoryCapacity.unlimitedCapacity(), REG,
                new CollectedMaterialStore.Snapshot(10, List.of(duplicate)), List.of()));
    }
    @Test void allocatorStatePersistsIssuedAndExhaustedValues() {
        var allocator = new ItemIdAllocator();
        assertEquals(1, allocator.allocate());
        assertEquals(2, ItemIdAllocator.restore(allocator.state()).allocate());
        var last = new ItemIdAllocator(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, last.allocate());
        assertEquals(0, last.state());
        assertThrows(ArithmeticException.class, () -> ItemIdAllocator.restore(last.state()).allocate());
        assertThrows(IllegalArgumentException.class, () -> ItemIdAllocator.restore(-1));
    }
    @Test void restoreFractionFailureNeverPublishesPartialAggregates() {
        var inv = inventory(20_000_000,10_000_000,0);
        inv.restoreFraction(Material.GRANITE_GRIT,ore(1),1);
        var before=inv.snapshot();
        assertThrows(IllegalArgumentException.class,()->inv.restoreFraction(Material.GRANITE_GRIT,ore(1),1));
        assertEquals(before,inv.snapshot());
        assertThrows(IllegalArgumentException.class,()->inv.restoreFraction(Material.GRANITE_GRIT,ore(2),Long.MAX_VALUE));
        assertEquals(before,inv.snapshot());
    }
}
