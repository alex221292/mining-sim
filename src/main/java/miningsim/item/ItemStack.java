package miningsim.item;

import java.util.Objects;

public final class ItemStack {
    private final ItemDefinition definition;
    private final int quantity;

    public ItemStack(ItemRegistry registry, ItemId id, int quantity) {
        this(Objects.requireNonNull(registry).require(id), quantity);
    }
    private ItemStack(ItemDefinition definition, int quantity) {
        if (definition.storagePolicy() != StoragePolicy.STACKABLE || quantity <= 0 || quantity > definition.maxStackSize())
            throw new IllegalArgumentException("Invalid stack");
        Math.multiplyExact(definition.baseMassMilligrams(), quantity);
        Math.multiplyExact(definition.volumeMm3(), quantity);
        this.definition = definition;
        this.quantity = quantity;
    }
    public ItemId itemId() { return definition.id(); }
    public ItemDefinition definition() { return definition; }
    public int quantity() { return quantity; }
    @Override public boolean equals(Object other) {
        return other instanceof ItemStack stack && definition.equals(stack.definition) && quantity == stack.quantity;
    }
    @Override public int hashCode() { return Objects.hash(definition, quantity); }
    public long massMilligrams() { return Math.multiplyExact(definition.baseMassMilligrams(), quantity); }
    public long volumeMm3() { return Math.multiplyExact(definition.volumeMm3(), quantity); }
    public Split split(int amount) {
        if (amount <= 0 || amount >= quantity) throw new IllegalArgumentException("Invalid split");
        return new Split(new ItemStack(definition, amount), new ItemStack(definition, quantity - amount));
    }
    public ItemStack merge(ItemStack other) {
        Objects.requireNonNull(other);
        if (!definition.equals(other.definition)) throw new IllegalArgumentException("Different definitions");
        return new ItemStack(definition, Math.addExact(quantity, other.quantity));
    }
    public record Split(ItemStack first, ItemStack second) { }
}
