# M7.3c Swimming

Status: IMPLEMENTED / PENDING MANUAL ACCEPTANCE. M7.3a and M7.3b are ACCEPTED; M7.3 is pending manual acceptance.

Swimming is an independent locomotion mode, not a posture. The immutable snapshot retains the actual 6×18 standing or 6×12 crouching collider anchored at the feet. At 60 TPS, after world physics, the player checks overlap, changes posture when permitted, calculates local WATER intersection area divided by collider area, and chooses the mode once: NORMAL enters at 50%, SWIMMING exits at 40%. Comparisons allow 1e-12 for floating-point rounding. In between the previous mode is retained. The final-position immersion displayed in F3 is calculated after movement; its mode remains the decision made before movement, until the next tick. No world material is displaced.

In PLAYER, A/D move horizontally, W/S vertically while swimming, Ctrl crouches, Shift runs on land and Space jumps on land. Opposing directions cancel. Swimming normalizes the direction vector, caps speed at 10 cells/s, accelerates at 80 and brakes at 120 cells/s². There is no gravity, auto-ascent, jump or step-up while swimming. Existing swept collisions apply; on exit land physics resumes without an impulse. In SANDBOX physics continues without input. A deep pool with vertical walls may be impossible to escape; no climbing is implemented. No breathing, physical buoyancy or water displacement is modeled. MSIM v7 is unchanged.

Verification on Corretto 25.0.5: `gradlew.bat test build` passed; focused `PlayerSwimmingTest` covers area, hysteresis, posture, movement, collision, overlap, shore and both block sizes. GUI acceptance remains for the user.

One exploratory `gradlew.bat playerMovementBenchmark` run measured whole-session ticks without rendering, world 400×300, 8×8 blocks, seed 12345, 120 warmup and 300 measured ticks: empty absent 0.1707 ms/tick, moving 0.1552; water-filled rows 200–298 absent 1.0891, moving 1.0893. Water and dry workloads are not equivalent. M7.3b empty results were 0.1809 and 0.1564 ms/tick; single sequential runs are noisy and cannot establish a regression.
