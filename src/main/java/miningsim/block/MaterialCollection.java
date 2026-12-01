package miningsim.block;

import java.util.Objects;
import miningsim.world.Material;
import miningsim.world.World;

/** Atomic single-cell transfer, called only on the fixed session's owner thread. */
public final class MaterialCollection {
    public enum Result { COLLECTED, OUT_OF_BOUNDS, UNSUPPORTED, OWNED, OVERFLOW, OBSERVER_ATTACHED }
    private final World world;
    private final FixedBlockWorld blocks;
    private final CollectedMaterialStore store;
    MaterialCollection(World world, FixedBlockWorld blocks, CollectedMaterialStore store) {
        this.world = Objects.requireNonNull(world); this.blocks = Objects.requireNonNull(blocks); this.store = Objects.requireNonNull(store);
    }
    public Result collect(int x, int y) {
        if (!world.contains(x, y)) return Result.OUT_OF_BOUNDS;
        Material material = world.get(x, y);
        if (!(material == Material.SAND || material == Material.GRAVEL || material == Material.SOIL || material.isGrit())) return Result.UNSUPPORTED;
        if (blocks.blockAt(x, y) != null) return Result.OWNED;
        if (world.hasChangeSink()) return Result.OBSERVER_ATTACHED;
        var ore = world.gritOre(x, y);
        if (world.mutationRevision() == Long.MAX_VALUE || !store.canAdd(material, ore)) return Result.OVERFLOW;
        // No callback can run between these publications; JVM-fatal failures are not recoverable.
        store.add(material, ore);
        world.set(x, y, Material.AIR);
        return Result.COLLECTED;
    }
}
