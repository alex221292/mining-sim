package miningsim.item;

import java.util.List;
import java.util.OptionalInt;
import java.util.OptionalLong;

/** Immutable gameplay definitions shared by ordinary sessions and default loading. */
public final class BuiltInItemCatalog {
    private BuiltInItemCatalog() { }

    private static final List<ItemDefinition> DEFINITIONS = List.of(
            definition("iron_pickaxe", "Iron Pickaxe", ItemCategory.TOOL, 2_500_000, 3_000_000, StoragePolicy.INDIVIDUAL, 1, 1000, 0),
            definition("iron_shovel", "Iron Shovel", ItemCategory.TOOL, 1_800_000, 4_000_000, StoragePolicy.INDIVIDUAL, 1, 1000, 0),
            definition("wooden_beam", "Wooden Beam", ItemCategory.PLACEABLE, 6_000_000, 10_000_000, StoragePolicy.STACKABLE, 10, 0, 0),
            definition("steel_plate", "Steel Plate", ItemCategory.PLACEABLE, 3_925_000, 500_000, StoragePolicy.STACKABLE, 20, 0, 0),
            definition("headlamp", "Headlamp", ItemCategory.SPECIALIZED_EQUIPMENT, 150_000, 300_000, StoragePolicy.INDIVIDUAL, 1, 0, 36_000_000),
            definition("respirator", "Respirator", ItemCategory.EQUIPMENT, 350_000, 800_000, StoragePolicy.INDIVIDUAL, 1, 0, 0));
    private static final ItemRegistry REGISTRY = new ItemRegistry(DEFINITIONS);

    public static ItemRegistry registry() { return REGISTRY; }

    private static ItemDefinition definition(String id, String name, ItemCategory category, long mass, long volume,
            StoragePolicy policy, int limit, int durability, long charge) {
        return new ItemDefinition(new ItemId("miningsim:" + id), name, category, mass, volume, policy, limit,
                durability == 0 ? OptionalInt.empty() : OptionalInt.of(durability),
                charge == 0 ? OptionalLong.empty() : OptionalLong.of(charge));
    }
}
