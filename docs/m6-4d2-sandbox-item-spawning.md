# M6.4d.2 — Sandbox Item Spawning

Baseline: `cd232ac4ace2ca639e045fd7bfa4c3d503bbe8ce`. Item Catalog is a sandbox tool, not a future gameplay acquisition mechanism. K or the toolbar opens/closes it; X and Escape close it. I switches between Inventory and Catalog without resuming physics. Opening ends world interactions and applies the command barrier, preserving the previous pause state. The selected world mode is unchanged.

The registry supplies definitions, and the owner-thread session operation delegates stack distribution and physical budgets to Inventory. Requests are limited to 1–1000. Individual items receive the definition's initial state and IDs from the session allocator only after capacity preflight; the structured result records accepted and rejected quantities and the limiting reason. Bulk and items share mass and volume but not item slots; the DUMP palette remains bulk-only. No per-tick catalog traversal is introduced. MSIM remains v7 and persists inventory and allocator, not catalog UI state.

Compared with the reference, the implementation uses a scrollable two-column list and details panel, simpler vector icons and text feedback; it does not include category filters or decorative progress bars. The list is registry-driven. Item effects, equipment and item manipulation remain out of scope.

## Verification

Headless focused tests: `gradlew.bat test --tests miningsim.block.ItemSpawnTest --tests miningsim.SandboxInputTest --tests miningsim.ItemCatalogPanelTest` passed on Corretto 25.0.5. `gradlew.bat test build` passed. No GUI or benchmark was run. Manual acceptance remains pending.

## User manual checklist (primarily 8×8)

1. Open and close with K, X and Escape; check focus and pause restoration.
2. Check appearance, readability, resizing and access to all controls.
3. Check all six items, icons, selection and details.
4. Add multiple individual instances and inspect durability and charge.
5. Add 25 Steel Plate and 23 Wooden Beam; repeat additions and inspect stack merging.
6. Open Inventory: check item slots, quantities, details, occupied-slot navigation, pages and stable indices.
7. Check total mass, volume and occupied slots; combine items with bulk material.
8. Verify DUMP excludes items, then save and load MSIM v7.
9. Verify blocked world input and regression of EDIT, MINING, COLLECT and DUMP.
