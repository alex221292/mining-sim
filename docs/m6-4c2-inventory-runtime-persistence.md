# M6.4c.2 — Runtime Integration & Persistence (work in progress)

This milestone is not complete. Fixed-block sessions now use one owner-thread `Inventory` for bulk collection and dumping; these operations retain the existing candidate and tick ordering. A cell is moved only after the world, observer, revision and inventory checks succeed. The inventory tracks shared integer mass and volume budgets; bulk consumes no item slots. Existing HUD summaries do not copy fractions. Full inventory snapshots are used for persistence.

MSIM v7 currently records capacity, exact bulk fractions, indexed item slots with typed state, and the session allocator checkpoint; derived physical totals are recomputed. Loading with item definitions requires the matching `ItemRegistry` via the stream overload. A session binds its inventory to one owner and only admits already allocated instance IDs. Session-wide identity and the persistence format still need further validation and review. Historical readers currently remain; backward compatibility is not required by the Pre-Alpha policy.

Functional verification A–W is covered by the tests below. Performance comparisons and final review remain incomplete; this is not milestone acceptance. GUI was not launched and manual acceptance is pending.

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
| W | Full suite passed at checkpoint; rerun after final changes. |

Exploratory `gradlew.bat dumpBenchmark` on the same baseline setup (128×97, 4×4, 200 warmup and 1000 measured ticks) produced baseline / current means in ms: inactive 0.020 / 0.020; active 0.102 / 0.106; 10,000 fractions 0.090 / 0.087; blocked 0.025 / 0.026. These are single runs with changing world state, not evidence of engine-wide performance parity. Additional required comparative scenarios remain outstanding.

`gradlew.bat worldGenerationBenchmark`, Windows, Corretto 25.0.5, 800×401, seed 12345, 120 early ticks and 20 warmup / 100 measured steady ticks, single run: 8×8 early mean/p95/max 3.019/7.988/13.850 ms, steady 2.604/3.801/4.139 ms; 4×4 early 5.013/6.752/7.691 ms, steady 5.202/6.852/8.716 ms. These are full physical ticks without rendering. No matching M6.4c.2 baseline measurement was captured for this benchmark; comparisons against historical milestones are not controlled. JIT, changing activity and OS noise limit interpretation.

`gradlew.bat inventoryPersistenceBenchmark`, in-memory 128×97 world, 50,000 cells in 10,000 fractions, 5 warmup and 20 measured round-trips: 152,510 bytes, mean write/read 1.311/40.338 ms before eliminating duplicate bulk reconstruction and 1.219/23.945 ms after, separate single runs. No M6.4c.2 baseline was captured; results are exploratory and JIT-sensitive.

Additional sequential baseline → feature `worldGenerationBenchmark`, same 800×401 seed and setup above: steady 8×8 mean/p95/max 2.044/2.113/2.270 → 2.051/2.094/2.701 ms; 4×4 4.339/4.693/6.201 → 4.875/6.687/8.944 ms. Early 8×8 2.971/6.911/13.428 → 3.057/8.437/15.080; 4×4 4.878/6.500/8.152 → 6.039/10.840/11.936 ms. These single runs show increased 4×4 timings and must not be hidden; JIT, GC and OS variance preclude attribution without further measurement.

For compact summary, baseline `physicalSummaryBenchmark` and feature `inventorySummaryBenchmark` use 20,000 warmups and 100,000 measurements on 50,000 cells; baseline store → Inventory summary ns/op: one fraction 317.3 → 316.4, 10,000 fractions 142.2 → 202.1; combined summary+physical 202.7 → 202.2 and 203.4 → 343.0. These separate-process, single-run measurements are noisy; the apparent many-fraction increase warrants follow-up, not a no-regression claim.

A feature repeat gave summary 302.9/140.6 ns and combined 197.5/211.6 ns for one/10,000 fractions, so the first summary increase did not repeat. The same repeat gave 4×4 early 5.057/7.250/10.026 and steady 5.324/7.811/10.642 ms; the steady increase over the single baseline persisted. The inactive tick code is unchanged in the relevant path; timing, JVM and OS variation prevent assigning a cause or ruling out a regression.

## Manual acceptance — user only, pending

On 8×8: collect all seven materials; mine and collect ore-bearing rock; partially and fully dump; recollect; check mass, volume and concentrations; switch modes; pause and single-step; save/load v7 and continue collecting/dumping; create and generate a world; cancel session replacement; inspect a procedural world. On 4×4: briefly check mining, collection, dumping and save/load. Limited capacity, item slots and allocator are headless-test scenarios.
