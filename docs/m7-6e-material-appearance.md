# M7.6e — Rock & Granular Material Appearance

**M7.6e accepted by the user:** all five abbreviated manual cases passed, and the user liked the appearance. Supplied references guided the palettes, not image assets. No images were extracted, copied, generated or added. Existing M7.6d backgrounds and original-geology boundary are unchanged. The subsequent seam styling is experimental and awaits separate user visual acceptance.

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

## Seam styling follow-up

After M7.6e acceptance, the user approved a generated visual concept for softer stone seams. The concept is a reference, not a game asset. Four Java2D edge masks are procedurally prepared once; block world origin selects a deterministic variant. A translucent outline remains visible at small zoom, with subdued irregular shading close to the edges. Masks are drawn over the ore overlay and below mining cracks; they do not alter block shape, physics, IDs or saves. The mask is scaled to the current screen square, so fine details may disappear at low zoom. Headless `gradlew.bat test --tests miningsim.render.BlockSeamsTest --tests miningsim.render.BlockDamageTest --tests miningsim.render.MaterialAppearanceTest` and `gradlew.bat test build` passed on Corretto 25.0.5+10-LTS. GUI and seam overlay performance were not measured. The previous benchmarks exclude this overlay and cannot establish its cost.

After the user observed that the first seam version was too subtle in a 4×4 world, the cached masks were revised with wider irregular shadow bands and short highlights, while reducing the straight outline's opacity. The centre remains clear. The same focused tests and `gradlew.bat test build` passed again. This revision awaits user visual acceptance; GUI and performance were not measured.

## Manual acceptance

The user passed the five abbreviated M7.6e cases for rocks and mining, granular motion, camera and environment, saves and representative 8×8 checks. For the new seams, check readability and appearance on different rocks, cracks and F9, and pan/zoom. The user decides whether the seam follow-up is acceptable.
