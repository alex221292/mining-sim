# M6.4b — Item Foundation

The headless `miningsim.item` package is independent of the world and UI. Definitions use namespace:path IDs, categories without implicit behavior, positive direct mass in milligrams and external volume in cubic millimetres. Registry construction registers definitions and rejects duplicates; the published snapshot is immutable. No global mutable registry exists. Definitions use immutable optional maxima for required durability and charge components. Stackable definitions cannot have state; individual definitions have stack limit one. Initial components start full. Zero durability and zero millijoule charge are valid and do not destroy an item. State values and published component maps are immutable; updates create and validate a new instance while preserving its ID. No wear, charging, repair or consumption is implemented.

Stacks have strictly positive counts bounded by their definition. Split requires two nonempty results; merge requires the same definition and a result within its limit. Exact mass and volume multiplication throws on overflow. Individual actual mass currently equals definition base mass. An owner-local deterministic allocator issues positive IDs, including Long.MAX_VALUE once, then fails; global uniqueness requires future integration. The allocator is not connected to a session. No conversion between stacks and individuals is implemented: a future unused filter could become an individual upon use, with no automatic reverse merge.

Stack construction and merge reject unrepresentable physical totals. IDs supplied to instance constructors are the caller's responsibility; distinct allocators can issue the same IDs. Registry and component map iteration order is unspecified; order-dependent future consumers must sort explicitly. The current component types are closed and adding a new component requires extending the model; adding item definitions using existing components does not.

Bulk material is separate: `CollectedMaterialStore` and ore fractions remain unchanged. The M4 `MaterialSample`, `SubstanceRegistry`, `SubstanceProperties` and `MassAccounting` represent substances and cell-derived mass, not manufactured item dimensions. Their exact milligram convention and immutable-registry approach are reused, but the historical resource `ItemStack`, `ItemType` and `InventoryRules` describe different material/sample contracts and remain unchanged. Item mass is not inferred from density. No changes were made to historical rigid bodies.

## Future only

M6.4c Unified Inventory will combine separate bulk and item sections under shared mass/volume budgets; item slots apply only to ordinary items. M6.4d adds Inventory UI, followed by M6.5 UI/UX Foundation and M7 Player & Tools. Content (gas, fuel, water) contributes mass; the container's external volume differs from content volume, and consumption may change mass without changing external volume. Installed components remain individual items with identity and state; their mass contributes to the assembly, whose external volume need not be additive.

Each individual must have exactly one logical owner: inventory, equipment, container, another item, world or installed equipment. Transfers must be atomic and preserve identity. Containers distinguish own mass, external volume and internal capacity; nesting must be bounded and forbid cycles, self-containment, double counting and artificial capacity increases. Future equipment includes clothing, protective uniforms, helmets, backpacks, respirators and filters, cylinders, breathing apparatus, headlamps and other protective equipment. Worn items count toward character load but not backpack internal volume. DUMP is bulk-only; dropping, placing, equipping and using ordinary items are separate operations. None of these systems is implemented here.

### Requirements for M6.4c

- `ItemInstance` identity is determined by `instanceId`, not Java object reference equality.
- Preserve and restore allocator state, including exhaustion, as part of the future integration.
- Serialize registry entries and state components in a deterministic order.
- Enforce session-wide ID uniqueness and exactly one logical owner per individual item.
- The closed set of component types remains an acceptable architectural limitation.

These requirements are not implemented in M6.4b.

## Verification mapping

`ItemFoundationTest` exercises A–M: IDs, definitions, registry, stack construction and split/merge, instances and allocation, durability, charge, composition, immutability, exact arithmetic and 10,000-item correctness. Existing suite covers N, including M6.4a, COLLECT/DUMP, ore, MSIM v6, cellular, fixed-block and historical M4 contracts. Scaling is a correctness test, not a benchmark. GUI acceptance is not applicable; no runtime, GUI, physics or save integration is introduced.

## Acceptance

M6.4b was accepted after independent static review of published implementation `89b024b8ac787d053f8ec34596830cdb83595f6a`; no blocking defects were found and no functional fixes were required. Manual GUI acceptance and a benchmark were not required for this headless, runtime-independent milestone.
