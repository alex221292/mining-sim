# M8b.2 — Player actions by active item

Status: accepted by the user. The user reported **5/5 PASS** for the abbreviated manual acceptance scope, which specified main checks on 4×4 and representative checks on 8×8. No backend breakdown was supplied. This supersedes the transitional PLAYER controls in M8b.1 and the historical PLAYER selection instructions in M7.7c/d. SANDBOX retains its controls and shortcuts.

In PLAYER the toolbar's active-item button opens the personal inventory. It displays the current unique equipped item or Empty. Equip and Unequip still operate on that inventory instance; nothing is drawn in the player's hands. The active iron pickaxe selects mining and its preview, the iron shovel selects collection and its preview; other or empty slots select no tool action. F2/M, F5/G and F6 do not select PLAYER modes. Switching to SANDBOX preserves the equipped item but restores sandbox interaction selection.

Select a nonempty bulk material in Player Inventory and press Dump in Details. The inventory closes, restoring the pause state from before opening. The selected material takes priority over the equipped item; the item remains equipped. The world displays `Dump: material | Esc: cancel`. Esc first closes an open inventory; otherwise it cancels active PLAYER dumping; otherwise the pre-existing spawn cancellation applies. Exhaustion or an invalid player, inventory or material ends the selection without selecting another material. Pause, focus loss, opening inventory, mode change and session replacement cancel dumping. Cancellation stops a held action and a release and new press are necessary; mining progress remains intact.

If Dump was selected while already paused, resuming does not cancel that new selection; no dumping occurs until the game is resumed and the player presses again.

Selection is validated against the current personal inventory on the session owner, and the existing per-tick dump checks and atomic transfer remain authoritative. Speeds, 15-cell reach, geometry, material and exact ore fractions, capacity, starter tools and MSIM v10 are unchanged; no wear is introduced. Rendering and previews do not authorize actions or advance simulation. The toolbar scrolls horizontally in narrow windows. Java2D and GPU presentation share the Swing controls; manual acceptance did not identify which backends were checked.

## Verification

Headless focused tests cover equipment and material selection, interruption, both block sizes, existing dump geometry and ore conservation, capacity and sandbox input. On Windows with process-local Corretto 25.0.5, the following commands passed:

```powershell
.\gradlew.bat test --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.PlayerDumpInputTest --tests miningsim.block.PlayerActiveActionTest --tests miningsim.block.PlayerDumpTest --tests miningsim.InventoryPanelTest --tests miningsim.block.StarterToolUseTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.PlayerMiningTest --tests miningsim.SandboxInputTest
.\gradlew.bat test --tests miningsim.PlayerDumpInputTest --tests miningsim.PlayerPersistenceIntegrationTest --tests miningsim.block.PlayerActiveActionTest --tests miningsim.GpuBridgeTest --tests miningsim.NativeGpuWorldTest --tests miningsim.PlayerToolbarStabilizationTest
.\gradlew.bat test build compileGpuBridgeJava
```

Earlier full runs exposed tests expecting the superseded PLAYER modes and `PEN` label; those assertions were updated to the new contract, retaining the underlying conservation and camera checks. No GUI or benchmark was run by the agent.
