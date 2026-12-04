# M6.4c.3 — Inventory UI

The Inventory button and I toggle a read-only overlay for fixed-block sessions. Escape or X closes it. Opening terminates held world input, applies the pre-existing command barrier on the fixed-world owner, pauses without advancing physics, and captures one compact immutable view. Closing restores the previous pause state and viewport focus. The current mode and tool selections are retained. The overlay blocks world input and camera scrolling; ordinary item movement and dumping are not available here. Legacy reference sessions have no Inventory and the button is disabled.

Inventory remains authoritative. The view copies occupied indexed item slots and aggregate material summaries, not ore fractions. Shared mass and volume include items and bulk; unlimited capacities do not have a fill percentage. Material order follows the existing deterministic summary. Concentrations are averages and theoretical ore mass is not guaranteed processing yield. The visual slot grid is paged in blocks of 60; Go to slot and the occupied-slot list allow sparse indices to be reached without allocating a component per possible slot. Unlimited placeholders are visual only.

M6.4c.3 passed user functional acceptance. M6.4c.3a uses a horizontal capacity summary, two columns on wide viewports and a vertical fallback on narrow viewports. The left column contains fixed-size paged slots; the right contains bulk materials and Details. This differs from the reference illustration's bulk list below the slots, following the explicit requested column arrangement. Icons and materials remain schematic. Theoretical ore mass uses display rounding and appropriate units without changing aggregates. No production item catalogue or equipment controls are provided. Future equipment may include uniforms, protective and specialist mining equipment such as respirators, oxygen cylinders and headlamps; none is implemented here. MSIM v7 is unchanged.

## Verification

Headless tests cover the compact summary with 50,000 cells and 10,000 ore fractions, sparse slots, seven materials, optional item state, shared budgets, pause restoration and input barriers. Existing persistence tests cover MSIM v7. Run `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.InventoryTest` and `gradlew.bat test build` with JDK 25. GUI acceptance is performed by the user, not the agent.

For M6.4c.3a, both commands passed. The focused panel tests check wide/narrow layout constraints, fixed slot dimensions, empty and populated views, sparse indices and theoretical mass units. These headless checks do not replace visual acceptance.

## Manual acceptance checklist

Final visual acceptance, on 8×8 only: check (1) layout against reference, (2) typography and values, (3) compact slots, (4) slot navigation, (5) bulk list, (6) selected material, (7) Details and physical units, (8) empty Inventory, (9) resizing and scrolling, and (10) opening, closing, pause and restored control. Ordinary items unavailable in sandbox are tested headlessly. Final visual acceptance has not yet been performed.
