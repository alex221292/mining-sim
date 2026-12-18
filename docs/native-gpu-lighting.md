# Native GPU World: experimental shadowless lighting

Status: **manually accepted by the user**. The user reported that the appearance looks good and manual tests passed; no individual case breakdown or controlled on/off performance measurements were supplied. Only Native GPU World is affected. Java2D remains the default; Java2D and GPU Bridge retain their previous rendering. This is presentation only, not a gameplay light, inventory item or visibility rule. No shadows or obstruction checks are performed: light passes through rock. Future shadows may require a different GPU algorithm.

## Initial rules

Coordinates are world cells, 1 cell = 0.1 m, y downward. For each visible world column, the original immutable geology profile's `surface(x)` is the atmosphere reference, not the current cells or the smoothed rock-background boundary. Let `t = clamp((y - surface(x)) / 80, 0, 1)` and `smooth(t) = t²(3 - 2t)`. Ambient brightness is `1 - 0.65 * smooth(t)`: 1 at and above the original surface, 0.35 at 80 cells (8 m) below it and deeper. No profile means ambient 1 everywhere. Outside the world lighting is neutral; the existing outside-world color remains unchanged. Replacing the world or its profile uses the new profile on the next frame. Mining, construction and cellular changes never recalculate or mutate the original profile.

One optional visual source is centered at the current player's collider center, including when offscreen; absent player means no source. Radius is 48 cells (4.8 m), intensity 0.65, RGB `(1.0, 0.92, 0.80)`. With distance `d`, let `s = clamp(1 - d/48, 0, 1)`; source contribution is `0.65 * smooth(s)`. Each color channel is multiplied by `min(1, ambient + contribution * sourceColor)`. The radius boundary and its slope fade smoothly to zero; colors saturate at 1. Parameters are experimental constants, not persisted settings. Light is calculated per displayed pixel using current camera, zoom and framebuffer dimensions; no simulation tick or wall-clock input enters the rule.

## Layers, controls and resource bounds

In Native GPU World press **L** to toggle lighting, initially on. The HUD shows its state. Key repeat does not repeatedly toggle; it is not saved in MSIM. World background and materials use the existing world pass; GRIT F9 and the ordered block F9, seams, outlines and cracks use the existing block pass, followed by the player sprite. Each of these GPU layers is shaded, preserving their existing order and alpha blending. F9 and cracks are shaded along with the blocks, and their readability needs user review. F3 player diagnostics, structural diagnostic contours, cursor and HUD are in the CPU overlay and remain unlit, as do Swing components and dialogs. **Historical rigid-body fragments remain unlit in that same CPU overlay**, by explicit agreement; they were not moved to GPU and the overlay was not split. The existing mutually exclusive historical/player session guard and Java2D fallback remain in place.

No additional fullscreen pass is used. A reusable four-byte-per-visible-column CPU buffer encodes original surface heights in 24-bit RGB and is uploaded as a one-row texture when lighting and a profile are present. World heights beyond 24-bit encoding are rejected through the existing safe fallback. This preparation is bounded by the visible columns, not full world size; buffers retain high-water capacity. The HUD's Native preparation byte count shows cell bytes plus profile bytes. The existing CPU world-upload timing includes profile upload, not GPU execution. The existing diagnostic measurements and overlay transfer remain in use. No `glFinish` or GPU timer was added; **GPU time is unknown**.

## Verification and user acceptance

With process-local JDK 25 as documented in `AGENTS.md`, the following passed:

```text
.\gradlew.bat test --tests miningsim.render.ExperimentalLightingTest --tests miningsim.NativeGpuWorldTest --tests miningsim.GpuBridgeTest --tests miningsim.GpuBlockPreparationTest --tests miningsim.PlayerPresentationTest --tests miningsim.render.GlCompatibilityCheckTest compileGpuBridgeJava
.\gradlew.bat test build compileGpuBridgeJava
```

The first full-build attempt timed out after 120 seconds during tests; the retry with a longer timeout passed. Headless checks exercise rules and actual frame preparation, backend isolation, toggle state and safe fallback, but do **not** establish shader compilation on a real driver, blending, visuals, or GPU performance. No GUI or GPU benchmark was launched by the agent. Windows x64, GPU/driver and DPI compatibility beyond the user's earlier Native GPU World configuration remains unverified; shader initialization or recoverable presentation errors fall back to Java2D, while native driver/process crashes cannot be recovered in-process.

The user subsequently reported that the result looks good and manual tests passed, with a screenshot of the effect. No pass count, individual case breakdown or comparable lighting-on/off performance measurements were provided; the screenshot is not a controlled benchmark.

User should compare L on/off in the same paused scene, at identical seed, world/block dimensions, player/camera position, zoom, viewport, overlays and FPS limit. Record surface, underground transition and deep cave FPS/frame time, tick cost, CPU preparation, block and overlay transfer/call timings, viewport, zoom, GPU, driver, Windows and DPI. Profiling F12 should normally be off; if used, compare both states separately. Never call CPU GL-call time GPU time. Check light softness and color, movement, camera pan/zoom/resize, readable materials/F9/seams/cracks/player, unlit HUD/cursor/Swing and historical fragments, absent player, replacement and profile-free worlds, and light passing through rock. Primarily check one block size; check the other selectively if a size-dependent difference appears. Record regressions as well as improvements; no performance outcome is assumed.
