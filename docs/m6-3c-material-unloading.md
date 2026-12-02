# M6.3c — Material Unloading & Dumping

## Contract and architecture

`MaterialDump` transfers one cell on the fixed-session owner thread. It validates bounds, the seven granular materials, nonempty storage, block ownership, AIR, absence of an observer, exact composition and counters, and the world revision before publication. World allocates any required ore array before publishing material and ore together, without callbacks; the already validated store decrement follows without an intervening observer. Expected refusals leave both unchanged. Fatal JVM failures are outside this transaction guarantee. Granular placement changes the world mutation revision, not the rigid-terrain revision. World and store are not copied per cell.

Each material remains a single logical stack with exact composition fractions and cell·ppm sums. A fraction is selected by a deterministic 32-bit polynomial hash of ppm values in `OreId` order, with lexicographic ppm comparison as a collision tie-breaker. This order does not intentionally rank ore richness, is independent of insertion order, and is reconstructed after MSIM v6 load. The tree provides bounded logarithmic lookup/update without a whole-store scan per cell. It is not a mixing or beneficiation algorithm: partial dumps need not have the stack's average composition. Empty fractions and stacks are removed. Averages are presentation-only.

The seven materials are sand, soil, gravel and stone, granite, limestone and marble grit. No water, solid rock, wood or bedrock is displaced. No physical mass, capacity, sorting or new material IDs are introduced. DUMP is granular discharge, distinct from future DROP (individual item), PLACE (environmental object), EQUIP, USE and TRANSFER. The sandbox panel is not a gameplay inventory.

## Interaction and persistence

F1 selects EDIT, F2/M MINING, F5/G COLLECT, F6 DUMP; repeating a mode key retains it. DUMP is available only in fixed-block sessions, even when storage is empty. Each entry begins with no selection: explicitly select a nonempty stack and then hold left mouse. The panel shows only nonempty stacks, in stable order, or `No collected materials`. Exhaustion hides the stack, clears selection and stops the hold; it never selects another stack automatically. A re-collected material reappears. Leaving DUMP or replacing the session clears selection. Right mouse and EDIT material keys do not dump; B does not change the DUMP tool. EDIT material/tool selection is independent. Release, focus loss, leaving the viewport, mode/material changes and session replacement cancel the hold; a new press is required. The panel horizontally scrolls in narrow windows and displays counts and average concentrations from compact owner-thread summaries. The cursor outlines the actual discrete disk; green is a tentative availability indication, not a reservation.

Candidates satisfy `dx² + dy² <= 9` (29 cells) and are visited by squared distance, then y, then x. Up to four successful transfers occur per physical tick; unused budget does not accumulate. Commands → fixed blocks → mining → collection → dumping → cellular simulation; dumped cells can fall in the same tick. Pause does not dump; N advances one tick. Save barriers do not tick. MSIM v6 retains exact remaining fractions and world compositions, not active controller/hold state. The existing replacement warning remains.

## Verification and measurement

Headless tests cover exact multi-component fractions and hash collisions, insertion and save/load order, refusal/observer/ownership, aggregate cleanup, all seven materials, repeated collection cycles, 4×4 and 8×8 mining/collection/dumping, disk limits, queued tick replay, falling, input cancellation and 50,000-cell storage with one, repeated and 10,000 distinct fractions and multiple materials. Existing corrupted MSIM checks remain. Run focused tests with `gradlew.bat test --tests miningsim.block.MaterialDumpTest --tests miningsim.SandboxInputTest --tests miningsim.MaterialPaletteTest --tests miningsim.block.CollectionPersistenceTest`, then `gradlew.bat test build` using JDK 25.

Exploratory `gradlew.bat dumpBenchmark`: Ryzen 9 5900X, Corretto 25.0.5, 128×97 bedrock world, 4×4 blocks, seed 12345, 200 warmup and 1,000 measured ticks, one process, one run. Mean tick times: inactive 0.021 ms; active 0.077 ms; active with 10,000 fractions 0.082 ms; blocked disk 0.027 ms. Active cases discharged 4,800 cells over warmup and measurement; blocked and inactive discharged none. These scenarios diverge as particles accumulate; they are not a controlled before/after comparison and do not establish absence of regression or a frame-time guarantee. Rendering and FPS are excluded.

## Manual acceptance — user only

For **both 4×4 and 8×8**, check: (1) dump granular materials; (2) mine, collect and dump rock; (3) natural pile formation; (4) distinct ore compositions; (5) recollect dumped material; (6) occupied cells and water; (7) pause, N and cancellation; (8) save/load after partial dumping; (9) procedural world.

M6.3c is **accepted by the user**: functional acceptance **25/25 PASS** and final visual acceptance after the UI correction **8/8 PASS**. Independent static review of the main implementation found no blocking functional defects. Both reported UI issues were resolved: the dynamic palette shows only nonempty stacks, selection uses a contrasting dark-green highlight, explicit material selection is required, and depletion never switches automatically to another material. Exact ore fractions remain preserved. The user reported all concerns addressed.

The final UI-only check covered the corrected palette and was performed by the user, not the agent. Existing limitations and the exploratory benchmark caveats above remain applicable.
