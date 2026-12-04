# M7.1 Player Foundation

The fixed-block session owns an optional stationary standing player; its immutable snapshot is separate from World and inventory. No movement, gravity, collision resolution, hazards or player mode are implemented. Later world edits and falling materials may overlap the player without moving or deleting anything. Placement is local and uses half-open cell overlap; touching is allowed, support is unnecessary, and AIR/WATER are passable. See [architecture](m7-player-architecture.md).

Use **Spawn Player**, move the cursor to the centre of the feet, and click LMB; green/red indicates current validity. Escape cancels. **Remove Player** removes only player state. The toolbar scrolls horizontally when its controls do not fit. Commands execute on the fixed-world owner at the existing barrier, even while paused, without a physics tick or pause change. Spawn validates again after preceding commands. Replacing the session by clear, generation, block-size change, loading or reference scene removes the previous player. Legacy reference scenes do not support player placement.

F3 shows player state, collider and foot anchor. The vector miner is temporary and scales with the camera. MSIM v7 is unchanged; saving with a player is refused before writing, with an M7.8 message. Remove the player explicitly to save. Loading creates a session without a player.

Verification on Corretto 25.0.5: `gradlew.bat test --tests miningsim.PlayerFoundationTest` passed; `gradlew.bat test build` passed. No GUI was launched; user GUI acceptance remains outstanding.
