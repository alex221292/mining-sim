# M7 Player Architecture

M7.8 adds MSIM v9 persistence for the optional player and both inventories; the user passed all 14 proposed manual cases. See [persistence](m7-8-player-persistence.md).

M7.7a provides a headless fixed-block surface accessibility query: [contract](m7-7a-reach-accessibility.md). M7.7b connects PLAYER mining and diagnostic feedback; [contract](m7-7b-player-mining.md). The user accepted both after all proposed manual cases passed. M7.7c player collection and temporary action controls were accepted, including the subsequent single-cell and delay adjustment: [contract](m7-7c-player-collect.md).

M7.2 and M7.2a are **ACCEPTED**: initial M7.2 acceptance was 102/104 PASS, and the user passed all M7.2a reacceptance cases, closing both PLAYER pause issues. Calibration and controls: [movement calibration](m7-2a-movement-calibration.md). M7.3 is **COMPLETE / ACCEPTED**: [M7.3a running](m7-3a-running.md) 10/10, [M7.3b crouching](m7-3b-crouching.md) 8/8, and [M7.3c swimming](m7-3c-swimming.md) 9/9 PASS; 27/27 PASS, 0 FAIL overall. [M7.4b Burial](m7-4b-burial.md) is accepted by the user; manual case 6 was not performed.

Roadmap: M7.1 Player Foundation; M7.2 Player Movement & Collision; M7.3 Advanced Locomotion; M7.4 Environmental Hazards; M7.5 Player Rendering & Camera; M7.6 Personal Inventory; M7.7 Player World Interaction; M7.8 Persistence & Integration. M8 is Equipment & Tool Usage; M9 is Construction & Mine Supports. M7.2 implementation and its limitations are described in [movement](m7-2-player-movement.md); other future features below remain design only.

The session owns at most one independent player, not a world material, fixed block, rigid body or structural support. One cell is 0.1 m; coordinates are doubles in cells, Y down, anchored at the horizontal centre of the feet. Standing AABB is 6×18, crouching 6×12. AIR and WATER are passable; other current materials including cellular WOOD are not. Passability and structural support are independent: future trees, machines and mine supports should allow passage. The body displaces no materials.

Locomotion: walk 20, run 35 and crouch 10 cells/s, acceleration 160 and deceleration 240 cells/s², gravity 120 cells/s², jump height 5 cells (M7.2a), terminal fall speed 200 cells/s and step-up 2 cells. Swimming uses 10 cells/s, 80 acceleration and 120 deceleration, with no gravity or step-up. Separate X/Y collision, standing clearance and tunneling protection are implemented. [M7.4a crushing](m7-4a-crushing.md) implements irreversible CRUSHED after a successful falling-block sweep; [burial](m7-4b-burial.md) is reversible below 50%.

The M7.5c acceptance fix permits a bounded horizontal escape from at most 1% granular overlap without entering new obstacles or increasing overlap; see [details](m7-5c-procedural-player-spawn.md). The user accepted it after manual rechecking.

SANDBOX/PLAYER modes share a world; player physics continues in SANDBOX. [M7.5a](m7-5a-player-camera.md) implements the free SANDBOX camera and PLAYER follow camera with a 30% by 25% dead zone. All manual cases and the subsequent minimum PLAYER zoom adjustment were accepted by the user. [M7.5b](m7-5b-player-presentation.md) adds static PNG presentation, accepted with 12/12 manual cases passed. [M7.5c](m7-5c-procedural-player-spawn.md) implements F8 open-surface auto-spawn and is accepted by the user.

Player Inventory is separate, initially empty and limited to 50 kg, 40 L and 20 item slots; it shares the item registry and ID allocator. Reach is 15 cells from 13 cells above standing feet or 8 crouched. Temporary Mining, Collect and Dump actions precede M8. PLAYER Collect checks exposed upper-layer cells; SANDBOX retains unrestricted collection. The user accepted PLAYER Dump and the subsequent 6-tick Collect/Dump adjustment: [contract](m7-7d-player-dump.md).

MSIM v8 does not save players; saving a session containing one is refused. Future persistence must address the player, both inventories, unique instance IDs and restoration of derived state without an extra physical tick. The Pre-Alpha save compatibility policy in PROJECT.md applies.
