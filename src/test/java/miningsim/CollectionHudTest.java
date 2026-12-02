package miningsim;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Locale;
import miningsim.app.CollectionHud;
import miningsim.resource.OreId;
import miningsim.world.Material;
import miningsim.block.CollectedMaterialStore;
import miningsim.resource.OreComposition;
import org.junit.jupiter.api.Test;

class CollectionHudTest {
    @Test void concentrationsAreReadableAndLocaleIndependent() {
        Locale previous=Locale.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            assertEquals("Fe 12%",CollectionHud.concentration(OreId.IRON,120000));
            assertEquals("Cu 2.5%",CollectionHud.concentration(OreId.COPPER,25000));
            assertEquals("Ag 80 ppm",CollectionHud.concentration(OreId.SILVER,80));
            assertEquals("Au 5 ppm",CollectionHud.concentration(OreId.GOLD,5));
            assertEquals("Au 0.00000000001 ppm",CollectionHud.concentration(OreId.GOLD,1e-11));
            assertEquals("Fe 0.0000125%",CollectionHud.concentration(OreId.IRON,0.125));
        } finally { Locale.setDefault(previous); }
    }
    @Test void namesAndWrapping() {
        assertEquals(List.of("Sand","Soil","Gravel","Stone grit","Granite grit","Limestone grit","Marble grit"),
            List.of(Material.SAND,Material.SOIL,Material.GRAVEL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT).stream().map(CollectionHud::materialName).toList());
        assertEquals(List.of("one", "two", "three"),CollectionHud.wrap(List.of("one two three"),5,String::length));
    }
    @Test void emptyOneAndSevenStacksPreserveStoredFractions() {
        var store=new CollectedMaterialStore();
        assertEquals(1,CollectionHud.lines(store.summary()).size());
        var materials=List.of(Material.SAND,Material.SOIL,Material.GRAVEL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT);
        for(var material:materials) {
            store.restoreFraction(material,OreComposition.EMPTY,1);
            if(store.stackCount()==1) assertEquals(2,CollectionHud.lines(store.summary()).size());
        }
        var before=store.snapshot();
        var lines=CollectionHud.lines(store.summary());
        assertEquals(8,lines.size());
        assertEquals(8,CollectionHud.wrap(lines,1000,String::length).size());
        assertEquals(before,store.snapshot());
    }
}
