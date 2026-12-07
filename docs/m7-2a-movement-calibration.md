# M7.2a Movement Calibration & Input Polish

Initial user acceptance of M7.2 was 102/104 PASS (51/52 at each block size). Both failures concerned accessing pause in PLAYER because Space is jump. Neither M7.2 nor M7.2a is finally accepted until user reacceptance.

P toggles the shared pause in both modes, once per physical key press; release permits the next press. SANDBOX additionally uses Space for pause, while PLAYER uses Space only for jump. The existing toolbar Pause/Resume invokes the same handler; headless button tests passed in both modes, with no button defect found. N steps one tick while paused with cleared player input; switching modes preserves pause. Focus loss resets P's held state; modal overlays block P. No pause action advances physics.

The jump target changed from 4 cells (40 cm) to 5 cells (50 cm); gravity, air control, other movement values and collision/integration algorithms are unchanged. Initial speed is sqrt(2×120×5) ≈ 34.641016 cells/s. The headless sampled height was 4.998287909556964 cells; flight lasted 35 ticks at 60 TPS. Both directions, standing then moving, walking, jumping next to the block and approaching it landed grounded on an actual 4×4 block. An 8-cell obstacle remains too high. Timing matters: a jump started too far away can land before reaching a block. There is no teleportation or special block handling.

Focused player, session, toolbar and sandbox input tests and `gradlew.bat test build` passed on Corretto 25.0.5. Existing M7.2 regressions cover steps, ceiling, overlap, tunneling and world independence. GUI was not launched; manual reacceptance for both block sizes remains outstanding. The old M7.2 four-cell fixture was actually five cells high due to block-grid alignment; its reported result is not a valid four-cell test.
