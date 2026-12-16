# M7.7b — Player Mining

Implemented; user GUI acceptance pending. In PLAYER, point inside a fixed block and hold the left mouse button; no sandbox mining mode is needed. A diagnostic outline and label show geometric `ACCESSIBLE`, `OUT_OF_REACH`, or `BLOCKED`; invalid selections have no outline. Geometry alone does not promise mining eligibility.

The world-space cursor is transformed using the current camera and zoom. On the owner thread, the ray from the current posture-dependent interaction origin to the cursor selects the first AABB face of the block under the cursor. Exact block corners and an origin inside or on the block are rejected. The selected face and point are checked by M7.7a. Before mining on each physical tick, after block motion and before player movement, the session resolves the current point again, verifies the original ID and position, reach, line of sight, lifecycle and existing mining eligibility. An interrupted or invalid press cannot restart until a new press after release. Release, loss of accessibility or eligibility, target movement/removal, burial, crushing, focus loss, pause, overlays, mode or session changes cancel the action.

The existing mining work rate, material resistance, ID-keyed progress, cracks and atomic conversion to same-rock GRIT with ore are shared with SANDBOX. Stopping retains progress. GRIT remains world matter; neither inventory automatically collects it. Tools, balance, collection, dumping, persistence and fatigue are outside this stage. Rendering does not advance physics or grant permission.

Headless verification: focused PlayerMiningInputTest, PlayerMiningTest, BlockAccessibilityTest, MiningTest and PlayerMovementTest; `gradlew.bat test build`, Corretto 25.0.5. GUI was not launched by the agent.
