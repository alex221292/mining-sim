# M6.2c.2b — Stalled block mining

Status: **accepted by the user**. Previously, a dense spoil pile left visually stationary blocks including `FALLING`, `Support NONE`, `GRANULAR_RADIUS_LIMIT (cached)`, with mining disabled. The user had confirmed M6.2c.2a's open shafts, full target, open layers 1–6, and excavation collapse for both sizes; the closed shaft was not separately checked.

## Rule

Physical state and structural support remain unchanged. An unpinned block is mineable either under the existing supported STATIC rule, or after 30 consecutive executed block ticks without movement, regardless of state or obstruction reason. Collapse-delay ticks do not count; movement resets the saturating counter and prevents mining on that tick. A pinned block is never eligible. The same predicate governs work and atomic final extraction. Existing supported blocks need no extra delay. Removing a block removes its ID and progress; a replacement has a new counter and ID. This is a gameplay clearance rule, not evidence of physical support. The physics solver, budgets, water and granular rules are unchanged.

The counter is transient, reset on MSIM v5 load, and counts simulation ticks only: pause does not advance it, N advances one tick. Existing mining work is ID-keyed and survives movement but, under the existing MSIM contract, temporary mining work is not serialized and starts at zero on load. Block material, ownership and ore remain saved. F3 displays stationary ticks and `ALLOWED_SUPPORTED`, `ALLOWED_STALLED`, `STABILIZING`, `MOVING`, `WAITING_FOR_FALL`, or `PINNED`. A FALLING block with no support can intentionally show `ALLOWED_STALLED`.

F4 extends the existing scenes with a broad sand pile and six blocks at the far right. Cell simulation may alter the pile. The rule does not resolve physical search limits, mixed water/granular displacement, or other physical approximations.

## Verification

On Windows, Corretto 25.0.5+10 and Gradle wrapper 9.2.1, the focused suite `gradlew.bat test --tests miningsim.block.StalledBlockMiningTest --tests miningsim.block.GranularShaftRegressionTest --tests miningsim.block.AtomicGranularDisplacementTest --tests miningsim.block.MiningTest --tests miningsim.MiningInputRegressionTest --tests miningsim.block.WeightedSupportTest --tests miningsim.block.BlockSupportTest` passed, as did `gradlew.bat test build`. Tests cover 4×4 and 8×8 radius-limited piles, upper blocks, all four rocks and ore, conservation and ownership, movement and retained work, pinned/waiting/moving cases, pause/step, deterministic reload, F4 and existing physics regressions. Headless checks do not replace GUI acceptance.

Sequential `gradlew.bat worldGenerationBenchmark`, 800×401 seed 12345, 20 tick warmups and 100 steady ticks, Windows / Ryzen 9 5900X / Corretto 25.0.5+10: mean/p95/max ms for 4×4 **4.206/4.436/5.628**, for 8×8 **2.000/2.045/2.348**. M6.2c.2a's respective single runs were 4.948/8.088/9.210 and 2.060/2.137/2.555 ms. Granular planner work was zero in both measured windows. Single-run JIT/GC/OS variation prevents causal claims or frame-time guarantees; counter updates occur in the existing block pass without new per-block allocations or world searches.

## User manual acceptance

All eight scenarios passed for **both 4×4 and 8×8** (16/16): ordinary mining; mining stalled blocks on a spoil pile; sequential rubble clearance; resumed falling; narrow open shaft; open layers; save/load; and generated-world excavation. The user is fully satisfied with the gameplay. The agent did not run the GUI.

Final M6.2c acceptance also covers atomic displacement, conservation of matter and individual GRIT ore compositions, BRUSH and PEN, brush and block-tool outlines, the one-cell MINING cursor, narrow open shafts, and unsupported-block mining after 30 stationary physical ticks. Accepted Pre-Alpha limitations include air gaps in complex arrangements, stationary blocks remaining FALLING, conservative mixed WATER/granular handling, and discrete game physics rather than a complete mechanical model. Simplicity, predictability, performance and gameplay value take priority over physical realism. The next functional milestone will be agreed separately.
