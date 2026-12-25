# Mining Sim — development roadmap

## Status and use

This document is a planning draft, not an authorization to implement any milestone. Milestone and submilestone boundaries below are proposals unless already accepted; architecture, scope, acceptance and order must be agreed with the user before each BUILD session. Near-term details are more concrete than M8/M9. The current user request, actual code and tests, `PROJECT.md` and the applicable approved specification take precedence over this roadmap. Preserve established behavior unless an approved task explicitly changes it.

M1–M6.4 and M7.1–M7.3 are complete and accepted; M7.3 passed 27/27 manual checks. M7.4a Crushing and M7.4b Burial are accepted by the user. Some earlier milestone documents still say M7.4a manual acceptance is pending and should be reconciled in a separate approved documentation update. Do not infer a detailed acceptance count.

General workflow: architecture discussion and a specific BUILD specification precede implementation; each new stage starts on a new ordinary branch from the agreed base. BUILD performs approved headless verification and creates a local commit before user manual acceptance; acceptance fixes are separate commits on that branch. Only the user performs GUI acceptance. Merge and push require explicit user permission. See `AGENTS.md` for authoritative instructions. For mechanics dependent on block size, manual checks cover 4×4 and 8×8, primarily 4×4 with representative 8×8 cases; automated coverage is not reduced.

## M7.4 — Environmental Hazards

### M7.4a — Crushing: implemented and user-accepted

Successful downward fixed-block movement checks its swept AABB against the current player AABB; positive intersection causes irreversible `CRUSHED`, while touching does not. The first event is retained, player movement and input stop, and world simulation continues independently. Other solid overlaps remain `OVERLAP`. Details: [Crushing](m7-4a-crushing.md). Health, death and respawn are not implemented.

### M7.4b — Burial: accepted by the user

Granular intersection of at least 50% immobilizes the player reversibly; CRUSHED takes priority. The world continues independently, with no material displacement. The user accepted the stage and manually checked BURIED → CRUSHED. [Contract and acceptance](m7-4b-burial.md).

### M7.4c — Integration: conditional

Create only if M7.4a/b review or acceptance identifies concrete cross-feature work not reasonably covered by M7.4b. Specify its scope separately; do not use it as an automatic cleanup milestone.

## M7.5 — Player Rendering & Camera

The camera, presentation and procedural spawn stages are accepted by the user.

- **M7.5a — Player Follow Camera:** accepted by the user; all manual cases passed and the subsequent PLAYER zoom adjustment was accepted. [Contract](m7-5a-player-camera.md).
- **M7.5b — Presentation:** accepted by the user; 12/12 manual cases passed. Static posture sprites and foot anchoring do not change collider or physics. [Details](m7-5b-player-presentation.md).
- **M7.5c — Procedural Player Spawn:** accepted by the user after all manual cases passed following the granular-overlap escape fix for seed 357355. F8 searches for an open-sky supported position without a physics tick; failure publishes the world without a player. [Contract](m7-5c-procedural-player-spawn.md).

Dependencies: M7.4 state model informs presentation; rendering remains independent of simulation and backend. Manual visual reference is required for visible UI/design changes.

## M7.6 — Personal Inventory

- **M7.6a — Personal Inventory Foundation:** implemented; all proposed user manual checks passed, primarily regression. Nonempty inventory cases remain headless until M7.6b. Separate initially empty player inventory at 50 kg, 40 L and 20 slots; shared registry and allocator, session-wide individual ownership, and explicit deletion confirmation. [Contract](m7-6a-personal-inventory.md).
- **M7.6b — Personal Inventory UI & Catalog Target: accepted by the user.** All 12 manual cases passed and the subsequent capacity-summary alignment fix was visually accepted. Mode-specific read-only inventory and sandbox catalog targeting with owner-thread stale-target rejection. [Contract](m7-6b-personal-inventory-ui.md).
- **M7.6c — Integration, if needed:** validate resource and unique-item ownership through supported operations. Transfers and item interactions are not implicitly authorized; define them separately if required.
- **M7.6d — World Background: accepted by the user.** The final smoothed contour with a sharp, unblended edge met the user's expectations. Original geology profile, static sky/rock presentation and MSIM v8; [contract](m7-6d-world-background.md).
- **M7.6e — Rock & Granular Material Appearance:** accepted by the user; all five abbreviated manual cases passed, and the subsequent revised seam styling was also accepted. [Contract and benchmarks](m7-6e-material-appearance.md).

Dependencies: existing M6.4 inventory contracts. Persistence of player inventory belongs to M7.8 unless explicitly agreed otherwise. No duplicated item instances.

## M7.7 — Player World Interaction

- **M7.7a — Reach and accessibility:** user-accepted together with M7.7b; static architectural review found no remaining blocking issues, no separate GUI acceptance. [Contract](m7-7a-reach-accessibility.md).
- **M7.7b — Mining:** accepted by the user after all proposed manual cases passed. Inconsistent targeting was corrected by bounded face sampling; granular overlap behavior remains unchanged by agreement. [Contract](m7-7b-player-mining.md).
- **M7.7c — Collect: accepted by the user.** All 12 original manual cases passed; the subsequent single-cell, 12-tick PLAYER adjustment was also accepted. [Contract](m7-7c-player-collect.md).
- **M7.7d — Player Dump: accepted by the user.** All 12 manual cases passed for the original 12-tick implementation; the subsequent 6-tick Collect/Dump adjustment was also checked and accepted. [Contract](m7-7d-player-dump.md).
- **M7.7e — Integration, if needed:** interactions with locomotion, hazards, pause and mode changes, only for concrete outstanding gaps.

Dependencies: M7.6 inventory and agreed accessibility contracts. Check 4×4 and 8×8, boundaries, mode transitions and deterministic behavior. Tools and wear belong to M8, not these temporary interactions.

## M7.8 — Persistence & Integration

- **M7.8 — Player Persistence & Integration: accepted by the user.** All 14 proposed manual cases passed (12 for 4×4, 2 for 8×8). MSIM v9 stores game mode, optional ACTIVE/BURIED player, locomotion and both inventories with shared ID ownership. CRUSHED saving is refused; loads are paused and require fresh input. Historical readers remain available. [Contract](m7-8-player-persistence.md).

## GPU Rendering & Visual Effects — after M7.8, before M8

**Inventory and catalog GPU background — accepted by the user:** after rejecting `8acc08d`, the user reported the follow-up `7f043dc` looks right, the manual cases passed, and GPU Bridge and Java2D were OK. No per-case breakdown was supplied. [History and acceptance](native-gpu-world.md#inventory-and-catalog-background--user-accepted).

**Calm water in Native GPU World — accepted by the user:** the final waterline uses local one-row slopes and low rounded bumps in place of sharp isolated peaks. The user checked the manual cases and reported no observed regressions at `bdd08b3`. Headless tests and build passed. No controlled FPS comparison was supplied; the corrected observations do not establish a regression or improvement. Java2D and Bridge are unchanged. [Rules and acceptance](native-gpu-world.md#short-waterline-bevel--user-accepted).

**Local sky gradient: accepted by the user after manual testing.** Bounded world-aligned tiles replace the full-world exterior snapshot. The final fixes stabilize direct surface light and preserve proven diffuse lower bounds during pure excavation. The user found the result acceptable with reservations and reported that FPS returned to its previous level; no controlled FPS comparison or absence of flicker is established. [Acceptance, results and limits](native-gpu-lighting.md#user-acceptance).

**Experimental exterior connectivity:** manually accepted by the user after the surface-water journal correction. The user reports good appearance outdoors and in caves, no visible flicker and no noticed FPS drop in the same worlds at the reported four-cell scale with different zoom levels. No per-case breakdown, 8×8 result or controlled benchmark was supplied. Daylight fills all transparent cells connected to the top, including deep open shafts; a distance gradient remains future work. [Contract, verification and limitations](native-gpu-lighting.md).

**Earlier Native sky-light corrections:** the initial direct-sky implementation and correction `451bbb3` were rejected visually. The user later found that surface readability did not apply to player light; a bounded local-light correction followed. Subsequent overall user acceptance is recorded above, without an individual case breakdown. [History and limitations](native-gpu-lighting.md).

**Experimental Native local-light shadows:** accepted by the user after the proposed abbreviated manual checks passed. The user liked the pixelated shadows and noticed no performance drop; no controlled comparison or full original case breakdown was reported. Cell-resolution bounded visual occlusion, H comparison toggle, no gameplay visibility or changes to CPU backends. [Rules and limitations](native-gpu-lighting.md).

**Experimental shadowless Native lighting:** manually accepted by the user; the appearance looks good, manual tests passed, and FPS was reported stable in caves and outdoors in a generated 4×4 world, without a case breakdown or controlled on/off performance measurements. Atmosphere and one player-following visual light shade GPU world, blocks and player; historical CPU fragments and diagnostic/UI overlays remain unlit by agreement. This comparison mode has no shadows or gameplay light. [Rules and verification](native-gpu-lighting.md).

**Native GPU player:** manually accepted by the user without reported regressions or FPS drops across different scenarios; no controlled benchmark or case breakdown was supplied. Existing sprites render after GPU block layers and before CPU diagnostics, cursor and HUD; Java2D and Bridge remain unchanged. Broader driver compatibility remains unverified. [Details](native-gpu-world.md).

**Native GPU World:** experimental implementation; user reports functional checks passed on their configuration. The earlier substantial performance regression improved after GPU seam transfer; broader compatibility is not established. [Contract and observations](native-gpu-world.md).

**Overlay diagnostics and staging optimization:** user reports visually unchanged output and higher FPS on the surface, with a substantial underground slowdown still observed. The observations are not a controlled benchmark. [Details](native-gpu-world.md).

**Native overlay profiling:** user observations identify CPU seam drawing as the dominant measured overlay component in the reported dense cave; per-block instrumentation overhead remains unknown. [Method and measurements](native-gpu-world.md).

**GPU block seams:** user reports manual acceptance without regressions on their configuration, including seams and F9, with comfortable 55–60 FPS in the reported 4×4 world. Broader GPU/driver/DPI compatibility remains unverified. [Details and measurements](native-gpu-world.md).

**GPU Bridge:** experimental CPU-composed game frame presented through an OpenGL texture in the existing Swing window; manually accepted by the user on their configuration, without an individual case breakdown. Java2D remains the default. The user observed substantially lower Bridge FPS in a PLAYER scene; broad GPU parity or vendor support is not established. [Contract and limitations](gpu-bridge.md).

**GPU / Swing spike:** isolated prototype implemented, headless build verified and manually accepted on the user's NVIDIA GPU at 100% Windows scaling. Other GPUs and DPI scales remain unverified. Java2D remains the full backend. [Details and checklist](gpu-swing-spike.md). This does not establish GPU-vendor compatibility.

The user agreed to place a separate graphics stage here. Beyond the approved experiments, individual BUILD specifications remain to be agreed. M7.5 covers player presentation and camera, not migration of the entire renderer. The following slices are a provisional sequence, not approved implementation details:

- **Audit and design:** establish the renderer/simulation boundary, compare backend options, agree visual references and measurement methodology. LWJGL + OpenGL is a candidate, not a final selection. Java2D remains a full alternative backend at least until GPU parity.
- **GPU foundation:** introduce the agreed window/context and GPU world display, retaining CPU simulation and a way to compare with Java2D.
- **Batching and texture atlas:** render blocks, materials, player and other visible elements efficiently using the agreed assets and data transfer approach.
- **Shaders and lighting:** add an agreed minimal set of visual effects, such as lighting and darkening. Gameplay lighting and visibility rules remain independent of GPU implementation.
- **Visual polish:** water, fog, particles and other effects only as separately agreed, with visual references; examples are not a commitment to implement all of them.
- **Integration and performance:** verify representative scenes, dense workloads and both block sizes; measure FPS/rendering and simulation tick cost separately, documenting methodology and limitations.

Simulation and authoritative gameplay remain headless and backend-independent; rendering and shaders do not advance physics or mutate game state. Confirm scope, acceptance and dependencies before each BUILD; this roadmap does not authorize implementation.

## M8 — Equipment & Tool Usage

M8a is accepted by the user. M8b.1 is implemented and awaits user acceptance; later slices remain separate:

- **M8a — Equipment model:** one active tool slot references an eligible unique instance in the player's personal inventory. UI and MSIM v10 persistence are included; mining and wear remain unchanged. The user passed 5/5 abbreviated checks on 4×4 in Native GPU World; Java2D and GPU Bridge were not manually checked. [Contract and verification](m8a-equipment.md).
- **M8b.1 — Starter tools and tool use:** a pickaxe is required for PLAYER mining and a shovel for PLAYER collection, with current speeds and no wear; successful new-player spawn grants one of each. [Contract](m8b1-tool-use.md). Implemented; user acceptance pending. The user reported an unreadable tool warning under diagnostics; a visibility fix awaits visual recheck.
- **M8b.2 — Player interaction redesign:** future design direction is to select actions through the active item, replace PLAYER mining/collect controls and redesign dumping through inventory and material selection. Details, scope and BUILD authorization remain open; SANDBOX retains its separate controls.
- **M8c — Durability:** wear occurs only for useful work. Define precisely what counts as useful work, granularity, exhaustion and failed/cancelled operations before BUILD.
- **M8d — Integration:** any additional UI, persistence and regression scenarios as specifically agreed; M8a's own UI and persistence belong to M8a. No crafting or repair is implied.

Dependencies: M7.6–M7.8 and item-instance foundation. Verify deterministic behavior and conservation under capacity limits and interrupted operations.

## M9 — Construction & Structural Supports

Provisional research and implementation slices:

- **M9a — Design:** define gameplay purpose, support types, placement, ownership, interaction with the existing block support model and failure rules. Future trees, machinery and supports must allow passing by them within the planned 2.5D model; do not equate render occupancy with player collision.
- **M9b — Placement and removal:** after approval, implement bounded, validated operations with explicit material consumption and recovery rules; no duplication or silent loss.
- **M9c — Support behavior:** integrate only the agreed structural effects, deterministic updates and collapse consequences. Do not replace the accepted support model with a speculative engineering solver.
- **M9d — Structural fatigue:** after basic supports, develop the agreed gameplay direction for rock warnings and failure described below. Define BUILD boundaries after agreeing the support contract.
- **M9e — Integration:** player interaction, equipment, persistence and representative construction scenarios as specified later.

Dependencies: agreed M7/M8 interaction and ownership contracts. Exact construction mechanics, recipes and structural parameters remain open.

## Future direction — Structural fatigue and material damage

Agreed placement is M9d, after basic supports; exact BUILD scope and model remain to be defined. Consider gradual structural damage of fixed rock blocks and future supports under sustained or repeated adverse conditions, with readable warning and possible eventual failure. This is separate from mining progress and from tool durability; it must not integrate the historical arbitrary-geometry rigid-body/fragment architecture.

Agreed direction for a future gameplay experiment: when rock exceeds the support-length threshold, accumulate structural damage rather than immediately collapse; greater exceedance increases the rate. A support installed in time stops accumulation but existing damage does not disappear during the current session. Support from below stops accumulation, but water is not support for this rule. Granular material stops accumulation only when the existing system confirms granular support; an individual displaceable cell does not establish support by itself. At failure the affected block immediately converts to same-substance GRIT, which then falls under existing granular physics; matter and ore must be preserved. Loss of that block can trigger a cascade, but connected blocks do not automatically become GRIT: they follow the existing loss-of-support mechanics. Mining and fatigue cracks use different patterns: in future production gameplay the mining pattern also communicates progress without a progress bar. Their authoritative progress states remain separate. Exact solid-support/contact criteria, rates, simultaneous display of both patterns, atomic conversion and persistence require a later specification; this is not permission to change the current model yet.

Use the existing physical solid-obstacle behavior for support below: a solid obstacle that prevents a block from falling stops damage accumulation. This does not override the water exception or the separate confirmed-granular-support rule; a search budget failure or mixed materials alone do not prove solid support. An initial calibration target is 30 seconds to critical damage for the first block beyond stable support; time decreases farther from stable vertical support. The formula, bounds and fixed-tick conversion remain to be agreed. The agreed visual direction is concentrated mining cracks near the hit point or centre and structural cracks from the edges inward, with both readable when displayed together. Prepare and agree a reference for both block sizes before BUILD.

Before any BUILD, define precise damage triggers and safe conditions, time scale in fixed ticks, consequences and recovery beyond the current session, rock/support differences, and how the player can recognize and respond to danger. Assess interactions with mining, collapse, supports, ownership, matter and ore conservation, deterministic bounded work, persistence, and 4×4/8×8. Mining and structural cracks require distinct patterns, and the corresponding progress states remain independent. Do not silently replace the accepted support model or imply a physically accurate solver.

## Cross-cutting deferred decisions

- Exposed upper-layer collection is a PLAYER rule; SANDBOX collection remains unrestricted.
- Preserve passage around future trees, equipment and supports in 2.5D; exact collision policy remains to be designed.
- Equipment uses concrete unique item instances; wear only for useful work.
- Pre-Alpha save compatibility is best effort, but current-format correctness, validation, integrity, atomic writes and safe rejection are mandatory.
- Use fixed ticks, deterministic ordering, bounded work, matter/ore conservation and backend-independent headless game logic throughout. Each future specification must identify unresolved choices rather than presenting proposals as accepted behavior.
