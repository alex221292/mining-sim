package miningsim.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ItemRegistry {
    private final Map<ItemId, ItemDefinition> definitions;

    public ItemRegistry(Iterable<ItemDefinition> values) {
        var copy = new HashMap<ItemId, ItemDefinition>();
        for (var value : Objects.requireNonNull(values)) {
            Objects.requireNonNull(value);
            if (copy.putIfAbsent(value.id(), value) != null) throw new IllegalArgumentException("Duplicate item ID: " + value.id());
        }
        definitions = Map.copyOf(copy);
    }
    public Optional<ItemDefinition> find(ItemId id) { return Optional.ofNullable(definitions.get(Objects.requireNonNull(id))); }
    public ItemDefinition require(ItemId id) { return find(id).orElseThrow(() -> new IllegalArgumentException("Unknown item: " + id)); }
    public Map<ItemId, ItemDefinition> definitions() { return definitions; }
}
