# M6.4c.3 — Inventory UI

The Inventory button and I toggle a read-only overlay for fixed-block sessions. Escape or X closes it. Opening terminates held world input, applies the pre-existing command barrier on the fixed-world owner, pauses without advancing physics, and captures one compact immutable view. Closing restores the previous pause state and viewport focus. The current mode and tool selections are retained. The overlay blocks world input and camera scrolling; ordinary item movement and dumping are not available here. Legacy reference sessions have no Inventory and the button is disabled.

Inventory remains authoritative. The view copies occupied indexed item slots and aggregate material summaries, not ore fractions. Shared mass and volume include items and bulk; unlimited capacities do not have a fill percentage. Material order follows the existing deterministic summary. Concentrations are averages and theoretical ore mass is not guaranteed processing yield. The visual slot grid is paged in blocks of 60; Go to slot and the occupied-slot list allow sparse indices to be reached without allocating a component per possible slot. Unlimited placeholders are visual only.

The dark Swing panel is a scrollable vertical layout rather than the reference's wide multi-column composition; icons and materials are schematic. No production item catalogue or equipment controls are provided. Future equipment may include uniforms, protective and specialist mining equipment such as respirators, oxygen cylinders and headlamps; none is implemented here. MSIM v7 is unchanged.

## Verification

Headless tests cover the compact summary with 50,000 cells and 10,000 ore fractions, sparse slots, seven materials, optional item state, shared budgets, pause restoration and input barriers. Existing persistence tests cover MSIM v7. Run `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.InventoryTest` and `gradlew.bat test build` with JDK 25. GUI acceptance is performed by the user, not the agent.

## Manual acceptance checklist

On 8×8: check appearance and legibility; open/close via button, I, Escape and X; empty inventory; all seven bulk materials; multi-component ore and theoretical mass; totals; selection and Details; pause restoration; no world interaction through the overlay; resize and scrolling; keyboard focus; reopening after collection and dumping; save/load then view Inventory. On 4×4 briefly check opening, a collected material and restored game controls. Ordinary items unavailable in sandbox are tested headlessly; no debug item grant is provided.
