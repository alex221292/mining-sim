package miningsim.item;

import java.util.Objects;

/** Stable namespace:path identifier, independent of registration order. */
public record ItemId(String value) {
    public ItemId {
        Objects.requireNonNull(value);
        if (!value.matches("[a-z0-9_.-]+:[a-z0-9/_.-]+")) throw new IllegalArgumentException("Invalid item ID: " + value);
    }
}
