# M7.6d — World Background

**Implemented; user visual acceptance pending.** Procedural fixed-block sessions own an optional immutable `GeologyProfile`: two integer arrays indexed by cell column, with height and `0 <= surface <= stoneTop <= height` (y increases downward). Both boundaries are copied from the exact `WorldGenerator.layers` used for generation. The profile is presentation data, O(world width), not material or physics state; mining, cellular motion, water, building and rendering do not recompute it. Null means the previous dark AIR background. Empty sandboxes, reference scenes and older saves have no profile.

For AIR, the Java2D renderer samples static sky in world coordinates. Rock is blended only below the original `stoneTop`, with smoothstep over eight cells downward; the first cell uses its centre. No rock or blending occurs in original loose surface layers. Surface and underground water and all other materials retain their opaque material colors. This is a soft band rather than smoothing physical geometry: the beginning of the band follows the original stepped profile, so strong relief can still reveal some stepping. The user must assess this compromise. Out-of-world viewport remains dark. The image buffer already existed; only visible cells are updated, and textures are loaded once, not per frame. Images are mirrored at tile boundaries to eliminate hard edge seams; reflection can still be recognizable over very large areas.

## Resources

`assets/background-sky.png` and `assets/background-rock.png` were generated separately with the OpenAI image-generation tool on the user-provided variant A (`mining-original-background-01.png`) as reference. Each was generated at 1536×1024, low quality, with instructions for sky-only / muted natural stratified rock respectively, no characters or foreground, and tileability. They are original generated assets, not extracted from another game. No offline edits were applied; runtime darkens rock to 72% brightness and mirrors texture coordinates. Actual artistic quality, repetition and distinction from foreground require user GUI acceptance; no guarantee of perfect visual seamlessness is made. The resource license and any downstream use remain subject to the applicable OpenAI service terms and the user's rights in the supplied reference.

## MSIM v8

V8 retains v7 data and appends before CRC32 an int32 profile length: 0 means absent; otherwise it must equal world width and is followed by `length` pairs of int32 surface and stoneTop. Values are validated against height and each other; CRC covers the section. Unsupported versions, invalid data, truncation and bad CRC are rejected before publishing the replacement session; path writing retains the existing atomic replacement contract. V1–v7 remain readable with no profile; no geology is inferred from altered cells. Saving with a player is still refused. Player persistence is outside this stage.

## Verification and performance

Focused `WorldBackgroundTest`, `GeologicalLayersTest`, `InventoryPersistenceV7Test`, and `CollectionPersistenceTest` passed. `gradlew.bat test build` passed after the final test additions. Older test fixture construction and exact version assertions were updated for the v8 section while preserving historical-reader tests. GUI was not launched by the agent.

`gradlew.bat worldBackgroundBenchmark`: Windows, Corretto 25.0.5+10-LTS, frozen generated 800×401 world, seed 12345, viewport 800×600, zoom 2, camera (100,50), 100 warmup and 300 measured frames, alternating same renderer and world with/without profile. Mean milliseconds: 4×4 0.600 without / 1.385 with (+0.785); 8×8 0.602 / 1.516 (+0.914). Physics ticks were not measured. This single headless Java2D run excludes UI, screen presentation and changing simulation; it is not FPS or a GUI guarantee. It shows a rendering cost increase, not a controlled comparison of historical code.

Manual acceptance remains the user's responsibility, including both block sizes, excavation, water, camera, no-profile scenes and save/load after removing the player.
