# GPU Bridge (experimental)

Implemented; user manual acceptance pending. The agent did not run a GUI or create a GPU context. Neither visual parity nor support for any GPU vendor, driver or DPI setting is established.

## Windows x64 launch

Configure JDK 25 as in `AGENTS.md`:

```powershell
.\gradlew.bat run
.\gradlew.bat gpuBridge
```

The first is the default Java2D launch. The second explicitly selects the bridge. Its separate source set uses the spike's lwjgl3-awt 0.2.5 and LWJGL 3.4.2 (including Windows x64 native jars); those dependencies are absent from the normal runtime and distribution. The accepted `gpuSwingSpike` remains independent. Maven Central access may be necessary on first use.

## Composition and threading

The existing Java2D frame composition is shared: background, materials, ore overlay, seams, cracks, historical fragments and diagnostics, player, cursor and HUD are rasterized on the CPU in their original order into a reusable viewport-sized image. The bridge uploads one texture and draws a quad; it does not render materials natively and can be slower than Java2D. Swing toolbar, palettes, inventory/catalog overlay and dialogs remain components. Heavyweight/lightweight mixing is platform dependent and must be checked manually.

The simulation timer, image composition, GL calls and Swing operations run on the EDT. Existing fixed-tick ownership barriers remain; no queue is made thread-safe, and rendering does not tick or change gameplay state. Input on the canvas uses existing listeners in the same logical viewport coordinates. The image is resized only when the logical viewport changes; GL uses the library framebuffer size for DPI scaling. Image pixels and one GL texture are reused; texture storage and upload buffer are resized as necessary. Replacement/load uses the current session; GPU resources are not serialized.

The request is desktop GL, unspecified version/profile, double buffered, like the spike. Console output reports vendor, renderer, GL version, library effective fields and, for GL 3.2+, the actual profile mask. A version string alone does not establish a core profile. The immediate-mode textured quad requires a compatible context; a core-only context or GL error causes fallback. The production profile remains undecided. Context removal destroys its texture; the native upload buffer is released on disposal.

## Failure and diagnostics

Startup/context creation or a later Java/LWJGL/GL error disables the bridge, removes its canvas, shows the error and continues with the same session in Java2D, without retry. A driver or native process crash cannot be recovered in-process. Save/load atomicity is unchanged. The HUD identifies the active backend and reports CPU frame composition and CPU time in the GL submission/swap call separately from the existing physics tick metrics. Submission time is **not GPU time** and may include blocking; no GPU timing or FPS gain is claimed. Compare FPS only with identical scenes, viewport, zoom and frame limits.

## Verification and acceptance

Headless tests exercise shared CPU composition, buffer reuse/resize, injected startup and presentation failures, and session replacement; existing camera, input and persistence tests are retained. Run details are reported with the BUILD commit. They cannot validate an OpenGL context, overlays, DPI, driver behavior or pixel parity on a display.

Using the local JDK 25: `gradlew.bat test build compileGpuBridgeJava verifyGpuSpikeIsolation` succeeded; `gradlew.bat test build` succeeded; `gradlew.bat test --tests miningsim.GpuBridgeTest` succeeded. An initial full run timed out at 120 seconds and was repeated successfully with a longer timeout. The isolation task confirmed that LWJGL is absent from the normal runtime and ZIP distribution.

User acceptance: compare Java2D and bridge on the same world, including background, rock, seams, cracks, F9, player and HUD; test pan/zoom/resize and mouse targeting, Inventory and Item Catalog overlays and dialogs, pause/step and game modes, world generation and save/load, both 4×4 and 8×8, and historical reference scenes. Check ordinary Java2D after closing the bridge. Record Windows, GPU, driver, scale, GL output, artifacts and delays. Only the user performs these GUI checks. No GUI/GPU benchmark was run by the agent.
