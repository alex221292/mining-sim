# M6.2b — Physical Block Extraction & Grit Conversion

Status: manually accepted by the user with known physics limitations. No corrective M6.2b.1 is required. The agent did not launch the GUI. The historical M6.1/M6.2a description of an intact block at 100% is superseded.

## Contract

M toggles mining; holding the left button targets a supported, unpinned STATIC block. Work accrues only on physical ticks at the existing rates and remains keyed by stable ID when interrupted or switched. Once the threshold is reached, the target's identity and eligibility are checked again. The owner-thread operation verifies the entire square's expected rock and absence of a World change sink before publishing; rejection leaves the cells and registry intact. All required nonempty ore arrays are allocated before cell publication. Fatal JVM errors are not recoverable transaction failures. The world and fixed-block registry are single-owner and no callback is made between cell and registry publication. Successful removal clears work through the existing removal listener, stops the active target and prevents old-ID reuse. Mining progress is session-local and not persisted. No automatic neighboring target is selected.

STONE, GRANITE, LIMESTONE and MARBLE become STONE_GRIT, GRANITE_GRIT, LIMESTONE_GRIT and MARBLE_GRIT respectively. Exactly 16 or 64 cells initially occupy the original 4×4 or 8×8 volume, without displacement or impulse. Each receives the same immutable composition reference and unchanged ppm values; empty composition uses the existing EMPTY representation. This conserves cell volume, substance and per-component sums of ppm over equal-volume cells; it is not a density, mass or compaction model. Cellular motion carries composition and does not mix it.

Each physical tick runs **commands → block support and motion → mining → cellular simulation**. Grit may move in the completion tick; support is analyzed again next tick. Grit is an existing granular obstacle and may itself temporarily support an overhead block. Once support actually disappears, the existing waiting period applies; there is no mining-specific collapse. Pause adds no work; N performs one physical tick. F3 and F9 read current cell/block composition; cracks and progress use the live block ID, so removed blocks have no crack mask or bar. The last crack stage need not be displayed before conversion. F4 adds a paused Physical extraction reference scene for both sizes, with four rocks, compositions, columns, water and granular materials.

In the desktop fixed-block sandbox a dedicated single owner thread executes the tick, including extraction. The EDT queues mining and brush commands and synchronously waits for each tick before rendering, input or save can proceed; it never observes the middle of a transfer. This barrier preserves the existing non-concurrent ownership model but does not make the UI asynchronous: expensive ticks can still delay the EDT. Historical non-fixed scenes retain their existing scheduling.

MSIM remains v5: the existing fixed-block and grit sections persist permanent data. Removed blocks and temporary mining progress are not saved; next block ID remains monotonic. Existing validation and atomic file replacement are unchanged. Historical format migrations are outside this stage.

## Known limitation and next priority

Fixed blocks move by a whole aligned square and treat granular cells as obstacles. A block may stop with an air gap over grit, sand, gravel or soil. The headless regression moves mined grit conservatively into a sparse arrangement, then observes a block stop with a size-minus-one-cell gap; it checks material, composition and ownership. This is existing grid-step behavior, not a change to block/granular physics or water displacement. Separately, placing a whole block by brush inside water is currently rejected; this placement limitation is not corrected here.

**M6.2c — Fixed Block & Granular Material Interaction** is the next priority: eliminate unjustified air gaps and handle SAND, GRAVEL, SOIL and all four GRIT types while preserving cell volume, ore composition, block ID and ownership, the existing support and water contracts, and bounded predictable computational cost. Fixed-grid alignment remains required. No algorithm has been approved and no M6.2c implementation is included.

## Verification and measurement

Headless focused coverage includes exact initial conversion volume and shared composition for all four rocks and both sizes; invalid ID, insufficient work, pinned and mismatched cells; pause, step and new ID; support loss, delay and restoration; deterministic movement through water and ore totals; mixed v5 round-trip; same-tick motion; and the grid-gap scenario. Existing grit tests cover granular obstacles, water exchange, chunk seams, bedrock and composition. The M6.1 tests expecting a ready intact block were updated to expect conversion. The full suite and build are run with `gradlew.bat test build`; focused commands and their results are reported in the completion report. GUI diagnostics remain unverified by the agent.

Exploratory sequential measurements on Windows, AMD Ryzen 9 5900X, Corretto 25.0.5+10, no concurrent build. `gradlew.bat worldGenerationBenchmark`: 800×401, seed 12345; generation warmup 2 / 10 runs, first 120 ticks, steady warmup 20 / 100 ticks. Milliseconds mean/p95/max:

| size | generation | first tick | early ticks | steady ticks |
|---|---|---:|---|---|
| 8 | 17.987/33.738/33.738 | 26.001 | 2.917/6.948/14.285 | 2.039/2.310/3.056 |
| 4 | 22.747/25.663/25.663 | 10.876 | 4.824/7.383/9.152 | 4.111/4.213/4.794 |

`gradlew.bat physicalExtractionBenchmark`: 256×65, seed 12345, 20 warmup and 100 measurements per case. Each fixture is prepared before timing, with supported granite blocks; single is one conversion, batch is the remaining 63 or 31 conversions, and tick is the first cellular tick after removing the temporary floor. Total converted: 64 blocks / 1024 cells at size 4, 32 / 2048 at size 8 per fixture. Milliseconds mean/p95/max:

| size | ore | single | batch | falling cellular tick |
|---|---|---|---|---|
| 4 | empty | .002/.003/.010 | .019/.040/.047 | .075/.218/.455 |
| 4 | four | .005/.012/.039 | .042/.069/.109 | .051/.074/.129 |
| 8 | empty | .002/.003/.010 | .035/.063/.097 | .057/.068/.096 |
| 8 | four | .004/.008/.025 | .064/.087/.393 | .068/.084/.241 |

These are single-run exploratory timings with fixed ordering, JVM warmup, GC and OS noise; they are not controlled comparisons, worst-case bounds or rendering/FPS measurements. The benchmark invokes the completed-work transfer directly and times the first cellular step, not the entire mining or support phase.

## User manual acceptance

The user confirmed mining all four rocks at 8×8 and mining at 4×4, preservation of multicomponent ore, interaction of mined grit with water, loss of support after obstructing grit was fully removed, reproduction of the air gap above GRIT, mining progress, pause and single-step, save/load, regression checks of controls and brushes, and mining and support in a generated world.

In a 4×4 granite structure, removing two bottom blocks left the structure suspended above GRIT; it fell after the obstructing grit was removed. This is consistent with the known discrete block-motion limitation. In generated world seed 431039, a 14-block STONE ceiling supported from both sides remained stable; after removal of the leftmost block, five neighboring blocks fell and eight remained supported from the right. This agrees with the expected horizontal support budget; exact alternative support paths were not investigated. The user also observed that a whole block cannot be placed by brush inside water, as noted above. GUI acceptance was performed by the user, not the agent.
