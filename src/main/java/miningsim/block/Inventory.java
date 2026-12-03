package miningsim.block;

import java.util.ArrayList;
import java.util.List;
import java.util.NavigableMap;
import java.util.OptionalLong;
import java.util.TreeMap;
import miningsim.item.ItemDefinition;
import miningsim.item.ItemInstance;
import miningsim.item.ItemRegistry;
import miningsim.item.ItemStack;
import miningsim.item.StoragePolicy;
import miningsim.resource.OreComposition;
import miningsim.resource.PhysicalMaterials;
import miningsim.world.Material;

/** Mutable single-owner-thread inventory; snapshots and item values are immutable. */
public final class Inventory {
    public enum Status { SUCCESS, PARTIAL, NO_MASS, NO_VOLUME, NO_SLOTS, NOT_FOUND,
        ID_CONFLICT, INCOMPATIBLE_DEFINITION, INVALID_REQUEST, OVERFLOW }
    public record AddResult(Status status, long accepted, long remainder, Status limitingReason) { }
    public record Removal<T>(Status status, T value) { }
    public record Slot(int index, ItemStack stack, ItemInstance instance) { }
    public record Snapshot(InventoryCapacity capacity, InventoryUsage usage,
            CollectedMaterialStore.Snapshot bulk, List<Slot> slots) {
        public Snapshot { slots = List.copyOf(slots); }
    }
    private final InventoryCapacity capacity;
    private final ItemRegistry registry;
    private final CollectedMaterialStore bulk = new CollectedMaterialStore();
    private final NavigableMap<Integer, Slot> slots = new TreeMap<>();
    private long bulkMass, bulkVolume, itemMass, itemVolume;

    public Inventory(InventoryCapacity capacity, ItemRegistry registry) {
        this.capacity = java.util.Objects.requireNonNull(capacity);
        this.registry = java.util.Objects.requireNonNull(registry);
    }
    public InventoryUsage usage() {
        return new InventoryUsage(bulkMass, bulkVolume, itemMass, itemVolume, slots.size(),
                capacity.unlimited() ? OptionalLong.empty() : OptionalLong.of(capacity.massMg() - bulkMass - itemMass),
                capacity.unlimited() ? OptionalLong.empty() : OptionalLong.of(capacity.volumeMm3() - bulkVolume - itemVolume),
                capacity.unlimited() ? OptionalLong.empty() : OptionalLong.of((long) capacity.itemSlots() - slots.size()));
    }
    public Snapshot snapshot() { return new Snapshot(capacity, usage(), bulk.snapshot(), new ArrayList<>(slots.values())); }
    private long massRoom() { return (capacity.unlimited() ? Long.MAX_VALUE : capacity.massMg()) - bulkMass - itemMass; }
    private long volumeRoom() { return (capacity.unlimited() ? Long.MAX_VALUE : capacity.volumeMm3()) - bulkVolume - itemVolume; }
    private AddResult rejected(Status status, long requested) { return new AddResult(status, 0, requested, status); }
    private AddResult result(long requested, long accepted, Status reason) {
        return new AddResult(accepted == requested ? Status.SUCCESS : accepted == 0 ? reason : Status.PARTIAL,
                accepted, requested - accepted, accepted == requested ? Status.SUCCESS : reason);
    }
    private Status physicalReason(long mass, long volume) {
        if (massRoom() < mass) return capacity.unlimited() ? Status.OVERFLOW : Status.NO_MASS;
        if (volumeRoom() < volume) return capacity.unlimited() ? Status.OVERFLOW : Status.NO_VOLUME;
        return Status.SUCCESS;
    }
    public AddResult addBulk(Material material, OreComposition ore, long amount) {
        if (material == null || ore == null || amount <= 0 ||
                !(material == Material.SAND || material == Material.GRAVEL || material == Material.SOIL || material.isGrit()) ||
                (!material.isGrit() && !ore.components().isEmpty())) return rejected(Status.INVALID_REQUEST, amount);
        long mass = PhysicalMaterials.cellMassMg(material), volume = PhysicalMaterials.CELL_VOLUME_MM3;
        long accepted = Math.min(amount, Math.min(massRoom() / mass, volumeRoom() / volume));
        Status reason = physicalReason(mass, volume);
        if (accepted < amount && reason == Status.SUCCESS) {
            reason = massRoom() / mass <= volumeRoom() / volume
                    ? (capacity.unlimited() ? Status.OVERFLOW : Status.NO_MASS)
                    : (capacity.unlimited() ? Status.OVERFLOW : Status.NO_VOLUME);
        }
        if (accepted == 0) return rejected(reason, amount);
        try { bulk.addBatch(material, ore, accepted); }
        catch (ArithmeticException ex) { return rejected(Status.OVERFLOW, amount); }
        bulkMass += mass * accepted; bulkVolume += volume * accepted;
        return result(amount, accepted, reason);
    }
    public Removal<List<CollectedMaterialStore.Fraction>> removeBulk(Material material, long amount) {
        if (material == null || amount <= 0) return new Removal<>(Status.INVALID_REQUEST, null);
        if (bulk.count(material) < amount) return new Removal<>(Status.NOT_FOUND, null);
        var removed = new ArrayList<CollectedMaterialStore.Fraction>();
        long left = amount;
        while (left > 0) {
            var ore = bulk.firstFraction(material);
            long n = Math.min(left, bulk.firstFractionCount(material));
            removed.add(new CollectedMaterialStore.Fraction(ore, n));
            bulk.removeBatch(material, ore, n); left -= n;
        }
        bulkMass -= PhysicalMaterials.cellMassMg(material) * amount;
        bulkVolume -= PhysicalMaterials.CELL_VOLUME_MM3 * amount;
        return new Removal<>(Status.SUCCESS, List.copyOf(removed));
    }
    /** Remove an explicitly selected exact fraction. */
    public Removal<CollectedMaterialStore.Fraction> removeBulkFraction(Material material, OreComposition ore, long amount) {
        if (material == null || ore == null || amount <= 0) return new Removal<>(Status.INVALID_REQUEST, null);
        if (bulk.count(material, ore) < amount) return new Removal<>(Status.NOT_FOUND, null);
        bulk.removeBatch(material, ore, amount);
        bulkMass -= PhysicalMaterials.cellMassMg(material) * amount;
        bulkVolume -= PhysicalMaterials.CELL_VOLUME_MM3 * amount;
        return new Removal<>(Status.SUCCESS, new CollectedMaterialStore.Fraction(ore, amount));
    }
    private boolean compatible(ItemDefinition definition) {
        return registry.find(definition.id()).filter(definition::equals).isPresent();
    }
    private int freeSlot() {
        int index = 0;
        for (int used : slots.navigableKeySet()) {
            if (used != index) break;
            if (index == Integer.MAX_VALUE) return -1;
            index++;
        }
        return !capacity.unlimited() && index >= capacity.itemSlots() ? -1 : index;
    }
    public AddResult addStack(ItemDefinition definition, long amount) {
        if (definition == null || amount <= 0 || definition.storagePolicy() != StoragePolicy.STACKABLE)
            return rejected(Status.INVALID_REQUEST, amount);
        if (!compatible(definition)) return rejected(Status.INCOMPATIBLE_DEFINITION, amount);
        long mass = definition.baseMassMilligrams(), volume = definition.volumeMm3();
        long physical = Math.min(amount, Math.min(massRoom() / mass, volumeRoom() / volume));
        long available = 0;
        for (var slot : slots.values()) if (slot.stack() != null && slot.stack().definition().equals(definition))
            available += definition.maxStackSize() - slot.stack().quantity();
        long free = capacity.unlimited() ? (long) Integer.MAX_VALUE + 1 - slots.size() : capacity.itemSlots() - slots.size();
        long slotRoom;
        try { slotRoom = Math.addExact(available, Math.multiplyExact(free, (long) definition.maxStackSize())); }
        catch (ArithmeticException ex) { slotRoom = Long.MAX_VALUE; }
        long accepted = Math.min(physical, slotRoom);
        Status reason = physical < amount ? (massRoom() / mass <= volumeRoom() / volume
                ? (capacity.unlimited() ? Status.OVERFLOW : Status.NO_MASS)
                : (capacity.unlimited() ? Status.OVERFLOW : Status.NO_VOLUME)) : Status.NO_SLOTS;
        if (slotRoom < physical) reason = Status.NO_SLOTS;
        if (accepted == 0) return rejected(reason, amount);
        long left = accepted;
        for (var entry : slots.entrySet()) {
            var s = entry.getValue().stack();
            if (s == null || !s.definition().equals(definition)) continue;
            int n = (int) Math.min(left, definition.maxStackSize() - s.quantity());
            if (n > 0) entry.setValue(new Slot(entry.getKey(), new ItemStack(registry, definition.id(), s.quantity() + n), null));
            left -= n;
            if (left == 0) break;
        }
        while (left > 0) {
            int index = freeSlot();
            int n = (int) Math.min(left, definition.maxStackSize());
            slots.put(index, new Slot(index, new ItemStack(registry, definition.id(), n), null)); left -= n;
        }
        itemMass += accepted * mass; itemVolume += accepted * volume;
        return result(amount, accepted, reason);
    }
    public AddResult addInstance(ItemInstance instance) {
        if (instance == null) return rejected(Status.INVALID_REQUEST, 1);
        if (!compatible(instance.definition())) return rejected(Status.INCOMPATIBLE_DEFINITION, 1);
        for (var slot : slots.values()) if (slot.instance() != null && slot.instance().instanceId() == instance.instanceId())
            return rejected(Status.ID_CONFLICT, 1);
        int index = freeSlot();
        if (index < 0) return rejected(Status.NO_SLOTS, 1);
        Status reason = physicalReason(instance.massMilligrams(), instance.volumeMm3());
        if (reason != Status.SUCCESS) return rejected(reason, 1);
        slots.put(index, new Slot(index, null, instance));
        itemMass += instance.massMilligrams(); itemVolume += instance.volumeMm3();
        return result(1, 1, Status.SUCCESS);
    }
    public Removal<ItemStack> removeStack(int index, int amount) {
        if (index < 0 || amount <= 0) return new Removal<>(Status.INVALID_REQUEST, null);
        var slot = slots.get(index);
        if (slot == null || slot.stack() == null || amount > slot.stack().quantity()) return new Removal<>(Status.NOT_FOUND, null);
        var s = slot.stack();
        var removed = new ItemStack(registry, s.itemId(), amount);
        if (amount == s.quantity()) slots.remove(index);
        else slots.put(index, new Slot(index, new ItemStack(registry, s.itemId(), s.quantity() - amount), null));
        itemMass -= removed.massMilligrams(); itemVolume -= removed.volumeMm3();
        return new Removal<>(Status.SUCCESS, removed);
    }
    public Removal<ItemStack> removeStack(int index) {
        if (index < 0) return new Removal<>(Status.INVALID_REQUEST, null);
        var slot = slots.get(index);
        return slot == null || slot.stack() == null ? new Removal<>(Status.NOT_FOUND, null)
                : removeStack(index, slot.stack().quantity());
    }
    public Removal<ItemInstance> removeInstance(int index) {
        if (index < 0) return new Removal<>(Status.INVALID_REQUEST, null);
        var slot = slots.get(index);
        if (slot == null || slot.instance() == null) return new Removal<>(Status.NOT_FOUND, null);
        var instance = slot.instance(); slots.remove(index);
        itemMass -= instance.massMilligrams(); itemVolume -= instance.volumeMm3();
        return new Removal<>(Status.SUCCESS, instance);
    }
}
