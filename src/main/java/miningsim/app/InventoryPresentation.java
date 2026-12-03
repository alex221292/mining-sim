package miningsim.app;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import miningsim.block.CollectedMaterialStore;
import miningsim.block.Inventory;
import miningsim.item.ChargeState;
import miningsim.item.DurabilityState;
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
        result.add("Type: " + definition.category());
        if (instance != null) {
            instance.state().get(DurabilityState.class).ifPresent(value -> result.add("Durability: "
                    + value.remaining() + " / " + definition.maxDurability().orElseThrow()));
            instance.state().get(ChargeState.class).ifPresent(value -> result.add("Charge: "
                    + value.millijoules() + " / " + definition.maxChargeMillijoules().orElseThrow() + " mJ"));
        }
        return List.copyOf(result);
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
            var massGrams = stack.componentMassMg(ore).movePointLeft(3).setScale(9, RoundingMode.HALF_UP).stripTrailingZeros();
            result.add("Average " + CollectionHud.concentration(ore, stack.averagePpm(ore))
                    + " · theoretical " + massGrams.toPlainString() + " g");
        }
        if (!any) result.add("No ore");
        else result.add("Theoretical mass is not guaranteed processing yield.");
        return List.copyOf(result);
    }
}
