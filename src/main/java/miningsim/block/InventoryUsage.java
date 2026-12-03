package miningsim.block;

import java.util.OptionalLong;

public record InventoryUsage(long bulkMassMg, long bulkVolumeMm3, long itemMassMg,
        long itemVolumeMm3, int occupiedSlots, OptionalLong remainingMassMg,
        OptionalLong remainingVolumeMm3, OptionalLong remainingSlots) {
    public long totalMassMg() { return Math.addExact(bulkMassMg, itemMassMg); }
    public long totalVolumeMm3() { return Math.addExact(bulkVolumeMm3, itemVolumeMm3); }
}
