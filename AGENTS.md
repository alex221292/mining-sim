# Agent Instructions — Mining Sim

This file defines repository-wide instructions for coding agents working on **Mining Sim**. Read it before making changes. It replaces the original Milestone 1 bootstrap instructions; do not restart M1 or treat historical plans as the current task.

## Mission and source of truth

Build Mining Sim incrementally as a deterministic, testable Java simulation game. The project currently includes cellular materials, chunked world storage, structural rock analysis, coherent rock fragments, and early rigid-body physics. Follow the **current user-approved milestone**, not an obsolete milestone number embedded in older documents.

Before implementing a feature:

1. Read `PROJECT.md`, this file, `docs/roadmap.md`, and relevant existing documentation, especially the current milestone's EN/RU documents.
2. Inspect the actual code, tests, and Git status. Do not assume APIs or repository state from previous conversations.
3. Resolve the requested scope and acceptance criteria from the latest explicit user request. Use `PROJECT.md` for product context and established decisions; use current code and tests to establish implementation contracts.
4. Preserve existing behavior unless the requested milestone explicitly changes it. Call out conflicting specifications rather than silently choosing a destructive interpretation.

The user's current task defines **what must be completed**. Small implementation slices define **how to get there**, not **when to stop**.

## Execution continuity — critical

When the user requests implementation of a complete milestone or a specified set of acceptance criteria, execute it end-to-end within the available environment.

1. Inspect and form a concise internal implementation sequence. Briefly state the intended change and affected areas if useful; then implement.
2. Implement a small, testable slice.
3. Run focused tests; diagnose and fix failures.
4. **Continue immediately** to the next remaining slice. Do not end the turn merely because a class is implemented, a test passes, or a subphase works.
5. Repeat until all requested acceptance criteria are satisfied.
6. Run regression tests and the requested build; measure performance when required.
7. Update documentation and its Russian translation.
8. Review the diff and commit at the agreed BUILD milestone boundary when implementation and authorized verification are complete, before user manual acceptance.
9. Only then provide a final completion report.

**A successful intermediate build is a checkpoint, not a completion condition.** Do not replace unfinished work with a summary of what remains. Do not voluntarily narrow the user's requested milestone, invent a smaller deliverable, or request confirmation between routine implementation phases.

Keep a lightweight checklist for multi-step work, if useful, and revisit remaining items after each tool call. Progress messages are optional; they must not substitute for execution. Do not make artificial promises about guaranteed uninterrupted execution or tool availability.

### Legitimate reasons to stop early

Stop without claiming completion only when:

- A real permission, tooling, resource, context, or execution limit prevents continuation.
- A high-impact ambiguity requires a user decision and cannot be resolved safely from existing contracts.
- A concrete technical blocker persists after reasonable investigation and attempted fixes.
- Continuing would require an unauthorized destructive operation or violate an explicit constraint.

When blocked, preserve the working tree. Report the exact failing command or invariant, the attempts made, the files changed, and the next actionable step. Distinguish clearly between **blocked**, **partially implemented**, and **complete**. Never create a misleading milestone-complete commit.

If the user explicitly requests a review, plan, explanation, or a single small change rather than end-to-end implementation, perform only that task. These continuity rules do not authorize expanding scope.

## Repository and development environment

### Workspace safety

- The sole project working directory is `D:\WORK\mining-sim`. Use ordinary Git branches and `git switch`.
- Create additional worktrees, clones, or working directories only with explicit user permission.
- Never independently delete user files, IDE settings, caches, or build outputs.
- Never independently launch GUI or interactive applications on the user's machine.
- Run headless tests and benchmarks only when explicitly authorized by the active task.
- Run authorized headless benchmarks through the corresponding Gradle tasks only. Directly launching a Java Main via `java.exe` is forbidden, even for headless benchmarks.
- Manual GUI acceptance is performed by the user.
- Write all agent reports in Russian.

- Language: **Java 25**.
- Build: **Gradle Wrapper**, currently Gradle 9.x; check the wrapper rather than assuming a version.
- Desktop UI: **Swing / Java2D**.
- Tests: use the repository's existing test framework and conventions.
- Prefer `gradlew.bat test build` on Windows and `./gradlew test build` on Unix-like environments. Use the command appropriate to the actual environment.
- Run focused tests during implementation, then the full requested suite before declaring completion.
- Report only commands actually executed and their actual results. If GUI verification is unavailable, state that explicitly.
- Do not change the JDK, Gradle version, major dependencies, or build system merely to bypass a local environment problem.

### Local Java environment

The user's system `JAVA_HOME` intentionally points to Java 8. The installed JDK 25 is `C:\Users\alexe\.jdks\corretto-25.0.5`. Before each Gradle command in an independent PowerShell process, set only that process's environment:

```powershell
$env:JAVA_HOME = 'C:\Users\alexe\.jdks\corretto-25.0.5'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

Do not search for other JDKs when this path is available, install another JDK, use `setx`, or modify persistent user/system environment variables, global Gradle settings, or IDE settings. Do not put this local absolute path in production code or portable build configuration. Run benchmarks only through Gradle tasks.

## Architecture boundaries

- Mining Sim is a game, not a rock engineering simulator. Visual plausibility, predictable gameplay, simplicity and performance take priority over physical accuracy. Prefer simpler discrete rules for comparable visual/game results; handle rare edge cases safely at the gameplay level rather than repeating excessive rigid-body complexity. Preserve matter and ore, ownership and IDs, atomicity, determinism, bounded work, freedom from irreversible computational deadlocks, and graphics-backend independence.
- Keep **World and material storage**, **cellular simulation**, **structural analysis**, **rigid-body simulation**, **rendering**, and **input/application orchestration** separate.
- Core physics and structural systems must be headless. They must not depend on AWT, Swing, graphics contexts, or UI timing.
- Rendering and repaint must never advance simulation time, apply damage, move bodies, or mutate physics state.
- Input/UI events must not mutate simulation state concurrently with a simulation tick. Use the project's established command/ownership pattern.
- Preserve existing world storage and chunk contracts; do not rewrite them for convenience.
- Keep material cells compact; avoid per-cell heap objects and allocations in hot update loops unless measured and justified.
- Do not introduce Spring, Guice, reflection-based DI, ORM, a generic ECS, an event bus, networking, or a general-purpose physics engine without explicit approval.
- Favor narrow, comprehensible APIs over speculative frameworks. Avoid unrelated refactoring in a milestone commit.
- Keep source code, identifiers, and code comments in English. User-facing explanations may be in Russian.
- The current rock architecture uses fixed square blocks; a return to arbitrary-geometry rigid bodies is not planned. Future mining may convert blocks into same-substance GRIT cells using existing granular physics. FRAGMENT is not a planned physical form; ITEM is an inventory representation, not a physical body. Neither GRIT nor ITEM is implemented by this instruction. Do not integrate historical rigid-body or fragment work into the new architecture and do not delete it.

## Simulation invariants

- Simulation progresses through explicit fixed ticks. No wall-clock time in physical rules or damage accumulation.
- Randomness must be explicitly seeded and reproducible in tests. Never use uncontrolled randomness to decide authoritative physics outcomes.
- Define all coordinate systems and units at API boundaries. In current physical models, **1 cell = 0.1 m**; do not mix cell coordinates with meters, kilograms, seconds, or radians implicitly.
- Define boundary behavior explicitly; validate indices and finite numeric values.
- Do not duplicate, silently delete, or overwrite matter. Any conversion, extraction, or destruction must follow an explicit documented conservation/ownership contract.
- Respect material identity and provenance. A future marble fragment or marble rubble must not silently become generic gravel or lose its substance metadata.
- Cellular particles must not accidentally update multiple times per tick unless a documented rule permits it.
- Keep determinism independent of rendering, camera position, frame rate, hash-map iteration order, and wall-clock scheduling.
- Prefer stable IDs and deterministic iteration/contact ordering where simulation outcomes depend on ordering.

## Historical structural rock and fragment contracts

These contracts apply when maintaining the historical code; they do not authorize integrating it into the current fixed-block architecture.

- `RockConnectivity` owns the rock-bond topology and its `World.ChangeSink` integration. Do not install competing listeners or bypass its authoritative bond-breaking API.
- Respect topology revision, bond incarnation, pending-state, and damage invalidation contracts. Do not consume stale structural snapshots as if they were current.
- Connectivity to foundation is not the same as mechanical stability; structural failure must follow the established load/damage model.
- Do not run unbounded full-world structural solves inside the simulation tick. Preserve explicit work budgets and failure statuses.
- Coherent fragment extraction transfers ownership atomically from `World` to the fragment registry. Never expose a partially extracted world to topology callbacks or observers.
- Once extracted, a rigid fragment is owned by the fragment/physics systems, not simultaneously by cellular World storage. Do not silently rasterize moving fragments back into World.
- Preserve fragment material composition, mass, stable identity, and geometry. Avoid arbitrary mass creation or loss.
- Structural cracks, bond failures, and rigid-body motion are separate concerns; implement only the coupling requested by the current milestone.
- For rigid-body collisions, use actual occupied-cell geometry rather than treating concave fragment AABBs as solid. Document contact-normal orientation, impulse signs, units, work limits, and numerical failure behavior.
- Do not silently skip contacts or partially apply a failed physics tick. Follow the current milestone's explicit rollback/failure contract.
- Do not introduce body-body collisions, fragmentation, granular debris, inventory, crafting, or UI behavior into a milestone that explicitly excludes them.

## Correctness and tests

For each behavior change, add or update focused headless tests, including relevant edge cases:

- Deterministic replay and fixed-tick behavior.
- Boundaries, chunk seams, and coordinate conversions.
- Mass/material conservation and ownership transfer.
- Revision/incarnation invalidation and stale-data handling.
- Numerical finiteness, failure statuses, and bounded work.
- Collision geometry, contact direction, stability, and no unexpected energy growth when applicable.
- Pause, single-step, reset, and UI interactions when the milestone changes them.
- Compatibility with existing world, structural, extraction, and cellular tests.

Do not delete, disable, or weaken tests merely to obtain a green build. When changing a test because a documented contract changed, explain why. Avoid brittle exact floating-point assertions for iterative numerical solvers; use justified tolerances and invariants.

A green build does not by itself prove the requested feature works. Check the acceptance criteria and, when relevant, inspect representative runtime scenarios.

### Manual acceptance scope

- The nature of the change determines the scope of manual acceptance. Only the user performs GUI acceptance.
- For exclusively visual and UI changes, checking one block size is sufficient; briefly check the other size when needed.
- For physics, mining, collection, unloading and other mechanics that depend on block size, check both 4×4 and 8×8.
- These rules do not reduce automated test requirements.

## Performance and diagnostics

- Measure before optimizing. Keep benchmarks reproducible and separate from correctness tests.
- Report world dimensions, scenario, JVM, relevant configuration, and measurement methodology when publishing performance results.
- Track simulation tick cost separately from FPS and rendering cost.
- Avoid allocations in hot per-cell or per-contact loops where practical; justify new allocations with measurements.
- Do not parallelize physics or cellular updates until ordering, determinism, ownership, and benchmarking implications are understood.
- Prefer bounded algorithms and explicit failure statuses over silently truncated results.
- Performance regressions must be disclosed, not hidden by switching test scenarios or omitting dense cases.

## Documentation

- Update relevant project and milestone documentation when behavior or architecture changes.
- Keep English primary documentation and corresponding `_ru.md` translation synchronized. Create a Russian translation for new primary milestone documentation.
- Keep `docs/roadmap.md` and `docs/roadmap_ru.md` synchronized with user-approved milestone and submilestone additions, scope or ordering changes, implementation status, and acceptance results. Update them as part of the relevant authorized task; distinguish proposed, implemented, and user-accepted work, and do not invent decisions or acceptance results. A roadmap update never authorizes implementation of another stage.
- Record controls, units, invariants, limitations, benchmarks, and exact verification commands where relevant.
- Mark incomplete or experimental behavior honestly. Do not claim GUI testing, numerical correctness, or benchmark results without actually verifying them.
- Keep `AGENTS.md` itself in English as the authoritative repository-wide agent instructions.

## Scope and change control

### Pre-Alpha save compatibility

MSIM save formats are an internal, evolving engine contract, not a public API. Backward and forward compatibility are not guaranteed. When the data model changes, a milestone may introduce a new version and retire historical versions without migrations. Correct save/load of the current format, preservation of all permanent data and world invariants, format versioning, integrity checks and validation, atomic writes, and safe rejection of unsupported versions without damaging the file or current world remain mandatory.

Support and tests for older versions are not mandatory in new milestones unless explicitly requested. Existing compatibility may remain when it does not impede development; obsolete readers, fixtures and associated tests may be removed during subsequent persistence changes. Do not create separate milestones solely to preserve or remove historical formats without a concrete need. Revisit this policy before public testing.

- Implement only the active user-approved milestone or explicitly requested extension.
- Choose the simplest reversible interpretation for low-risk ambiguities; document the choice and proceed.
- Ask before changing core storage representation, major dependencies, architectural ownership, or other high-impact contracts not covered by the task; save-format compatibility follows the Pre-Alpha policy above.
- Do not use a technical difficulty as a reason to silently reduce scope. Investigate and iterate; if truly blocked, report the blocker.
- Preserve user changes and existing uncommitted work. Check `git status` before edits. Never discard, reset, overwrite, or reformat unrelated work without authorization.
- Do not run destructive commands, rewrite history, force-push, or remove user files without explicit approval.
- Do not commit generated build outputs, IDE metadata, credentials, secrets, or machine-specific settings.

## Git and milestone completion

- Begin each new milestone or submilestone on a new ordinary branch from the agreed base, without a worktree or clone. Preserve existing work and check Git status before switching.
- Architecture sessions discuss decisions, prepare specifications, review implementation and prepare manual acceptance; they do not implement code. BUILD sessions implement the approved scope.
- For an approved BUILD milestone, create a local commit after implementation, review and authorized automated verification, before user manual acceptance. Commit acceptance fixes separately on the same branch. Do not commit unrelated planning or other work without a user request.
- Before committing, inspect `git status` and the diff. Stage only files belonging to the requested task.
- Do not commit an incomplete milestone under a message implying completion.
- If the user requests incremental commits, use the agreed milestone/submilestone boundary. Otherwise do not invent a new boundary merely because one internal component is finished.
- Merge and push only with the user's explicit permission; successful manual acceptance alone does not grant permission.
- Use the milestone-specific commit message when provided. Report the actual commit SHA, not an invented or anticipated one.
- Do not claim tests or benchmarks were executed unless they were.

## Final response contract

For a completed implementation, report concisely:

1. What was implemented and which milestone criteria are satisfied.
2. Tests/build/benchmarks actually run and their outcomes.
3. Any limitations or unverified GUI behavior.
4. Commit SHA and push status, if applicable.

For incomplete work, explicitly say **NOT COMPLETE**, explain the actual blocker, list preserved changes, and identify the precise next action. A progress summary is not a substitute for continuing an executable task.

**Remember: implement in small verified slices, but stop only at the requested task boundary or a genuine blocker.**
