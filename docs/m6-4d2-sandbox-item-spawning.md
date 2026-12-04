# M6.4d.2 — Sandbox Item Spawning

## Final acceptance

M6.4d.2, M6.4d.2a and M6.4d.2b are **accepted** at feature implementation HEAD `09d8ef90c37b2d9ec23f6001d16d2a34184fe2d2`: user results were **18/18**, **9/9** and **12/12**, totaling **39 PASS, 0 FAIL, 0 NOT TESTED**. The previously reported inventory navigation defect is fixed. The user verified paging, Previous/Next, Go to slot, Enter, Occupied slots, page changes, automatic scrolling and preserved selection. This completes the occupied-slot manual check deferred from M6.4c.3a.

The user reports external static review of key components with no blocking defects; the available summary does not identify individual files or claim a full-repository review. A possible navigation optimization for very large inventories is deferred. Item Catalog is sandbox-only, not a gameplay acquisition mechanism; equipment, item effects and item manipulation remain unimplemented. MSIM v7 is unchanged.

For acceptance integration, `gradlew.bat test build` succeeded on Corretto 25.0.5 with all seven actionable tasks UP-TO-DATE; tests were not re-executed by that invocation. No GUI or benchmark was run by the agent.

Baseline: `cd232ac4ace2ca639e045fd7bfa4c3d503bbe8ce`. Item Catalog is a sandbox tool, not a future gameplay acquisition mechanism. K or the toolbar opens/closes it; X and Escape close it. I switches between Inventory and Catalog without resuming physics. Opening ends world interactions and applies the command barrier, preserving the previous pause state. The selected world mode is unchanged.

The registry supplies definitions, and the owner-thread session operation delegates stack distribution and physical budgets to Inventory. Requests are limited to 1–1000. Individual items receive the definition's initial state and IDs from the session allocator only after capacity preflight; the structured result records accepted and rejected quantities and the limiting reason. Bulk and items share mass and volume but not item slots; the DUMP palette remains bulk-only. No per-tick catalog traversal is introduced. MSIM remains v7 and persists inventory and allocator, not catalog UI state.

Compared with the reference, the implementation uses a scrollable two-column list and details panel, simpler vector icons and text feedback; it does not include category filters or decorative progress bars. The list is registry-driven. Item effects, equipment and item manipulation remain out of scope.

## Verification

Headless focused tests: `gradlew.bat test --tests miningsim.block.ItemSpawnTest --tests miningsim.SandboxInputTest --tests miningsim.ItemCatalogPanelTest` passed on Corretto 25.0.5. `gradlew.bat test build` passed. User functional acceptance passed **18/18**. The user identified stretched Quantity, placeholder inventory icons, millijoule charge and technical category names as visual defects.

## M6.4d.2a — Item UI Polish

Quantity is compact and dark; Inventory slots and details reuse the catalog's vector `ItemIcon`, with neutral fallback for unrecognized IDs. Category labels are shared presentation text. Charge is shown as percent and Wh, durability and charge include visual bars; conversion rounds display values only. Neither the domain model nor MSIM v7 changed. The two-column catalog remains scrollable and uses simpler vector art than the reference; category filters are not implemented. No GUI or benchmark was run by the agent. User visual acceptance passed **9/9**; the user noted navigation buttons had no noticeable response.

Focused headless verification on Corretto 25.0.5: `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.ItemCatalogPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.InventoryTest --tests miningsim.block.InventoryPersistenceV7Test` passed. The full `gradlew.bat test build` passed.

### Final visual checklist (8×8)

1. Compact Quantity, readable field and reachable Add button.
2. Six distinct item icons in Inventory, readable slot indices and stack counts.
3. Selected item icon and details, readable categories.
4. Headlamp charge in percent and Wh; charge and durability bars.
5. Resize both overlays, check scrolling and capacity summary.
6. Briefly check adding items, overlay switching and save/load.

## M6.4d.2b — Inventory Navigation Polish

Pages contain 60 slots; Previous and Next are disabled at their boundaries and the page and slot range are displayed. Go to slot and Enter select the requested occupied or empty slot, show its details and scroll it into view. Occupied slots uses the same selection and scroll path. Invalid indices produce an inline message without changing selection. Previous/Next preserve selection and details when changing pages. Unlimited inventories retain the existing visible range rule. Inventory data and MSIM v7 are unchanged. User manual acceptance passed 12/12.

Headless verification on Corretto 25.0.5: `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.ItemCatalogPanelTest --tests miningsim.SandboxInputTest` and `gradlew.bat test build` passed. No GUI or benchmark was run by the agent; the user subsequently verified visual scrolling.

### Manual acceptance checklist (8×8)

1. Check disabled Previous/Next on first and last pages and the page/range label.
2. Navigate multiple pages; check that the start of the grid becomes visible.
3. Use Go and Enter for occupied and empty slots, on the same and another page; check selection, scrolling and details.
4. Check invalid input and repeated Occupied slots selection.
5. Resize to a narrow window; check scrolling and return to a previously selected slot.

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
