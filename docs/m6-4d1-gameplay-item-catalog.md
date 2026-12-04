# M6.4d.1 — First Gameplay Item Catalog

The immutable `BuiltInItemCatalog` constructs one `ItemRegistry` from the following stable IDs. Mass is in mg and storage volume in mm³; no floating-point accounting is used.

| ID (namespace `miningsim`) | Name | Policy | Mass | Volume | Limit | Initial state |
|---|---|---|---:|---:|---:|---|
| iron_pickaxe | Iron Pickaxe | individual, tool | 2500000 | 3000000 | 1 | durability 1000/1000 |
| iron_shovel | Iron Shovel | individual, tool | 1800000 | 4000000 | 1 | durability 1000/1000 |
| wooden_beam | Wooden Beam | stack, placeable | 6000000 | 10000000 | 10 | none |
| steel_plate | Steel Plate | stack, placeable | 3925000 | 500000 | 20 | none |
| headlamp | Headlamp | individual, specialized equipment | 150000 | 300000 | 1 | charge 36000000/36000000 mJ |
| respirator | Respirator | individual, equipment | 350000 | 800000 | 1 | none |

The beam is 100×10×10 cm, 600 kg/m³, 10 L and 6 kg; the plate is 50×20×0.5 cm, 7850 kg/m³, 0.5 L and 3.925 kg. Tool and equipment volumes are storage approximations. The world cell remains 10×10×10 cm (1 L); items need not align to cells. The pickaxe and shovel are intended for mining and granular collection respectively; construction materials have no construction behavior yet. The lamp stores 10 Wh; a future 2 W power figure does not imply implemented consumption.

Standard fixed sessions, generation, world replacements and diagnostic scenes use the catalog through the default session constructor; default MSIM loading uses the same registry. Explicit registry/inventory injection remains available. Inventories start empty and instance IDs are issued by the session allocator. MSIM v7 stores IDs and state, not the catalog; unknown IDs and malformed records remain rejected. Items share inventory budgets but not bulk storage or DUMP. No per-tick catalog work was added.

Future Equipment may include headwear and helmets, face and respiratory protection, clothing, gloves, leg protection, footwear, wearable lights, backpacks, oxygen cylinders, breathing gear, tools and specialized equipment. A helmet, headlamp and respirator may coexist; backpacks and cylinders need separate compatibility rules. No universal head/back slot or final slot set is prescribed. Equipment, light, breathing, protection, wear, spawning and item interaction are not implemented. Next stages: M6.4d.2 Sandbox Item Spawning and M6.4d.3 Inventory Item Interaction.

## Verification

`gradlew.bat test --tests miningsim.block.BuiltInItemCatalogTest` and `gradlew.bat test build` passed headlessly on Corretto 25.0.5. The latter executed `test`; six other actionable tasks were UP-TO-DATE. The catalog test covers IDs, exact physical values, state, stack split/merge, shared budgets and bulk separation, and a v7 round-trip with all six definitions, independent instances, sparse slots and multi-ore bulk through default loading. Existing ItemFoundationTest, Inventory and InventoryPersistenceV7Test cover the general model, ownership, stacking, corruption and allocator contracts; existing generation and session replacement tests cover lifecycle behavior. Runtime construction paths were also reviewed statically. No GUI or benchmark was run; neither is required for this headless stage.

## Acceptance and next stage

M6.4d.1 is accepted. Independent static review of implementation commit `95f17385a251faf8a3a2b010f40303e833782b84` found no blocking defects. Manual GUI acceptance and a benchmark are not required. The next stage is **M6.4d.2 — Sandbox Item Spawning**; its implementation is not part of M6.4d.1.
