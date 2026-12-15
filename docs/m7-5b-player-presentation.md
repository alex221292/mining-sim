# M7.5b — Player Presentation

Implemented; user visual acceptance pending. Two static right-facing PNGs replace the vector silhouette. Actual snapshot posture selects the frame and facing mirrors it. ACTIVE, BURIED and CRUSHED use the same presentation. The helmet lamp is artwork only; there is no gameplay light, animation or equipment connection.

## Resources and attribution

The original images were generated for this project with OpenAI's Codex image backend through `opencode-gpt-imagegen`, using textual descriptions of the user-supplied reference, not the reference image as an input file. They were cropped to alpha >= 180, resized with nearest-neighbor and placed on transparent canvases. No reference pixels were copied. Under [OpenAI's terms](https://openai.com/policies/terms-of-use/), as between the user and OpenAI and to the extent permitted by law, the user owns the output; output need not be unique. Check applicable terms and third-party rights before redistribution. No third-party image library is bundled.

`standing.png` is 48×72 pixels, `crouching.png` 48×48, with binary transparency. Each image pixel spans 0.25 world cells (0.025 m); canvas widths are 12 cells, and heights 18 and 12 cells respectively. Transparent side margins are intentional. The canvas bottom center is the feet anchor at the snapshot's (x,y); mirroring is about that point. Art may extend beyond the physical collider. Nearest-neighbor scaling is used. Physical collider remains 6×18 or 6×12 cells, regardless of image. F3 still draws the physical collider and feet mark.

Images are cached after first use in the rendering layer. Missing, unreadable, malformed, wrongly sized or non-alpha images cause an explicit exception naming the resource; no silent substitute is used. Rendering does not update the simulation, camera or player. PNGs are not part of player physics or MSIM.

## Verification and limitations

Focused headless tests cover assets, posture, mirroring, lifecycle, collision dimensions, rendering-independent movement and loading errors, as well as existing player, hazard and camera regression tests. GUI is not run by the agent; the user must check 4×4 including zoom, movement, crouch, water, hazards, F3 and camera/modes, and representative 8×8 posture/facing/feet cases. Visual quality and sprite/collider alignment await user acceptance. No benchmark was requested.

With Corretto 25.0.5 and Gradle 9.2.1, the focused `test` run passed for `PlayerPresentationTest`, `PlayerCameraTest`, `CameraTest`, `PlayerMovementTest`, `PlayerCrouchingTest`, `PlayerSwimmingTest`, `PlayerSessionMovementTest`, `PlayerFoundationTest`, `PlayerToolbarStabilizationTest`, `BurialTest` and `CrushingTest`. `gradlew.bat test build` passed; an earlier attempt timed out after 120 seconds and was repeated with a longer timeout.
