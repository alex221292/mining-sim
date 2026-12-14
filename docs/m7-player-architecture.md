# M7 Player Architecture

M7.2 and M7.2a are **ACCEPTED**: initial M7.2 acceptance was 102/104 PASS, and the user passed all M7.2a reacceptance cases, closing both PLAYER pause issues. Calibration and controls: [movement calibration](m7-2a-movement-calibration.md). M7.3 is **COMPLETE / ACCEPTED**: [M7.3a running](m7-3a-running.md) 10/10, [M7.3b crouching](m7-3b-crouching.md) 8/8, and [M7.3c swimming](m7-3c-swimming.md) 9/9 PASS; 27/27 PASS, 0 FAIL overall. The next stage is M7.4 Environmental Hazards.

Roadmap: M7.1 Player Foundation; M7.2 Player Movement & Collision; M7.3 Advanced Locomotion; M7.4 Environmental Hazards; M7.5 Player Rendering & Camera; M7.6 Personal Inventory; M7.7 Player World Interaction; M7.8 Persistence & Integration. M8 is Equipment & Tool Usage; M9 is Construction & Mine Supports. M7.2 implementation and its limitations are described in [movement](m7-2-player-movement.md); other future features below remain design only.

The session owns at most one independent player, not a world material, fixed block, rigid body or structural support. One cell is 0.1 m; coordinates are doubles in cells, Y down, anchored at the horizontal centre of the feet. Standing AABB is 6×18, crouching 6×12. AIR and WATER are passable; other current materials including cellular WOOD are not. Passability and structural support are independent: future trees, machines and mine supports should allow passage. The body displaces no materials.

Locomotion: walk 20, run 35 and crouch 10 cells/s, acceleration 160 and deceleration 240 cells/s², gravity 120 cells/s², jump height 5 cells (M7.2a), terminal fall speed 200 cells/s and step-up 2 cells. Swimming uses 10 cells/s, 80 acceleration and 120 deceleration, with no gravity or step-up. Separate X/Y collision, standing clearance and tunneling protection are implemented. CRUSHED and granular burial remain planned.

Future independent SANDBOX/PLAYER modes share a world; player physics continues in SANDBOX, with free sandbox camera and following player camera, dead zone 30% viewport width and 25% height. Procedural surface auto-spawn and backend-independent PNG sprites are planned.

Future separate empty Player Inventory: 50 kg, 40 L, 20 slots; shared Item Registry and instance ID allocator, selectable target in Sandbox Item Catalog. Reach 15 cells, interaction origin 13 cells above standing feet or 8 crouched; line of sight and block surface accessibility. COLLECT and DUMP check each cell; dumping into player collider is forbidden. Temporary mining and collection without equipment precede M8. PLAYER collection selects only the exposed upper layer, with AIR or WATER above, determined before each tick; no sequential excavation down a column in one tick. SANDBOX retains unrestricted collection.

Planned MSIM v8 has optional player section, both inventories, globally unique instance IDs and restoration of derived state without an extra physical tick. Pre-Alpha save compatibility policy in PROJECT.md applies.
