# M7.6b — Personal Inventory UI & Catalog Target

Implemented; user manual acceptance pending. I and Inventory open the read-only Sandbox Inventory in SANDBOX and Player Inventory in PLAYER. Escape and X close the overlay. Player capacity is 50 kg, 40 L and 20 item slots; sandbox remains unlimited. Item details and bulk summaries use the existing inventory view. No item manipulation is provided.

K opens the technical catalog only in SANDBOX. Its target defaults to Sandbox; Player is offered when a player exists. I and K switch sandbox overlays without resuming physics. Opening ends interaction, clears input and applies the owner-thread command barrier without a physical tick; closing restores the previous pause state and viewport focus. Mode changes are blocked while an overlay is open.

The catalog delegates insertion to the session owner and shares the session ID allocator. Player insertion observes all inventory budgets and reports partial or rejected requests. The captured session and player inventory identity are rechecked on the owner thread; a stale target is rejected without consuming IDs or redirecting items. Player deletion and session replacement retain M7.6a confirmation and revalidation rules. MSIM v7 and player persistence are unchanged. Transfers, use, equipment, player mining and bulk filling are outside scope.

## Verification

On Corretto 25.0.5, `gradlew.bat test --tests miningsim.InventoryPanelTest --tests miningsim.ItemCatalogPanelTest --tests miningsim.SandboxInputTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.ItemSpawnTest --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.PlayerToolbarStabilizationTest` passed. The first full `gradlew.bat test build` failed in `PlayerSessionMovementTest` because it assumed PLAYER inventory could not open; the test was updated for the changed contract. `gradlew.bat test --tests miningsim.PlayerSessionMovementTest --tests miningsim.SandboxInputTest --tests miningsim.block.PlayerInventoryTest` and the subsequent full `gradlew.bat test build` passed. GUI acceptance is performed by the user; no GUI or benchmark was run by the agent.
