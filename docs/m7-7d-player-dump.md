# M7.7d — Player Dump

**Accepted by the user.** All 12 manual cases passed for the original 12-tick implementation. The user subsequently checked the reduction of PLAYER Collect and Dump to 6 ticks, said it felt better and accepted it; no separate case count or block-size breakdown was reported. In PLAYER, F6 or Dump selects the temporary action. Choose a nonempty personal bulk stack explicitly and hold the left mouse button. One cell is transferred after 6 consecutive physical ticks (0.1 s at 60 TPS). Selection clears on exhaustion; no other stack is chosen automatically. Sandbox inventory remains separate; SANDBOX retains its radius-three, four-cell-per-tick action.

The target is the cell centre. The standing/crouching origin and inclusive 15-cell reach, AIR/WATER transparency and corner/grid-line traversal are those of [M7.7a](m7-7a-reach-accessibility.md). The target itself must be AIR and have no fixed-block owner; positive intersection with the current player AABB is forbidden, but touching is allowed. No support is required. Conditions are checked on the owner thread; a preview is not permission. Interruption requires release and a new press.

The existing atomic `MaterialDump` transfers one SAND, SOIL, GRAVEL or rock GRIT cell with its exact ore fraction from the player inventory. Commands, blocks, mining, collection and dump precede cellular simulation and player update; a dumped cell may fall in the same tick. Items, equipment and player persistence are outside scope.

## Verification

On Windows with the process-local Corretto 25.0.5 environment from `AGENTS.md`:

```powershell
.\gradlew.bat test --tests miningsim.PlayerDumpInputTest --tests miningsim.block.PlayerDumpTest --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.MaterialDumpTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.block.PlayerMiningTest --tests miningsim.player.BlockAccessibilityTest --tests miningsim.block.PlayerInventoryTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.FixedSessionIOTest
.\gradlew.bat test build
```

Both passed. The first 120-second full-build attempt timed out; the subsequent full run completed with a longer timeout. No benchmark or GUI was run. The user performs manual acceptance for 4×4 and 8×8.

For the subsequent 6-tick rate adjustment, these commands also passed with the same JDK; no GUI or benchmark was run:

```powershell
.\gradlew.bat test --tests miningsim.PlayerDumpInputTest --tests miningsim.block.PlayerDumpTest --tests miningsim.PlayerCollectInputTest --tests miningsim.block.PlayerCollectionTest --tests miningsim.block.MaterialDumpTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest
.\gradlew.bat test build
```
