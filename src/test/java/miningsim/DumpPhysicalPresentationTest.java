package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import miningsim.block.CollectedMaterialStore;
import miningsim.resource.OreComposition;
import miningsim.resource.OreId;
import miningsim.world.Material;
import org.junit.jupiter.api.Test;

class DumpPhysicalPresentationTest {
    @Test void presentsMassVolumeAndConcentration() {
        var store = new CollectedMaterialStore();
        store.restoreFraction(Material.GRANITE_GRIT, OreComposition.of(new OreComposition.Component(OreId.IRON, 120_000)), 50);
        var palette = new DumpPalette(material -> { }, () -> { });
        palette.showState(store.summary(), Material.GRANITE_GRIT);
        var button = palette.button(Material.GRANITE_GRIT);
        assertTrue(button.isVisible());
        assertTrue(button.isSelected());
        assertTrue(button.getText().contains("135 kg"));
        assertTrue(button.getText().contains("50 L"));
        assertTrue(button.getText().contains("Fe 12%"));
        assertFalse(palette.button(Material.SAND).isVisible());
    }
}
