package miningsim.item;

import java.util.Objects;

public final class ItemInstance {
    private final long instanceId;
    private final ItemDefinition definition;
    private final ItemState state;

    public ItemInstance(ItemRegistry registry, long instanceId, ItemId itemId, ItemState state) {
        this(Objects.requireNonNull(registry).require(itemId), instanceId, state);
    }
    private ItemInstance(ItemDefinition definition, long instanceId, ItemState state) {
        if (instanceId <= 0 || definition.storagePolicy() != StoragePolicy.INDIVIDUAL) throw new IllegalArgumentException("Invalid individual item");
        definition.validateState(state);
        this.definition = definition;
        this.instanceId = instanceId;
        this.state = state;
    }
    public long instanceId() { return instanceId; }
    public ItemId itemId() { return definition.id(); }
    public ItemDefinition definition() { return definition; }
    public ItemState state() { return state; }
    public long baseMassMilligrams() { return definition.baseMassMilligrams(); }
    public long massMilligrams() { return definition.baseMassMilligrams(); }
    public long volumeMm3() { return definition.volumeMm3(); }
    public ItemInstance withState(ItemState newState) { return new ItemInstance(definition, instanceId, newState); }
    @Override public boolean equals(Object other) {
        return other instanceof ItemInstance item && instanceId == item.instanceId
                && definition.equals(item.definition) && state.equals(item.state);
    }
    @Override public int hashCode() { return Objects.hash(instanceId, definition, state); }
}
