# M7.8 — Player Persistence & Integration

Status: **accepted by the user**. The user reported all 14 proposed manual cases passed: 12 for 4×4 and 2 for 8×8. MSIM v9 extends the fixed-block v8 payload and keeps the v1–v8 readers. Old files have no player and load in SANDBOX. All successful desktop loads start paused; PLAYER follows the restored player and selects Mining. Ctrl+S saves, Ctrl+O loads. User confirmation remains required when replacing a session containing persistent inventory.

## Format and ownership

All fields are big-endian and CRC32 still covers the payload. Following the v8 geology profile, v9 appends a byte game mode (0 SANDBOX, 1 PLAYER), a byte player presence (0/1), and, if present: doubles feet-centre x/y in cells; bytes facing (LEFT/RIGHT), posture (STANDING/CROUCHING); doubles velocity x/y in cells per second; bytes lifecycle (ACTIVE/BURIED) and locomotion (NORMAL/SWIMMING); then player inventory. Enum values use the stated order from zero. The inventory stores capacity profile byte, int64 mass and volume, int32 slots; bulk stack and exact ore fractions in the same representation as v8; then indexed item slots with the same stack/instance state encoding as v8. The single allocator checkpoint in the v8 section applies to both inventories. Both use the same registry, with unique individual IDs across the session.

The world, block ownership and IDs, rock and ore, GRIT and its exact ore, geology profile, sandbox inventory and allocator are retained. The player collider must fit the world using its actual posture; material overlap is permitted. Position, facing, posture, velocity, lifecycle and swimming hysteresis mode are restored directly. Grounded, overlap, burial fraction and immersion are calculated without advancing physics. BURIED is not recalculated until the next physical tick. Saving CRUSHED fails before file publication; loading CRUSHED is invalid. No death, grave or respawn is introduced.

Readers validate the version, bounds, CRC, ownership, enum values, finite values, capacities, item states, registry, allocator and instance uniqueness before publishing. Player inventory capacity must equal the current `FixedBlockSession.PLAYER_CAPACITY` (50 kg, 40 L, 20 slots); other otherwise-valid capacity profiles remain supported for sandbox inventory. Path writes use atomic replacement; failed reads do not replace the current session. Historical formats remain best effort under the Pre-Alpha policy.

Camera position, selected action, held input, active mining/collection/dump, hold counters, overlays, RNG and controller transient state are not persisted. The loaded session requires fresh input. This is not a bit-exact replay or a guarantee of exact continuation. Save and load do not themselves advance physical ticks.

## Verification and acceptance

On Windows with the process-local Corretto 25.0.5 environment from `AGENTS.md`, the following commands passed:

```powershell
.\gradlew.bat test --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerFoundationTest --tests miningsim.BurialTest --tests miningsim.ProceduralPlayerSpawnTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.RockIdentityTest --tests miningsim.block.OreContentTest --tests miningsim.block.PhysicalExtractionTest --tests miningsim.generation.WorldBackgroundTest
.\gradlew.bat test --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerToolbarStabilizationTest --tests miningsim.SandboxInputTest --tests miningsim.PlayerMiningInputTest --tests miningsim.PlayerCollectInputTest --tests miningsim.PlayerDumpInputTest --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.generation.WorldBackgroundTest
.\gradlew.bat test --tests miningsim.PlayerPersistenceIntegrationTest --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.PlayerToolbarStabilizationTest
.\gradlew.bat test build
```

The first full run failed on eight historical fixture/expectation changes; these were corrected and the final full run passed. GUI was not launched by the agent. The user subsequently reported all 14 proposed manual checks passed, covering the primary 4×4 cases and representative 8×8 cases; no individual remarks were reported.

After the review correction enforcing player capacity, the following commands passed with the same JDK; no GUI was run:

```powershell
.\gradlew.bat test --tests miningsim.block.PlayerPersistenceV9Test --tests miningsim.block.InventoryPersistenceV7Test --tests miningsim.block.PlayerInventoryTest --tests miningsim.PlayerPersistenceIntegrationTest
.\gradlew.bat test build
```
