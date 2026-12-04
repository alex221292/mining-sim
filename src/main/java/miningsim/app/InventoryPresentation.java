package miningsim.app;

import java.math.RoundingMode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import miningsim.block.CollectedMaterialStore;
import miningsim.block.Inventory;
import miningsim.item.ChargeState;
import miningsim.item.DurabilityState;
import miningsim.item.ItemCategory;
import miningsim.resource.OreId;

/** Backend-independent details assembled from the compact, immutable owner-thread view. */
public final class InventoryPresentation {
    private InventoryPresentation() { }

    public static List<String> itemDetails(Inventory.Slot slot) {
        var stack = slot.stack();
        var instance = slot.instance();
        var definition = stack != null ? stack.definition() : instance.definition();
        long mass = stack != null ? stack.massMilligrams() : instance.massMilligrams();
        long volume = stack != null ? stack.volumeMm3() : instance.volumeMm3();
        var result = new ArrayList<String>();
        result.add(definition.displayName());
        result.add("Quantity: " + (stack != null ? stack.quantity() : 1));
        result.add("Mass: " + PhysicalFormat.mass(mass));
        result.add("Volume: " + PhysicalFormat.volume(volume));
        result.add("Type: " + category(definition.category()));
        if (instance != null) {
            instance.state().get(DurabilityState.class).ifPresent(value -> result.add("Durability: "
                    + value.remaining() + " / " + definition.maxDurability().orElseThrow()));
            instance.state().get(ChargeState.class).ifPresent(value -> result.add(charge(value.millijoules(), definition.maxChargeMillijoules().orElseThrow())));
        }
        return List.copyOf(result);
    }

    public static String category(ItemCategory category) {
        return switch(category) {
            case TOOL -> "Tool";
            case PLACEABLE -> "Placeable";
            case EQUIPMENT -> "Equipment";
            case SPECIALIZED_EQUIPMENT -> "Specialized equipment";
            case CONSUMABLE -> "Consumable";
            case INDUSTRIAL_EQUIPMENT -> "Industrial equipment";
        };
    }

    /** Display-only rounding; stored millijoules are never modified. */
    public static String charge(long current, long maximum) {
        if (current < 0 || maximum <= 0 || current > maximum) throw new IllegalArgumentException("Invalid charge");
        var percentage = BigDecimal.valueOf(current).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(maximum), 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return "Charge: " + percentage + "% (" + wattHours(current) + " / " + wattHours(maximum) + " Wh)";
    }

    private static String wattHours(long millijoules) {
        var value=BigDecimal.valueOf(millijoules).divide(BigDecimal.valueOf(3_600_000), 3, RoundingMode.HALF_UP);
        return millijoules>0 && value.signum()==0 ? "<0.001" : value.stripTrailingZeros().toPlainString();
    }

    public static List<String> bulkDetails(CollectedMaterialStore.StackSummary stack) {
        var result = new ArrayList<String>();
        result.add(CollectionHud.materialName(stack.material()));
        result.add("Quantity: " + stack.count() + " cells");
        result.add("Mass: " + PhysicalFormat.mass(stack.massMg()));
        result.add("Volume: " + PhysicalFormat.volume(stack.volumeMm3()));
        boolean any = false;
        for (var ore : OreId.values()) {
            if (stack.oreTotals().getOrDefault(ore, 0L) == 0) continue;
            any = true;
            result.add("Average " + CollectionHud.concentration(ore, stack.averagePpm(ore))
                    + " · theoretical " + theoreticalMass(stack.componentMassMg(ore)));
        }
        if (!any) result.add("No ore");
        else result.add("Theoretical mass is not guaranteed processing yield.");
        return List.copyOf(result);
    }

    /** Formats exact milligrams for display; rounding never affects the stored aggregate. */
    public static String theoreticalMass(BigDecimal milligrams) {
        if (milligrams.signum() < 0) throw new IllegalArgumentException("Negative mass");
        boolean tonnes=milligrams.compareTo(BigDecimal.valueOf(1_000_000_000L))>=0;
        boolean kilograms=milligrams.compareTo(BigDecimal.valueOf(1_000_000L))>=0;
        int shift=tonnes?9:kilograms?6:3;
        String unit=tonnes?"t":kilograms?"kg":"g";
        var value=milligrams.movePointLeft(shift).setScale(3,RoundingMode.HALF_UP);
        if(milligrams.signum()>0 && value.signum()==0) return "<0.001 " + unit;
        return value.stripTrailingZeros().toPlainString()+" "+unit;
    }
}
