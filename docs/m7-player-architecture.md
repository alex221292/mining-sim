# M7 Player Architecture

Roadmap: M7.1 Player Foundation; M7.2 Player Movement & Collision; M7.3 Advanced Locomotion; M7.4 Environmental Hazards; M7.5 Player Rendering & Camera; M7.6 Personal Inventory; M7.7 Player World Interaction; M7.8 Persistence & Integration. M8 is Equipment & Tool Usage; M9 is Construction & Mine Supports. M7.2 implementation and its limitations are described in [movement](m7-2-player-movement.md); other future features below remain design only.

The session owns at most one independent player, not a world material, fixed block, rigid body or structural support. One cell is 0.1 m; coordinates are doubles in cells, Y down, anchored at the horizontal centre of the feet. Standing AABB is 6×18, crouching 6×12. AIR and WATER are passable; other current materials including cellular WOOD are not. Passability and structural support are independent: future trees, machines and mine supports should allow passage. The body displaces no materials.

Future locomotion: walk 20, run 35, crouch 10, swim 10 cells/s; acceleration 160 and deceleration 240 cells/s², gravity 120 cells/s², jump height 4 cells, terminal fall speed 200 cells/s, step-up 2 cells. Separate X/Y collision, tunneling protection and clearance when standing are planned. Falling-block trajectory checks determine CRUSHED; granular burial has NONE/PARTIAL/BURIED states and recovery after material removal.

Future independent SANDBOX/PLAYER modes share a world; player physics continues in SANDBOX, with free sandbox camera and following player camera, dead zone 30% viewport width and 25% height. Procedural surface auto-spawn and backend-independent PNG sprites are planned.

Future separate empty Player Inventory: 50 kg, 40 L, 20 slots; shared Item Registry and instance ID allocator, selectable target in Sandbox Item Catalog. Reach 15 cells, interaction origin 13 cells above standing feet or 8 crouched; line of sight and block surface accessibility. COLLECT and DUMP check each cell; dumping into player collider is forbidden. Temporary mining and collection without equipment precede M8. PLAYER collection selects only the exposed upper layer, with AIR or WATER above, determined before each tick; no sequential excavation down a column in one tick. SANDBOX retains unrestricted collection.

Planned MSIM v8 has optional player section, both inventories, globally unique instance IDs and restoration of derived state without an extra physical tick. Pre-Alpha save compatibility policy in PROJECT.md applies.
