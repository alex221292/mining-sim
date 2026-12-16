# M7.7c — Player Collect

Historical M7.7c scope below predates Player Dump; current Dump controls are described in [M7.7d](m7-7d-player-dump.md).

**Accepted by the user.** All 12 original manual cases passed; the user subsequently accepted the requested single-cell cursor and 12-tick delay adjustment. No separate case count or block-size breakdown was reported for that adjustment.

In PLAYER, Mining (F2/M) and Collect (F5/G) are temporary actions, not equipped tools. Mining is selected on entry; the previous sandbox action is restored on exit. EDIT and DUMP remain unavailable. A cancelled hold requires release and a new press. Pause, focus loss, overlays, mode changes and incapacitation cancel it.

The initial radius-three implementation passed all 12 user manual cases; the user then accepted a single-cell, 12-tick action. The later M7.7d adjustment reduces the delay to 6 consecutive physical ticks (0.1 s at 60 TPS); the user checked and accepted the adjustment. SANDBOX retains its radius-three disk and four successful cells per tick. The PLAYER target is checked at the collection stage after block motion and mining, before cellular simulation and player update. A granular cell is exposed only when the cell immediately above is AIR or WATER; the outside of the top world boundary is blocked.

The target point is the centre of its upper edge. The standing or crouching interaction origin, inclusive 15-cell Euclidean reach, AIR/WATER transparency, grid-line and exact-corner traversal rules are those of [M7.7a](m7-7a-reach-accessibility.md). Collection uses the atomic single-cell operation and the player inventory's shared 50 kg/40 L limits, preserving material and exact GRIT ore fractions. Sandbox inventory is separate. At a capacity limit, the HUD identifies mass or volume; holding retries once per 6 ticks without emitting messages. World material remains on refusal.

The single-cell preview is green when reachable, orange when out of reach, red when blocked and gray without exposed material; it is not an authorization. Target, material, exact ore and accessibility are rechecked each tick. Changing the target, material or ore, obstruction, release or cancellation resets progress. If both capacity limits prevent a transfer, the existing inventory contract reports mass first.

MSIM v8 and the refusal to save a player are unchanged. Dump, item transfers, equipment and tool wear are not implemented. Rendering never grants permission or advances physics. GUI acceptance is performed by the user; no GUI was launched by the agent.

## Verification

On Windows, with Corretto 25.0.5 configured in the process as in `AGENTS.md`, the following commands passed:

```powershell
.\gradlew.bat test --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.CollectionControllerTest --tests miningsim.block.MaterialCollectionTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.PlayerMiningTest --tests miningsim.player.BlockAccessibilityTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.FixedSessionIOTest
.\gradlew.bat test build
```

The headless tests exercise both block sizes, action changes and interruptions, exposed layers, reach, LOS, capacity and exact ore fractions, replay, and existing sandbox, mining and persistence paths. No benchmark was run. The user accepted both the original M7.7c implementation and the subsequent single-cell delay adjustment.
