package miningsim.block;

/** Immutable capacity; unlimited is explicit and does not encode infinity as a number. */
public record InventoryCapacity(boolean unlimited, long massMg, long volumeMm3, int itemSlots) {
    public InventoryCapacity {
        if (massMg < 0 || volumeMm3 < 0 || itemSlots < 0) throw new IllegalArgumentException("Negative capacity");
        if (unlimited && (massMg != 0 || volumeMm3 != 0 || itemSlots != 0))
            throw new IllegalArgumentException("Unlimited has no numeric budgets");
    }
    public static InventoryCapacity unlimitedCapacity() { return new InventoryCapacity(true, 0, 0, 0); }
    public static InventoryCapacity limited(long massMg, long volumeMm3, int slots) {
        return new InventoryCapacity(false, massMg, volumeMm3, slots);
    }
}
