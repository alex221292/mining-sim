package miningsim.block;

import java.util.Objects;
import miningsim.world.Material;
import miningsim.world.World;

/** Atomic single-cell transfer, called only on the fixed session's owner thread. */
public final class MaterialCollection {
    public enum Result { COLLECTED, OUT_OF_BOUNDS, UNSUPPORTED, OWNED, OVERFLOW, OBSERVER_ATTACHED, NO_MASS, NO_VOLUME }
    private final World world;
    private final FixedBlockWorld blocks;
    private final Inventory store;
    MaterialCollection(World world, FixedBlockWorld blocks, Inventory store) {
        this.world = Objects.requireNonNull(world); this.blocks = Objects.requireNonNull(blocks); this.store = Objects.requireNonNull(store);
    }
    public Result collect(int x, int y) {
        if (!world.contains(x, y)) return Result.OUT_OF_BOUNDS;
        Material material = world.get(x, y);
        if (!(material == Material.SAND || material == Material.GRAVEL || material == Material.SOIL || material.isGrit())) return Result.UNSUPPORTED;
        if (blocks.blockAt(x, y) != null) return Result.OWNED;
        if (world.hasChangeSink()) return Result.OBSERVER_ATTACHED;
        var ore = world.gritOre(x, y);
        if (world.mutationRevision() == Long.MAX_VALUE) return Result.OVERFLOW;
        // No callback can run between these publications; JVM-fatal failures are not recoverable.
        var result = store.addBulk(material, ore, 1);
        if (result.status() != Inventory.Status.SUCCESS) return switch (result.status()) {
            case NO_MASS -> Result.NO_MASS; case NO_VOLUME -> Result.NO_VOLUME; default -> Result.OVERFLOW;
        };
        world.set(x, y, Material.AIR);
        return Result.COLLECTED;
    }
}
