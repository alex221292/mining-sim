package miningsim.block;

import miningsim.item.ItemId;
import miningsim.item.ItemIdAllocator;
import miningsim.item.ItemInstance;
import miningsim.item.StoragePolicy;

/** Bounded owner-thread sandbox insertion using the inventory's capacity rules. */
public final class ItemSpawn {
    public static final int MAX_QUANTITY = 1000;
    public enum Reason { SUCCESS, INVALID_REQUEST, UNKNOWN_ITEM, NO_MASS, NO_VOLUME, NO_SLOTS, OVERFLOW, ID_EXHAUSTED, STALE_TARGET }
    public record Result(int requested, int added, int remainder, Reason reason) { }
    private ItemSpawn() { }

    static Result add(Inventory inventory, ItemIdAllocator allocator, ItemId id, int quantity) {
        java.util.Objects.requireNonNull(inventory);
        java.util.Objects.requireNonNull(allocator);
        if (id == null || quantity <= 0 || quantity > MAX_QUANTITY)
            return new Result(quantity, 0, quantity, Reason.INVALID_REQUEST);
        var definition = inventory.registry().find(id).orElse(null);
        if (definition == null) return new Result(quantity, 0, quantity, Reason.UNKNOWN_ITEM);
        if (definition.storagePolicy() == StoragePolicy.STACKABLE) {
            var result = inventory.addStack(definition, quantity);
            return new Result(quantity, (int) result.accepted(), (int) result.remainder(), reason(result.limitingReason()));
        }
        int added = 0;
        Reason reason = Reason.SUCCESS;
        while (added < quantity) {
            var capacity = inventory.instanceCapacity(definition);
            if (capacity != Inventory.Status.SUCCESS) { reason = reason(capacity); break; }
            if (allocator.state() == 0) { reason = Reason.ID_EXHAUSTED; break; }
            long next = allocator.allocate();
            var result = inventory.addInstance(new ItemInstance(inventory.registry(), next, id, definition.initialState()));
            if (result.status() != Inventory.Status.SUCCESS)
                throw new IllegalStateException("Preflight and insertion disagree: " + result.status());
            added++;
        }
        return new Result(quantity, added, quantity - added, reason);
    }

    private static Reason reason(Inventory.Status status) {
        return switch (status) {
            case SUCCESS -> Reason.SUCCESS;
            case NO_MASS -> Reason.NO_MASS;
            case NO_VOLUME -> Reason.NO_VOLUME;
            case NO_SLOTS -> Reason.NO_SLOTS;
            case OVERFLOW -> Reason.OVERFLOW;
            default -> Reason.INVALID_REQUEST;
        };
    }
}
