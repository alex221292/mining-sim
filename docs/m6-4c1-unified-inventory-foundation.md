# M6.4c.1 — Unified Inventory Foundation

`miningsim.block.Inventory` is an isolated headless, single-owner-thread mutable inventory. It privately owns a `CollectedMaterialStore` and sparse ordered item slots. A fixed `InventoryCapacity` is either explicitly unlimited or limited by nonnegative mass (mg), volume (mm³), and occupied item slots. Unlimited still has the representational `long` limits. No slot array is preallocated. `InventoryUsage` is a compact constant-time view; unlimited remaining budgets are absent, not negative sentinels. Both sections share physical budgets; bulk consumes no item slots. A cell is 1,000,000 mm³, and mass uses the unchanged M6.4a density, independent of ore.

Batch insertion accepts the maximum integer quantity permitted by physical and slot budgets and reports accepted, remainder and limiting reason. Insertion checks registry definition equality, not just ID. Compatible stacks are filled in ascending slot order and free indices are reused in ascending order. Individual instances are indivisible and duplicate instance IDs are rejected. Removal targets an index; other indices do not move. Bulk extraction selects the existing store's deterministic hash-first fraction order, or an explicitly specified exact fraction. Bulk fractions and component totals remain exact; no averaging is used for storage. Predictable validation and aggregate overflow checks precede mutation; rejected requests leave content unchanged. Aggregate overflow within the existing bulk store rejects the batch rather than accepting a smaller arithmetic prefix. A partial physical or slot acceptance is explicit.

Snapshots copy the bulk fractions and ordered occupied slots and carry capacity and usage. Definitions, compositions and item state are immutable. Instance value equality includes ID, definition and state; ID uniqueness within one inventory is checked separately by ID alone. The mutable inventory is not thread-safe; its owner must serialize reads and mutations. Cross-inventory ownership and global IDs are not enforced. Runtime COLLECT/DUMP, world behavior and MSIM remain unchanged. No gameplay limits, UI, equipment, nested containers, or serialization are provided.

## Acceptance and known limitations

M6.4c.1 is accepted following independent static review of published implementation `a002bfa899b0ebc7b547803837f6dd7de5110b35`, which found no blocking defects. No functional fixes were required before integration. Manual GUI acceptance is not applicable to this headless milestone. The independent review was static; no test rerun by the reviewer is claimed.

Free item slots are found by linear search, and duplicate instance IDs are checked by a linear scan. Physical and slot limits allow partial acceptance; aggregate overflow in `CollectedMaterialStore` rejects the entire batch. The exploratory microbenchmark below does not establish that the whole engine has no performance regression.

## Requirements for M6.4c.2 (future work)

- Restore exact item slot indices, including gaps; do not restore saved layouts using ordinary automatic stack filling.
- Expose a compact bulk-material summary through `Inventory` without copying all ore fractions.
- Transfer matter atomically between World and Inventory, and prevent capacity bypass through direct access to a mutable `CollectedMaterialStore`.
- Preserve exact ore fractions and deterministic unloading order.
- Enforce session-wide item identifier uniqueness and ownership, and save and restore allocator state.
- Verify persistence of the inventory capacity configuration.

These requirements are not implemented by M6.4c.1.

## Verification

`gradlew.bat test --tests miningsim.block.InventoryTest` covers empty/limited/unlimited usage, shared budgets in both orders, slots, exact fractions, supported materials, stacks, instances, duplicate IDs, removals, stable indices, refused operations, snapshots, replay, boundaries, and scale including 50,000 cells and 10,000 compositions. `gradlew.bat test build` passed, including existing regression tests. GUI acceptance is not applicable and no GUI was launched.

Exploratory `gradlew.bat inventoryBenchmark`, Windows, Ryzen 9 5900X, Corretto 25.0.5, Gradle 9.2.1, one process, one run, no world: 50,000 stone-grit cells, 20,000 warmup and 100,000 measured iterations per operation/scenario. One fraction: usage 26.8 ns/op, usage + add one cell + remove that exact fraction 436.9 ns/cycle. 10,000 fractions: 20.2 ns/op and 1301.2 ns/cycle respectively. The fraction tree is logarithmic, while usage avoids fraction traversal. These noisy microbenchmarks are not a full-engine comparison or a performance guarantee; JVM optimization, ordering, allocations and measurement overhead affect results.

## Next stages

M6.4c.2 Runtime Integration & Persistence; M6.4c.3 Capacity Profiles & Minimal HUD; M6.4d Inventory UI; M6.5 UI/UX Foundation including main menu and settings. Future stages with visible UI changes should include a visual reference alongside their specification. Equipment, including tools, uniforms, respirators, cylinders and headlamps, remains future work.
