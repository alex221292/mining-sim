# M6.4c.3 — Inventory UI

**Later acceptance update:** the occupied-item navigation check deferred at M6.4c.3a was completed successfully in user acceptance of M6.4d.2b (12/12). The historical M6.4c.3a result below remains unchanged.

The Inventory button and I toggle a read-only overlay for fixed-block sessions. Escape or X closes it. Opening terminates held world input, applies the pre-existing command barrier on the fixed-world owner, pauses without advancing physics, and captures one compact immutable view. Closing restores the previous pause state and viewport focus. The current mode and tool selections are retained. The overlay blocks world input and camera scrolling; ordinary item movement and dumping are not available here. Legacy reference sessions have no Inventory and the button is disabled.

Inventory remains authoritative. The view copies occupied indexed item slots and aggregate material summaries, not ore fractions. Shared mass and volume include items and bulk; unlimited capacities do not have a fill percentage. Material order follows the existing deterministic summary. Concentrations are averages and theoretical ore mass is not guaranteed processing yield. The visual slot grid is paged in blocks of 60; Go to slot and the occupied-slot list allow sparse indices to be reached without allocating a component per possible slot. Unlimited placeholders are visual only.

M6.4c.3 passed user functional acceptance. M6.4c.3a uses a horizontal capacity summary, two columns on wide viewports and a vertical fallback on narrow viewports. The left column contains fixed-size paged slots; the right contains bulk materials and Details. This differs from the reference illustration's bulk list below the slots, following the explicit requested column arrangement. Icons and materials remain schematic. Theoretical ore mass uses display rounding and appropriate units without changing aggregates. No production item catalogue or equipment controls are provided. Future equipment may include uniforms, protective and specialist mining equipment such as respirators, oxygen cylinders and headlamps; none is implemented here. MSIM v7 is unchanged.

User acceptance of M6.4c.3a: **9 PASS, 1 NOT TESTED, 0 FAIL**. Occupied-item navigation remains covered headlessly; manual verification is deferred until ordinary items are obtainable. User screenshots of wide and narrow windows visually confirmed the final layout correction: the capacity summary is fully visible, long lines wrap and horizontal overflow is eliminated. Dynamic column-count reflow when narrowing further is covered by automated tests, not by the static screenshots. The independent static review of final implementation `99687870311384317d70abdd060d642016ed3f57` found no blocking defects.

## Accepted limitations

Inventory UI remains read-only. There is no production item catalogue; equipment and item operations are not implemented. Icons and styling are preliminary. Occupied-slot indexing and the navigation list may require optimization for large item inventories. MSIM v7 is unchanged.

## Verification

Headless tests cover the compact summary with 50,000 cells and 10,000 ore fractions, sparse slots, seven materials, optional item state, shared budgets, pause restoration and input barriers. Existing persistence tests cover MSIM v7. Run `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.InventoryTest` and `gradlew.bat test build` with JDK 25. GUI acceptance is performed by the user, not the agent.

For M6.4c.3a, both commands passed. The focused panel tests check wide/narrow layout constraints, fixed slot dimensions, empty and populated views, sparse indices and theoretical mass units. These headless checks do not replace visual acceptance.

For the final layout correction the focused command and `gradlew.bat test build` passed. Headless layout checks include seven materials with multi-component ore at 1000, 480 and 360 pixel panel widths, wrapped cards and Details, visible capacity values and the absence of a horizontal scrollbar.

## Manual acceptance checklist

On 8×8 the user checked layout, typography, compact slots, bulk list, selection, Details, empty Inventory, resizing and controls. Occupied-slot navigation was not tested manually; the headless test remains in place. The final capacity and wrapping correction was confirmed by user screenshots of wide and narrow windows.
