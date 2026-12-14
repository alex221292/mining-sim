# M7.4b — Burial

Implemented; user GUI acceptance pending. After cellular simulation and the physical tick counter, before player movement or posture changes, the session measures the current 6×18 standing or 6×12 crouching collider (feet-centred world-cell coordinates, Y down). The sum of half-open cell intersection areas divided by collider area gives the burial fraction. Touching contributes zero; outside the world is empty. Measurement uses deterministic double arithmetic in row-major order, clamped to [0,1], with a direct inclusive comparison to 0.5 and no epsilon or hysteresis. Ordinary IEEE-754 rounding applies.

The authoritative `GRANULAR` category counts: SAND, GRAVEL, SOIL, STONE_GRIT, GRANITE_GRIT, LIMESTONE_GRIT and MARBLE_GRIT. AIR, WATER and static materials do not count. Measurement does not modify cells or ore metadata. The player neither obstructs nor supports matter.

At 50% or above ACTIVE becomes BURIED; below 50% BURIED becomes ACTIVE. Entering and leaving clear input and zero velocity; while buried position, actual posture, facing and locomotion are retained, and input is rejected. Remaining solid overlap can still prevent movement after release. A successful falling block sweep can crush either ACTIVE or BURIED; CRUSHED is irreversible and retains the first event. The world continues simulating in both modes. Paused commands do not update burial; the next physical tick or single step does. F3 displays the last measured fraction and threshold; this is the pre-player-update measurement, not a render-time recalculation.

No digging, health, material displacement or player persistence is introduced. MSIM v7 still rejects saving any player. Manual GUI acceptance is performed by the user; no GUI was launched by the agent.

Verification on Corretto 25.0.5 and Gradle 9.2.1: `gradlew.bat test --tests miningsim.BurialTest` and `gradlew.bat test build` passed. Focused regression also passed for CrushingTest, PlayerMovementTest, PlayerCrouchingTest, PlayerSwimmingTest and PlayerSessionMovementTest. No benchmark was run.
