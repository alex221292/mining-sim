package miningsim.item;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ItemState {
    private final Map<Class<? extends ItemStateComponent>, ItemStateComponent> components;

    public ItemState(Iterable<? extends ItemStateComponent> values) {
        var copy = new HashMap<Class<? extends ItemStateComponent>, ItemStateComponent>();
        for (var value : Objects.requireNonNull(values)) {
            Objects.requireNonNull(value);
            if (copy.putIfAbsent(value.getClass(), value) != null) throw new IllegalArgumentException("Duplicate component");
        }
        components = Map.copyOf(copy);
    }

    public <T extends ItemStateComponent> Optional<T> get(Class<T> type) {
        return Optional.ofNullable(components.get(Objects.requireNonNull(type))).map(type::cast);
    }

    public Map<Class<? extends ItemStateComponent>, ItemStateComponent> components() { return components; }
    @Override public boolean equals(Object other) { return other instanceof ItemState state && components.equals(state.components); }
    @Override public int hashCode() { return components.hashCode(); }
}
