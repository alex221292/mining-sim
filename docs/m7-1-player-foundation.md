# M7.1 Player Foundation

The fixed-block session owns an optional stationary standing player; its immutable snapshot is separate from World and inventory. No movement, gravity, collision resolution, hazards or player mode are implemented. Later world edits and falling materials may overlap the player without moving or deleting anything. Placement is local and uses half-open cell overlap; touching is allowed, support is unnecessary, and AIR/WATER are passable. See [architecture](m7-player-architecture.md).

Use **Spawn Player**, move the cursor to the centre of the feet, and click LMB; green/red indicates current validity. Escape cancels. **Remove Player** removes only player state. The toolbar scrolls horizontally when its controls do not fit. Commands execute on the fixed-world owner at the existing barrier, even while paused, without a physics tick or pause change. Spawn validates again after preceding commands. Replacing the session by clear, generation, block-size change, loading or reference scene removes the previous player. Legacy reference scenes do not support player placement.

F3 shows player state, collider and foot anchor. The vector miner is temporary and scales with the camera. MSIM v7 is unchanged; saving with a player is refused before writing, with an M7.8 message. Remove the player explicitly to save. Loading creates a session without a player.

M7.1 is **ACCEPTED** by the user. Prior headless verification on Corretto 25.0.5: `gradlew.bat test --tests miningsim.PlayerFoundationTest` passed; `gradlew.bat test build` passed. The agent did not launch a GUI.

## M7.1a — toolbar and input stabilization

The user confirmed the main M7.1 functionality, but reported toolbar highlighting and clear-confirmation issues. Spawn is a selected tool; Remove is an ordinary action, never a selected tool. Escape, Inventory, Item Catalog, mode or drawing-tool changes, and focus loss cancel an unfinished Spawn without deleting an existing player. Opening an overlay disables both player controls. Owner-thread command barriers complete Spawn and Remove before their toolbar state is refreshed; a preceding queued Spawn cannot leave the tool selected after an already-present refusal.

C now always asks before replacing the session, including when inventory is empty. Cancel leaves the session intact; confirming clears the world, inventory and player as before. The timer is stopped for the dialog without adding a physics tick. The M6 baseline already conditioned confirmation on nonempty inventory; M7.1 did not introduce that condition. Prior headless regression and build passed: `gradlew.bat test --tests miningsim.PlayerToolbarStabilizationTest --tests miningsim.SandboxInputTest --tests miningsim.MaterialPaletteTest` and `gradlew.bat test build`.

## Final acceptance

M7.1a is **ACCEPTED**: user reacceptance **12/12 PASS**. The user confirmed cancellation before placement via Escape, Inventory, Item Catalog and EDIT/MINING/COLLECT/DUMP; retention of an already placed player; correct Remove highlighting and subsequent Spawn; cancellation on focus loss; clear confirmation, refusal and acceptance; and Spawn/Remove while paused. The initial three reported failures for Escape, Inventory and mode switching were due to ambiguous checklist wording: an already placed player should remain, while unfinished Spawn cancellation was separately verified. A separate complete manual acceptance for both block sizes was not reported.

Final acceptance command `gradlew.bat test build` on Corretto 25.0.5 succeeded with all seven actionable tasks **UP-TO-DATE**; this invocation did not rerun tests. The agent did not launch a GUI. M7.1 remains stationary: no movement, gravity, collision resolution or player persistence; MSIM v7 saving is refused while the player exists. Next: **M7.2 Player Movement & Collision**, not implemented.
