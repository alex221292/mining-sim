# M8b.1 — Starter tools and tool use: design contract

## Status

Accepted by the user: the user reported all proposed manual cases PASS, without a case-by-case breakdown. The user also accepted the subsequent inventory-capacity warning improvement. M8a is implemented and accepted; its active slot and ownership contract remain in force.

## Starter tools

- Every successful creation of a new player, including procedural spawn, grants one individual iron pickaxe and one individual iron shovel to that player's personal inventory. Both use unique instance IDs and count toward normal inventory mass, volume and slot limits. The active slot remains empty until the player chooses a tool.
- Spawn and both grants are atomic: invalid placement or failure to grant both safely rejects creation without a player, partial items, or committed IDs from that attempt. Existing unique ownership and allocator invariants remain in force.
- The unpublished inventory and a staged allocator checkpoint use the ordinary insertion and capacity checks. `STARTER_TOOLS_UNAVAILABLE` reports missing or unsuitable definitions, capacity exhaustion or insufficient IDs; invalid placement and an existing player have their own results. Procedural generation still publishes its paused world without a player on failure and reports the reason.
- The current empty player inventory has 20 slots, so the two individual starter tools cannot exhaust its slots under the fixed capacity; both slots are nevertheless counted through the ordinary insertion path. Mass and volume include 4.3 kg and 7 L from the built-in tools.
- Loading an existing player, resetting UI or switching modes never grants the items again. Existing saves whose player lacks the items are not automatically supplemented; until normal gameplay acquisition exists, the existing sandbox catalog can supply them.

## PLAYER tool requirements

- Mining fixed rock requires an active pickaxe; collecting granular material requires an active shovel. An empty slot or unsuitable tool cannot begin or continue the corresponding action. Suitability distinguishes purpose, not merely the general `TOOL` category.
- With the appropriate tool, existing mining and collection speeds, reach, geometry, material and ore conservation remain unchanged. No wear is applied in M8b.1; durability is a later M8c decision.
- Changing or unequipping the tool during a held action cancels it. The player must release and press again to resume. Existing accumulated block-mining progress remains as before; failed actions do not delete material.
- The HUD reports “Требуется кирка” / “Требуется лопата” (or corresponding UI-language wording) for a missing or unsuitable tool without a stream of repeated messages. Existing inaccessible-target and inventory-capacity feedback remains available.
- Both English tool-required warnings are displayed as large red text on a dark background at the upper centre of the game viewport, above diagnostics. The warning remains visible while the failed action is held and is drawn after the diagnostic overlay; the user reported all manual cases PASS after this correction.
- Follow-up requested and accepted by the user: PLAYER Collect reports `Inventory mass limit` or `Inventory volume limit` in the same upper warning, without changing capacity rules or consuming the rejected material. The tool-required warning has priority.
- Purpose is determined by the existing `miningsim:iron_pickaxe` and `miningsim:iron_shovel` IDs, not by TOOL alone. While holding an action, a missing tool message takes priority over collection-capacity text; geometric target/obstruction/reach preview remains independent. Once the tool is suitable, the existing target and capacity feedback applies. Preview and HUD never authorize work.
- A successful change of active instance, unequip or removal cancels held mining and collection immediately on the owner thread; a fresh release and press is required. Mining progress is retained and collection progress is reset. Selecting the already active instance is not a change.
- MSIM v10 is unchanged; loading restores the saved inventory without a starter grant. Tools do not wear.
- Existing PLAYER action buttons and modes remain for this transitional slice; the active tool does not automatically switch modes. Dump behaves as before. SANDBOX and its controls and tools remain unchanged.

## User acceptance

The user reported all proposed manual cases PASS; no per-case or block-size breakdown was supplied. The user subsequently accepted the capacity-warning improvement, without a separate case breakdown. No GUI was launched by the agent.

## Test scenario updates

Existing PLAYER mining and collection scenarios equip the corresponding starter tool so their original geometry, timing, interruption and conservation assertions still exercise useful work. Capacity fixtures account for the two tools' mass, volume and slots. Tests that remove a player now provide the existing explicit inventory-deletion consent; persistence fixtures specifically testing old empty inventories restore them rather than invoking new-player spawn.

## Verification

Windows, process-local Corretto 25.0.5 as specified in `AGENTS.md`:

```powershell
.\gradlew.bat test --tests miningsim.block.StarterToolUseTest --tests miningsim.block.ActiveToolTest --tests miningsim.PlayerMiningInputTest --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.PlayerMiningTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.ProceduralPlayerSpawnTest --tests miningsim.block.PlayerPersistenceV9Test
.\gradlew.bat test --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.StarterToolUseTest --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerMiningInputTest
.\gradlew.bat test build compileGpuBridgeJava
```

These commands passed. Earlier focused runs exposed historical empty-inventory and unequipped-action assumptions, which were updated as described above; one initial full run timed out at 120 seconds, and a concurrent focused run encountered locked Gradle test output. The subsequent full runs passed. GUI and benchmarks were not run.

For the warning-visibility acceptance fix, the following focused tests and full build passed with the same JDK; the focused tests check rendered red pixels over diagnostics as well as action state and world immutability:

```powershell
.\gradlew.bat test --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.StarterToolUseTest
.\gradlew.bat test build compileGpuBridgeJava
```

The subsequent capacity-warning follow-up passed the focused command and full build below with the same process-local JDK. The focused tests cover mass and volume messages over diagnostics and rejected-material conservation:

```powershell
.\gradlew.bat test --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.PlayerCollectionTest
.\gradlew.bat test build compileGpuBridgeJava
```

## Later direction, not implemented here

The user intends PLAYER eventually to select the action and cursor through the active item, with the active slot in the action menu rather than separate Mining/Collect/Dump buttons. Dumping would start through inventory and granular-material selection. Exact layout, interaction and transition rules remain open for a later separately approved slice. A future carousel selects for the same single active slot; it is not part of M8b.1.
