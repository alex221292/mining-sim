# M6.4c.2 — Runtime Integration & Persistence (work in progress)

This milestone is not complete. Fixed-block sessions now use one owner-thread `Inventory` for bulk collection and dumping; these operations retain the existing candidate and tick ordering. A cell is moved only after the world, observer, revision and inventory checks succeed. The inventory tracks shared integer mass and volume budgets; bulk consumes no item slots. Existing HUD summaries do not copy fractions. Full inventory snapshots are used for persistence.

MSIM v7 currently records capacity, exact bulk fractions, indexed item slots with typed state, and the session allocator checkpoint; derived physical totals are recomputed. Loading with item definitions requires the matching `ItemRegistry` via the stream overload. A session binds its inventory to one owner and only admits already allocated instance IDs. Session-wide identity and the persistence format still need further validation and review. Historical readers currently remain; backward compatibility is not required by the Pre-Alpha policy.

The focused runtime, inventory, collection, dumping and initial v7 round-trip tests have passed. A full `gradlew.bat test build` also passed. Coverage of semantic corruption cases, complete lifecycle, exact conservation cycles and performance scenarios is not yet complete. GUI was not launched and manual acceptance is pending.

Exploratory `gradlew.bat dumpBenchmark` on the same baseline setup (128×97, 4×4, 200 warmup and 1000 measured ticks) produced baseline / current means in ms: inactive 0.020 / 0.020; active 0.102 / 0.106; 10,000 fractions 0.090 / 0.087; blocked 0.025 / 0.026. These are single runs with changing world state, not evidence of engine-wide performance parity. Additional required comparative scenarios remain outstanding.

`gradlew.bat worldGenerationBenchmark`, Windows, Corretto 25.0.5, 800×401, seed 12345, 120 early ticks and 20 warmup / 100 measured steady ticks, single run: 8×8 early mean/p95/max 3.019/7.988/13.850 ms, steady 2.604/3.801/4.139 ms; 4×4 early 5.013/6.752/7.691 ms, steady 5.202/6.852/8.716 ms. These are full physical ticks without rendering. No matching M6.4c.2 baseline measurement was captured for this benchmark; comparisons against historical milestones are not controlled. JIT, changing activity and OS noise limit interpretation.

`gradlew.bat inventoryPersistenceBenchmark`, in-memory 128×97 world, 50,000 cells in 10,000 fractions, 5 warmup and 20 measured round-trips: 152,510 bytes, mean write/read 1.311/40.338 ms before eliminating duplicate bulk reconstruction and 1.219/23.945 ms after, separate single runs. No M6.4c.2 baseline was captured; results are exploratory and JIT-sensitive.

## Manual acceptance — user only, pending

On 8×8: collect all seven materials; mine and collect ore-bearing rock; partially and fully dump; recollect; check mass, volume and concentrations; switch modes; pause and single-step; save/load v7 and continue collecting/dumping; create and generate a world; cancel session replacement; inspect a procedural world. On 4×4: briefly check mining, collection, dumping and save/load. Limited capacity, item slots and allocator are headless-test scenarios.
