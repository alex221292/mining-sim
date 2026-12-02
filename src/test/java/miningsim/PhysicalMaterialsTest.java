package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import miningsim.app.PhysicalFormat;
import miningsim.block.CollectedMaterialStore;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.resource.PhysicalMaterials;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class PhysicalMaterialsTest {
    @Test void catalogAndScale() {
        assertEquals(1_000_000, PhysicalMaterials.CELL_VOLUME_MM3);
        long[] masses = {0, 2600000, 1600000, 1000000, 600000, 1700000, 1400000, 0,
                2700000, 2500000, 2700000, 2600000, 2700000, 2500000, 2700000};
        for (var material : Material.values()) {
            long expected = masses[Byte.toUnsignedInt(material.id())];
            assertEquals(expected != 0, PhysicalMaterials.properties(material).isPresent());
            if (expected != 0) assertEquals(expected, PhysicalMaterials.cellMassMg(material));
            else assertThrows(IllegalArgumentException.class, () -> PhysicalMaterials.cellMassMg(material));
        }
        assertThrows(ArithmeticException.class, () -> PhysicalMaterials.volumeMm3(Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> PhysicalMaterials.massMg(Material.SAND, -1));
    }
    @Test void exactAggregates() {
        var store = new CollectedMaterialStore();
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 120000),
                new OreComposition.Component(OreId.COPPER, 25000), new OreComposition.Component(OreId.GOLD, 5)), 64);
        var summary = store.summary();
        assertEquals(172_800_000L, summary.massMg());
        assertEquals(64_000_000L, summary.volumeMm3());
        assertEquals(0, new BigDecimal("20736000").compareTo(summary.componentMassMg(OreId.IRON)));
        assertEquals(0, new BigDecimal("4320000").compareTo(summary.componentMassMg(OreId.COPPER)));
        assertEquals(0, new BigDecimal("864").compareTo(summary.componentMassMg(OreId.GOLD)));
    }
    @Test void formatting() {
        assertEquals("600 g", PhysicalFormat.mass(600_000));
        assertEquals("2.7 kg", PhysicalFormat.mass(2_700_000));
        assertEquals("1.25 t", PhysicalFormat.mass(1_250_000_000));
        assertEquals("64 L", PhysicalFormat.volume(64_000_000));
        assertEquals("2.5 m³", PhysicalFormat.volume(2_500_000_000L));
        assertEquals("<0.001 L", PhysicalFormat.volume(1));
        assertFalse(PhysicalFormat.mass(Long.MAX_VALUE).contains("E"));
        assertEquals("mass overflow", PhysicalFormat.massOrOverflow(() -> Math.multiplyExact(Long.MAX_VALUE, 2)));
        assertEquals("volume overflow", PhysicalFormat.volumeOrOverflow(() -> Math.multiplyExact(Long.MAX_VALUE, 2)));
    }
    @Test void fractionsMixedMaterialsAndIntermediateOverflow() {
        var store = new CollectedMaterialStore();
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 50_000)), 5);
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 200_000)), 6);
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 400_000)), 4);
        assertEquals(40_500_000L, store.summary().massMg());
        assertEquals(15_000_000L, store.summary().volumeMm3());
        assertEquals(0, new BigDecimal("8235000").compareTo(store.summary().componentMassMg(OreId.IRON)));
        store.restoreFraction(Material.STONE_GRIT, OreComposition.of(new OreComposition.Component(OreId.GOLD, 1)), 1);
        assertEquals(0, new BigDecimal("2.6").compareTo(store.summary().componentMassMg(OreId.GOLD)));
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.GOLD, 1)), 1);
        assertEquals(0, new BigDecimal("5.3").compareTo(store.summary().componentMassMg(OreId.GOLD)));
        var huge = new CollectedMaterialStore();
        huge.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.GOLD, 1)), Long.MAX_VALUE);
        assertThrows(ArithmeticException.class, () -> huge.summary().massMg());
        assertThrows(ArithmeticException.class, () -> huge.summary().volumeMm3());
        assertEquals(new BigDecimal("24903104499507894678.900000"), huge.summary().componentMassMg(OreId.GOLD));
        assertEquals(Long.MAX_VALUE, huge.count());
    }
    @Test void compactSummaryWithTenThousandFractions() {
        var store = new CollectedMaterialStore();
        for (int i = 1; i <= 10_000; i++)
            store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, i)), 5);
        assertEquals(10_000, store.fractionCount(Material.GRANITE_GRIT));
        assertEquals(50_000, store.summary().count());
        assertEquals(135_000_000_000L, store.summary().massMg());
        assertEquals(50_000_000_000L, store.summary().volumeMm3());
        assertEquals(0, new BigDecimal("675067500").compareTo(store.summary().componentMassMg(OreId.IRON)));
    }
}
