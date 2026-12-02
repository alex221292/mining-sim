package miningsim.resource;

import java.util.Optional;
import miningsim.world.Material;

/** Fixed-block material properties; AIR and BEDROCK have no physical substance. */
public final class PhysicalMaterials {
    public static final long CELL_EDGE_MM = 100;
    public static final long CELL_VOLUME_MM3 = CELL_EDGE_MM * CELL_EDGE_MM * CELL_EDGE_MM;
    private static final SubstanceRegistry REGISTRY = SubstanceRegistry.current();
    private PhysicalMaterials() { }

    public static Optional<SubstanceProperties> properties(Material material) {
        SubstanceId id = switch (material) {
            case AIR, BEDROCK -> null;
            case STONE, STONE_GRIT -> SubstanceRegistry.STONE;
            case GRANITE, GRANITE_GRIT -> SubstanceRegistry.GRANITE;
            case LIMESTONE, LIMESTONE_GRIT -> SubstanceRegistry.LIMESTONE;
            case MARBLE, MARBLE_GRIT -> SubstanceRegistry.MARBLE;
            case SAND -> SubstanceRegistry.SAND;
            case SOIL -> SubstanceRegistry.SOIL;
            case GRAVEL -> SubstanceRegistry.GRAVEL;
            case WATER -> SubstanceRegistry.WATER;
            case WOOD -> SubstanceRegistry.WOOD;
        };
        return id == null ? Optional.empty() : Optional.of(REGISTRY.get(id));
    }
    public static long cellMassMg(Material material) {
        return MassAccounting.cellMilligrams(properties(material).orElseThrow(() -> new IllegalArgumentException("No physical substance: " + material)));
    }
    public static long massMg(Material material, long count) {
        if (count < 0) throw new IllegalArgumentException("Negative count");
        return Math.multiplyExact(cellMassMg(material), count);
    }
    public static long volumeMm3(long count) {
        if (count < 0) throw new IllegalArgumentException("Negative count");
        return Math.multiplyExact(CELL_VOLUME_MM3, count);
    }
}
