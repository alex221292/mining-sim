# M7.6d — World Background

**Accepted by the user.** Procedural fixed-block sessions own an optional immutable `GeologyProfile`: two integer arrays indexed by cell column, with height and `0 <= surface <= stoneTop <= height` (y increases downward). Both boundaries are copied from the exact `WorldGenerator.layers` used for generation. The profile is presentation data, O(world width), not material or physics state; mining, cellular motion, water, building and rendering do not recompute it. Null means the previous dark AIR background. Empty sandboxes, reference scenes and older saves have no profile.

For AIR, the Java2D renderer samples static sky in world coordinates. After the user observed rectangular edges, an acceptance fix derives a visual contour once from the original `stoneTop`: a two-pass 1:2 slope envelope moves it only downwards and at most 16 cells below the original boundary. Following positive feedback on the contour, the user requested removal of the gradient: the renderer now chooses either sky or rock at each cell centre, with no blend band. No rock occurs in original loose surface layers; sky may extend up to 16 cells into original rock. The cap can leave visible stepping at very steep cliffs, and individual cell-sized steps remain visible at high zoom; physical geometry is unchanged. The contour costs O(width) time and one O(width) double array, is deterministic, and is recomputed from persisted boundaries without changing MSIM v8. The user accepted the unblended edge. Surface and underground water and all other materials retain their opaque material colors. Out-of-world viewport remains dark. The image buffer already existed; only visible cells are updated, and textures are loaded once, not per frame. Images are mirrored at tile boundaries to eliminate hard edge seams; reflection can still be recognizable over very large areas.

## Resources

`assets/background-sky.png` and `assets/background-rock.png` were generated separately with the OpenAI image-generation tool on the user-provided variant A (`mining-original-background-01.png`) as reference. Each was generated at 1536×1024, low quality, with instructions for sky-only / muted natural stratified rock respectively, no characters or foreground, and tileability. They are original generated assets, not extracted from another game. No offline edits were applied; runtime darkens rock to 72% brightness and mirrors texture coordinates. The user accepted the final result; no guarantee of perfect visual seamlessness is made. The resource license and any downstream use remain subject to the applicable OpenAI service terms and the user's rights in the supplied reference.

## MSIM v8

V8 retains v7 data and appends before CRC32 an int32 profile length: 0 means absent; otherwise it must equal world width and is followed by `length` pairs of int32 surface and stoneTop. Values are validated against height and each other; CRC covers the section. Unsupported versions, invalid data, truncation and bad CRC are rejected before publishing the replacement session; path writing retains the existing atomic replacement contract. V1–v7 remain readable with no profile; no geology is inferred from altered cells. Saving with a player is still refused. Player persistence is outside this stage.

## Verification and performance

Focused `WorldBackgroundTest`, `GeologicalLayersTest`, `InventoryPersistenceV7Test`, and `CollectionPersistenceTest` passed. `gradlew.bat test build` passed after the final test additions. Older test fixture construction and exact version assertions were updated for the v8 section while preserving historical-reader tests. GUI was not launched by the agent.

`gradlew.bat worldBackgroundBenchmark`: Windows, Corretto 25.0.5+10-LTS, frozen generated 800×401 world, seed 12345, viewport 800×600, zoom 2, camera (100,50), 100 warmup and 300 measured frames, alternating same renderer and world with/without profile. Mean milliseconds: 4×4 0.600 without / 1.385 with (+0.785); 8×8 0.602 / 1.516 (+0.914). Physics ticks were not measured. This single headless Java2D run excludes UI, screen presentation and changing simulation; it is not FPS or a GUI guarantee. It shows a rendering cost increase, not a controlled comparison of historical code.

After the contour fix, the same benchmark produced 4×4 0.608 / 1.366 (+0.758) and 8×8 0.600 / 1.488 (+0.888) ms. These separate single runs do not establish a performance improvement. `gradlew.bat test --tests miningsim.generation.WorldBackgroundTest` and `gradlew.bat test build` passed after the fix.

After removing the gradient, the same benchmark produced 4×4 0.667 / 1.476 (+0.809) and 8×8 0.598 / 1.281 (+0.683) ms. The focused test and `gradlew.bat test build` passed; the focused test compares every rendered cell against the corresponding pure sky or rock texture result.

## User acceptance

The user accepted M7.6d and confirmed that the final smoothed transition without a gradient is exactly what they wanted. Individual results or a pass count for the proposed manual cases were not reported; do not infer them. GUI acceptance was performed by the user, not the agent.
