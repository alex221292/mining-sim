# M7.6e — Rock & Granular Material Appearance

**Experimental implementation; user visual acceptance pending.** Supplied references guided the palettes, not image assets. No images were extracted, copied, generated or added. Existing M7.6d backgrounds and original-geology boundary are unchanged.

The renderer precomputes a 64×64 color tile per rock or granular material from deterministic integer hashes and existing base colors. Rock uses low-amplitude two-cell patches and fine variation, granite adds light speckles, marble subtle diagonal markings; gravel has more coarse variation. Sand, soil and four separately colored rock GRIT forms use low-contrast granular variation. Pattern selection uses world cell coordinates and material identity, not time, camera, rendering order, block ID or game state. Colors are cosmetic; no cell, ore, block, simulation or persistence data are added or changed. Water and non-target colors are unchanged. Periodicity and stationary wallpaper through moving material require user assessment. No connected-region analysis or ore flecks are used.

The existing one-pixel-per-cell buffer limits detail; nearest-neighbor scaling cannot reproduce reference artwork. Existing Swing passes still draw F9, mining damage masks and block outlines over world pixels. Tile cache is shared, initialized once, with no per-cell or per-frame texture objects. No Java2D types were added to simulation. MSIM v8 and profile-free fallback remain unchanged.

## Verification

Windows Corretto 25.0.5+10-LTS: `gradlew.bat test --tests miningsim.render.MaterialAppearanceTest --tests miningsim.render.BlockDamageTest --tests miningsim.generation.WorldBackgroundTest` and `gradlew.bat test build` passed. Tests cover palette variation and identity, world alignment, repeat/pan/zoom, edges, both block sizes, ore and block identity, unchanged serialized session and save/load, damage masks, background and water. Existing full-suite tests provide regression coverage. GUI was not launched; visual appearance, outline/crack readability, F3/F9 and moving wallpaper require user acceptance.

## Headless rendering measurements

Same machine, JVM and fixture before and after. `gradlew.bat materialAppearanceBenchmark`: frozen world 800×401, viewport 800×600, zoom 2, camera (100,50), seed 12345, 100 warmup and 300 timed frames, 4×4 and 8×8. Dense rock is a full buffer of fixed-rock cells arranged in block-sized squares, not registered block objects; dense granular is full alternating granular cells; mixed is the generated world with M7.6d profile. Only `Java2DRenderer.render` is measured, not physics, Swing outlines, cracks, F9, screen presentation or GUI FPS. One run each, milliseconds/frame:

| size | scene | before | after |
|---|---|---:|---:|
| 4 | dense rock cells | 0.456 | 0.577 |
| 4 | dense granular | 0.435 | 0.506 |
| 4 | mixed + background | 1.210 | 1.263 |
| 8 | dense rock cells | 0.603 | 0.677 |
| 8 | dense granular | 0.590 | 0.659 |
| 8 | mixed + background | 1.273 | 1.338 |

`gradlew.bat worldBackgroundBenchmark`, same seed, world, viewport, camera, warmup and measurements: before 4×4 0.599/1.328 and 8×8 0.593/1.277 ms without/with profile; after 4×4 0.980/1.582 and 8×8 0.966/1.610 ms. These single runs show a rendering regression and are not stable performance guarantees; no physical tick is included. Block overlay performance is not measured by either benchmark.

## Manual acceptance pending

The user should compare all four rocks and corresponding mined GRIT, sand/soil/gravel piles, flowing sand/GRIT and wallpaper effects, zoom/pan, cracks, outlines, F3/F9, water, background and saved worlds at 4×4; sample rock, cracks, GRIT and moving material at 8×8. Acceptance or rejection is a user decision, not inferred from passing tests.
