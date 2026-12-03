package miningsim.item;

import java.util.ArrayList;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.OptionalLong;

/** Absent maxima mean unsupported; present components are required and start full. */
public record ItemDefinition(ItemId id, String displayName, ItemCategory category,
        long baseMassMilligrams, long volumeMm3, StoragePolicy storagePolicy, int maxStackSize,
        OptionalInt maxDurability, OptionalLong maxChargeMillijoules) {
    public ItemDefinition {
        Objects.requireNonNull(id); Objects.requireNonNull(displayName); Objects.requireNonNull(category);
        Objects.requireNonNull(storagePolicy); Objects.requireNonNull(maxDurability); Objects.requireNonNull(maxChargeMillijoules);
        if (displayName.isBlank() || baseMassMilligrams <= 0 || volumeMm3 <= 0 || maxStackSize <= 0
                || (storagePolicy == StoragePolicy.INDIVIDUAL && maxStackSize != 1)
                || (storagePolicy == StoragePolicy.STACKABLE && (maxDurability.isPresent() || maxChargeMillijoules.isPresent()))
                || (maxDurability.isPresent() && maxDurability.getAsInt() <= 0)
                || (maxChargeMillijoules.isPresent() && maxChargeMillijoules.getAsLong() <= 0))
            throw new IllegalArgumentException("Invalid item definition");
    }

    public ItemState initialState() {
        var values = new ArrayList<ItemStateComponent>();
        maxDurability.ifPresent(v -> values.add(new DurabilityState(v)));
        maxChargeMillijoules.ifPresent(v -> values.add(new ChargeState(v)));
        return new ItemState(values);
    }

    public void validateState(ItemState state) {
        Objects.requireNonNull(state);
        var durability = state.get(DurabilityState.class);
        var charge = state.get(ChargeState.class);
        if (durability.isPresent() != maxDurability.isPresent() || charge.isPresent() != maxChargeMillijoules.isPresent()
                || (durability.isPresent() && durability.get().remaining() > maxDurability.getAsInt())
                || (charge.isPresent() && charge.get().millijoules() > maxChargeMillijoules.getAsLong()))
            throw new IllegalArgumentException("State incompatible with definition");
    }
}
