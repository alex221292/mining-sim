# M6.4c.2 — Runtime Integration & Persistence

Current-format update: M7.6d extends this inventory layout in MSIM v8 with an optional original geology profile; see [M7.6d](m7-6d-world-background.md).

Fixed-block sessions own one owner-thread `Inventory` for bulk collection and dumping; these operations retain the existing candidate and tick ordering. A cell is moved only after the world, observer, revision and inventory checks succeed; no callback runs between the validated publications. JVM-fatal failures are outside this contract. The inventory tracks shared integer mass and volume budgets; bulk consumes no item slots. Existing HUD summaries do not copy fractions. Full inventory snapshots are used for persistence.

MSIM v7 records capacity, exact bulk fractions, indexed item slots with typed state, and the session allocator checkpoint; derived physical totals are recomputed. Loading items requires the matching `ItemRegistry` via the stream or path overload; the UI uses the active fixed session's registry, which is empty by default. Definitions are not saved and no built-in ordinary items are supplied yet. A session binds its inventory to one owner and only admits already allocated instance IDs; duplicate currently owned IDs are rejected. The session allocator retains exhaustion and never reissues an ID. Historical readers currently remain, but MSIM v1–v6 compatibility and migration are not required under the Pre-Alpha policy. CRC, validation, atomic writes and isolated load publication remain mandatory.

**M6.4c.2 ACCEPTED.** Independent static review of runtime, Inventory, MSIM v7 and relevant tests found no blocking defects. User manual acceptance passed **13/13**; the user observed no visible interface changes, as intended. The agent did not perform GUI acceptance. Functional verification A–W is covered by the tests below.

### A–W coverage checkpoint

| Cases | Existing evidence / gaps |
| --- | --- |
| A–C | `CollectionControllerTest.queueAndBarrierDoNotCollectAndTicksAreBounded`, `MaterialDumpTest.allSevenMaterialsAndRepeatedCollection`, `MaterialDumpTest.repeatedMixedOreCyclesPreserveAveragesAndFractions`. |
| D–G | `InventoryRuntimeTest.limitedCapacityCollectDumpAndRefusal`, `volumeLimitLeavesCellIntact`, `itemMassSharesBudgetWhileFullItemSlotsDoNotBlockBulk`, `controllerSkipsTooHeavyCandidateAndCollectsLighterOne`. |
| H–J | `InventoryRuntimeTest.allReachableTransferRefusalsPreserveWorldInventoryAndActivity`, `MaterialCollectionTest.componentTotalOverflowIsAtomic`, `MaterialDumpTest.observersOwnershipAndRevision`; `INVALID` dump indicates broken internal invariants, not a reachable valid-state refusal. |
| K–L | `MaterialDumpTest.allRocksAndMulticomponentOresSurviveFullCycle`, `miningCollectionDumpAndRecollectionBothBlockSizes`, `CollectionControllerTest.queueAndBarrierDoNotCollectAndTicksAreBounded`, `SandboxInputTest.canceledAndConfirmedReplacementsStopAndIsolateCollection`. |
| M–Q | `CollectionPersistenceTest.allMaterialsCompositionsAndBothSizesRoundTrip`, `InventoryPersistenceV7Test.sparseSlotsCapacityAllocatorAndBulkRoundTrip`, `exhaustedAllocatorAndLimitedBudgetRemainExactAfterLoad`, `removedInstanceDoesNotRewindAllocatorAcrossSave`, `sessionRequiresIssuedIdAndDoesNotReuseAllocator`. |
| R–S | `CollectionPersistenceTest.corruptSectionsAreRejectedWithoutMutatingExistingSession`, `InventoryPersistenceV7Test.allocatorAndCapacityMustMatchSavedContents`, `duplicateInstancesAndInvalidComponentAreRejected`, `invalidCapacityAndAllocatorWithValidChecksumAreRejected`, `malformedItemRecordsWithValidChecksumAreRejected`. |
| T–U | `SandboxInputTest.cancelAndConfirmReplacementWithIndividualItems`, `canceledAndConfirmedReplacementsStopAndIsolateCollection`, `MaterialDumpTest.identicalQueuedTicksReplayAndFall`, `InventoryPersistenceV7Test.largeExactInventoryRoundTripsAndRetainsDumpOrder`. |
| V | `InventoryPersistenceV7Test.largeExactInventoryRoundTripsAndRetainsDumpOrder`: 50,000 cells, 10,000 fractions, summary, persistence, dump and recollection. |
| W | `gradlew.bat test build`: full regression suite; see final verification report for the latest run. |

Exploratory `gradlew.bat dumpBenchmark` on the same baseline setup (128×97, 4×4, 200 warmup and 1000 measured ticks) produced baseline / current means in ms: inactive 0.020 / 0.020; active 0.102 / 0.106; 10,000 fractions 0.090 / 0.087; blocked 0.025 / 0.026. These are single runs with changing world state, not evidence of engine-wide performance parity.

`gradlew.bat worldGenerationBenchmark`, Windows, Corretto 25.0.5, 800×401, seed 12345, 120 early ticks and 20 warmup / 100 measured steady ticks, single run: 8×8 early mean/p95/max 3.019/7.988/13.850 ms, steady 2.604/3.801/4.139 ms; 4×4 early 5.013/6.752/7.691 ms, steady 5.202/6.852/8.716 ms. These are full physical ticks without rendering. No matching M6.4c.2 baseline measurement was captured for this benchmark; comparisons against historical milestones are not controlled. JIT, changing activity and OS noise limit interpretation.

`gradlew.bat inventoryPersistenceBenchmark`, in-memory 128×97 world, 50,000 cells in 10,000 fractions, 5 warmup and 20 measured round-trips: 152,510 bytes, mean write/read 1.311/40.338 ms before eliminating duplicate bulk reconstruction and 1.219/23.945 ms after, separate single runs. No M6.4c.2 baseline was captured; results are exploratory and JIT-sensitive.

Additional sequential baseline → feature `worldGenerationBenchmark`, same 800×401 seed and setup above: steady 8×8 mean/p95/max 2.044/2.113/2.270 → 2.051/2.094/2.701 ms; 4×4 4.339/4.693/6.201 → 4.875/6.687/8.944 ms. Early 8×8 2.971/6.911/13.428 → 3.057/8.437/15.080; 4×4 4.878/6.500/8.152 → 6.039/10.840/11.936 ms. These single runs show increased 4×4 timings and must not be hidden; JIT, GC and OS variance preclude attribution without further measurement.

For compact summary, baseline `physicalSummaryBenchmark` and feature `inventorySummaryBenchmark` use 20,000 warmups and 100,000 measurements on 50,000 cells; baseline store → Inventory summary ns/op: one fraction 317.3 → 316.4, 10,000 fractions 142.2 → 202.1; combined summary+physical 202.7 → 202.2 and 203.4 → 343.0. These separate-process, single-run measurements are noisy; the apparent many-fraction increase warrants follow-up, not a no-regression claim.

A feature repeat gave summary 302.9/140.6 ns and combined 197.5/211.6 ns for one/10,000 fractions, so the first summary increase did not repeat. The same repeat gave 4×4 early 5.057/7.250/10.026 and steady 5.324/7.811/10.642 ms; the steady increase over the single baseline persisted. The inactive tick code is unchanged in the relevant path; timing, JVM and OS variation prevent assigning a cause or ruling out a regression.

## Paired runtime measurements

Windows / Ryzen 9 5900X / Corretto 25.0.5, Gradle 9.2.1, one process per run. `m64c2ComparisonBenchmark` used identical source for baseline `40e2b15` and feature in the same working directory, alternately switching branches without extra worktrees. COLLECT includes placing the same granite grit cell, setting exact ore and collecting it; 20,000 warmups and 50,000 measured operations, 70,000 successful transfers per run. Three baseline → three pre-fix feature runs, ns/cell: empty ore 195.0/193.7/185.9 → 599.6/366.7/463.8; 10,000 repeating compositions 2559.6/2131.5/2105.3 → 2290.1/3111.6/2378.3. The empty-ore slowdown is reproducible in this microbenchmark; the extra Inventory capacity/aggregate path and allocations are involved, but the exact contribution is not isolated. A single-cell fast-path experiment did not improve it and was not retained. These numbers include world preparation and are not whole-engine tick measurements.

The same benchmark saves a 128×97 world with 50,000 granite grit cells in 10,000 exact fractions, in-memory, 5 warmup and 20 measured round-trips. Baseline v6 write/read means 1.572/17.483, 1.342/15.753, 1.525/15.785 ms; pre-fix v7 1.269/37.868, 1.283/35.203, 1.590/40.669 ms. Loading a v6 version through the new inventory path also took 41.769 ms in one run, narrowing the slowdown to restoration rather than the v7 section layout. Reusing the existing prevalidated fraction restoration removed duplicate tree lookups; post-fix v7 write/read means 1.684/17.624, 1.487/15.503, 1.542/16.302 and 1.565/16.460 ms. Last run mean/p95/max write 1.565/2.225/2.377 and read 16.460/19.530/26.204 ms. File size v6/v7 152,477/152,510 bytes. These sequential runs remain exploratory; no engine-wide claim follows.

Separately, v7-only 1,000 individual items with durability and charge, limited capacity, 5 warmup / 20 measured round-trips: 52,505 bytes, write mean/p95/max 3.212/3.595/3.600 ms, read 2.062/3.143/3.187 ms. There is no equivalent v6 item representation; no baseline comparison is claimed. Active DUMP, 200 warmup / 1,000 ticks, baseline last run empty/10,000 fractions mean/p95/max 0.081/0.120/0.891 and 0.085/0.159/0.217 ms; feature corresponding pre-fix run 0.078/0.144/0.728 and 0.076/0.099/0.173 ms. The world evolves during these measurements.

Three paired 4×4 steady tick means were baseline 4.263/4.677/4.396 vs feature 4.437/4.175/4.485 ms; p95 4.362/7.045/5.422 vs 4.771/4.374/5.159. Earlier 4.875 and 5.324 ms feature runs remain disclosed above. The distributions overlap and inactive physical tick code is unchanged; a causal 4×4 regression was not established, nor can one be excluded. Fixed scenario order, JIT, GC and OS scheduling limit these small runs.

For 8×8 in those runs, steady baseline mean/p95/max was 2.038/2.105/2.612, 2.049/2.081/2.263, 2.517/4.096/5.058 ms; feature was 2.031/2.084/2.128, 2.021/2.073/2.334, 2.102/2.165/2.512 ms. Benchmark timing excludes rendering and does not guarantee frame time. The comparison task is `gradlew.bat m64c2ComparisonBenchmark`; `-Pv7` adds the separate item case. Baseline was measured with the same bulk-only benchmark source on its branch; v7-specific item code is not available on baseline.

## Self-review

The fixed session has one authoritative Inventory, and neither collection nor dumping exposes its mutable internal store. Single-cell transfers use owner-thread preconditions and preserve exact fractions. Fixed-tick ordering and physics are unchanged. Slot and budget checks, stable slot restoration, duplicate IDs, allocator exhaustion, corrupted saves and lifecycle replacement are covered by the tests above. No new UI is introduced. Item definitions must be supplied by the caller on load; there is no production item catalogue yet, and no global cross-session ownership model. Historical MSIM readers are retained as an implementation detail, not a compatibility guarantee.

## User manual acceptance — 13/13 PASS

The user passed all 8×8 checks: (1) collection of all seven bulk materials; (2) mining ore-bearing rock; (3) partial dumping; (4) full dumping; (5) recollection; (6) mode switching; (7) pause and single-step; (8) MSIM v7 save; (9) MSIM v7 load; (10) cancelling world replacement; (11) confirming world replacement; (12) procedural world. (13) A brief 4×4 regression also passed. Limited capacity, item slots and allocator are headless-test scenarios.

## Next stage

**M6.4c.3 — Inventory UI** is the next stage; it is not implemented here.
