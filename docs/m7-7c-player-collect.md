# M7.7c — Player Collect

In PLAYER, Mining (F2/M) and Collect (F5/G) are temporary actions, not equipped tools. Mining is selected on entry; the previous sandbox action is restored on exit. EDIT and DUMP remain unavailable. A cancelled hold requires release and a new press. Pause, focus loss, overlays, mode changes and incapacitation cancel it.

Collect uses the radius-three cell disk ordered by squared distance, y, then x, and at most four successful transfers per physical tick. Candidates are snapshotted at the collection stage after block motion and mining, before cellular simulation and player update. A granular cell is exposed only when the cell immediately above is AIR or WATER; the outside of the top world boundary is blocked. A newly exposed lower layer waits for the next physical tick. Each candidate is checked again on the owner thread before transfer.

The target point is the centre of its upper edge. The standing or crouching interaction origin, inclusive 15-cell Euclidean reach, AIR/WATER transparency, grid-line and exact-corner traversal rules are those of [M7.7a](m7-7a-reach-accessibility.md). Each candidate has its own check; the cursor diagnostic is only a preview. Collection uses the atomic single-cell operation and the player inventory's shared 50 kg/40 L limits, preserving material and exact GRIT ore fractions. Sandbox inventory and its unrestricted collection rules are separate. At a capacity limit, the HUD identifies mass or volume; holding retries at most 29 candidates per tick without accumulating work or emitting messages. World material remains on refusal.

The preview outlines exposed candidates green when reachable, orange when out of reach, and red when blocked; its aggregate label is not an authorization. Material and ore captured in the candidate snapshot are rechecked before collection. If both capacity limits prevent a transfer, the existing inventory contract reports mass first.

MSIM v8 and the refusal to save a player are unchanged. Dump, item transfers, equipment and tool wear are not implemented. Rendering never grants permission or advances physics. GUI acceptance is performed by the user; no GUI was launched by the agent.

## Verification

On Windows, with Corretto 25.0.5 configured in the process as in `AGENTS.md`, the following commands passed:

```powershell
.\gradlew.bat test --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.CollectionControllerTest --tests miningsim.block.MaterialCollectionTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.PlayerMiningTest --tests miningsim.player.BlockAccessibilityTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.FixedSessionIOTest
.\gradlew.bat test build
```

The headless tests exercise both block sizes, action changes and interruptions, exposed layers, reach, LOS, capacity and exact ore fractions, replay, and existing sandbox, mining and persistence paths. No benchmark was run. Manual GUI acceptance is pending.
