package miningsim.block;

import java.util.Objects;
import miningsim.world.Material;
import miningsim.world.World;

/** Owner-thread, single-cell transfer from collected storage to an unowned air cell. */
public final class MaterialDump {
    public enum Result { DUMPED, OUT_OF_BOUNDS, UNSUPPORTED, EMPTY, OCCUPIED, OWNED, OBSERVER_ATTACHED, INVALID, OVERFLOW }
    private final World world;
    private final FixedBlockWorld blocks;
    private final CollectedMaterialStore store;
    MaterialDump(World world, FixedBlockWorld blocks, CollectedMaterialStore store) {
        this.world = Objects.requireNonNull(world); this.blocks = Objects.requireNonNull(blocks); this.store = Objects.requireNonNull(store);
    }
    boolean hasMaterial(Material material) { return material != null && store.count(material) > 0; }
    public Result dump(int x, int y, Material material) {
        if (!world.contains(x, y)) return Result.OUT_OF_BOUNDS;
        if (material == null || !(material == Material.SAND || material == Material.SOIL || material == Material.GRAVEL || material.isGrit())) return Result.UNSUPPORTED;
        var ore = store.firstFraction(material);
        if (ore == null) return Result.EMPTY;
        if (blocks.blockAt(x, y) != null) return Result.OWNED;
        if (world.get(x, y) != Material.AIR) return Result.OCCUPIED;
        if (world.hasChangeSink()) return Result.OBSERVER_ATTACHED;
        if (!store.canRemove(material, ore) || !material.isGrit() && !ore.components().isEmpty()) return Result.INVALID;
        if (world.mutationRevision() == Long.MAX_VALUE) return Result.OVERFLOW;
        // World preallocates ore metadata and publishes without callbacks. The validated removal cannot fail normally.
        if (!world.putCollectedGranular(x, y, material, ore)) return Result.INVALID;
        store.remove(material, ore);
        return Result.DUMPED;
    }
}
