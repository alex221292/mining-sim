# M6.3b — Collection Interaction & HUD

Status: independent static code review passed; the user completed manual GUI acceptance with **20/20 PASS** across both block sizes. No unloading is implemented. M6.3c is the next stage.

## Interaction

Historical controls below were superseded by [M6.3b.2](m6-3b2-mode-toolbar.md): M/G now select rather than toggle.

M toggles EDIT/MINING and changes COLLECT to MINING. G toggles EDIT/COLLECT and changes MINING to COLLECT. COLLECT is available only in fixed-block sessions. B toggles the EDIT brush/pen and is ignored in MINING and COLLECT; the previous EDIT tool is retained. COLLECT's left mouse button collects while held; moving the cursor changes the target. Right mouse does not alter matter. Releasing left, leaving the component, losing focus, switching mode or opening an interrupting dialog stops the interaction; a new press is needed to resume. Camera pan and zoom are respected. World replacement starts with an empty store, loading replaces rather than merges it, and replacement dialogs warn about stored matter. Cancel keeps the current world and store, with the interaction stopped.

The turquoise cursor is the exposed boundary of the actual discrete cell disk `dx² + dy² <= 9` (29 candidates), clipped to the world; it is independent of 4×4/8×8 block alignment. Candidates are ordered by squared distance, then y, then x. Each physical tick collects at most four successful cells, with no accumulation of unused budget (240 cells/s at 60 TPS). Unsupported cells do not consume the success budget. All transfers go through the existing atomic single-cell API; observer-attached worlds still reject collection.

The owner-thread order is queued commands, fixed-block support/movement, mining, collection, then cellular physics. Thus grit may fall in the same tick after collection. Mouse events and save barriers do not advance physics; while paused, N performs one physical step. The HUD uses at most seven logical material lines, counts, and average component concentrations in ppm, including tiny nonzero averages. It reads a compact aggregate summary, not the distribution of fractions. The existing FPS/TPS and F3 diagnostics remain available.

## Persistence and limitations

MSIM v6 stores material IDs, exact per-composition counts as `long`, and all ore components for each fraction. Aggregate counts and cell·ppm sums are reconstructed with checked arithmetic; they are not independent serialized state. Duplicate or unsupported entries, invalid compositions, overflow, truncation, CRC errors and trailing data are rejected. Fraction records are streamed individually without allocating an array from an untrusted fraction count. Save capture applies the owner-thread barrier without a physics tick and snapshots world and store at the same boundary. Loading validates an unpublished session before replacement; active mouse, mining and collection requests are not restored. Readers for v1–v5 remain; older fixed sessions load with an empty store. The existing atomic replacement and CRC policy applies.

The store has no capacity limit, unloading, full gameplay inventory, mass or player interaction distance. The technical HUD uses scientific notation for concentrations, displays averages rather than separate fractions, and its elements may overlap. MINING/COLLECT mutual exclusion is enforced by the user interaction controller. Collection examines at most 29 local candidates per tick, and HUD summary does not traverse fractions. The agent did not launch the GUI; the acceptance result is the user's report.

During the procedural-world scenario the user observed 116 FPS, 59 TPS, mean tick time 5.380 ms and maximum 8.704 ms over a 120-tick window. This is a user observation, not a controlled benchmark; it does not establish the absence of a performance regression.

## Headless verification

Focused tests include `SandboxInputTest`, `CollectionControllerTest`, `CollectionPersistenceTest`, `FixedSessionIOTest` and `MaterialCollectionTest`. They exercise input listeners without a window, command barriers, rate and disk ordering, material and ore conservation, both block sizes, deterministic replay, dense sustained collection, save round-trips and malformed records. Run on Windows with the configured JDK 25: `gradlew.bat test --tests miningsim.SandboxInputTest --tests miningsim.block.CollectionControllerTest --tests miningsim.block.CollectionPersistenceTest --tests miningsim.block.FixedSessionIOTest --tests miningsim.block.MaterialCollectionTest`, then `gradlew.bat test build`.

## Manual acceptance — user report

The user reported PASS for each case for both 4×4 and 8×8 (F7), 20/20 in total:

1. Collect ordinary sand and soil; inspect counts.
2. Mine a rock block with M and collect its grit with G.
3. Collect the bottom of a grit pile and observe ordinary granular collapse.
4. Collect grit from several rock types and inspect the separate logical stacks.
5. Collect ore grit of different compositions and inspect HUD averages, including rare components.
6. Switch EDIT/MINING/COLLECT during mouse holds, check both mouse buttons and restoration of the EDIT tool.
7. Pause, hold collect, single-step with N, lose/regain focus and leave/re-enter the component; verify no automatic resumption.
8. Save and load with a nonempty store and remaining world grit; check the HUD and that collection does not resume.
9. Cancel and confirm world replacement with collected matter for C, F7, F8, F4 and Ctrl+O; check warnings and preservation on cancel.
10. Generate a procedural world, mine and collect material.

The independent review was static. The user performed the GUI acceptance; it was not run by the agent.
