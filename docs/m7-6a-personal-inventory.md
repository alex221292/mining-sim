# M7.6a — Personal Inventory Foundation

Implemented; user manual checks passed. Successful manual or procedural spawn creates an empty, session-owned player `Inventory`, limited to 50 kg, 40 L and 20 item slots. Bulk shares mass and volume budgets but uses no slots; exact ore fractions use the existing inventory rules. Sandbox storage remains separate and retains its capacity and persistence behavior. Both share the item registry and session ID allocator; a session ownership table rejects an ID already held by either inventory. Removed instances release ownership without rewinding the allocator. A retired player inventory cannot accept new contents.

Burial and crushing do not alter inventory. Empty-player removal needs no confirmation; removing a nonempty player requires explicit UI consent to delete both player and contents. Owner-thread execution compares the player inventory and its snapshot with the consent after preceding queued commands; stale consent is refused. No items are placed in the world or moved to sandbox. Session replacement warnings explicitly mention nonempty player inventory. Cancellation preserves the session. A new spawn starts empty.

Player inventory UI, catalog targeting, gameplay collection and unloading, transfers, equipment and player persistence are not implemented. MSIM v7 is unchanged; saving with a player remains refused. Manual GUI acceptance is performed by the user, primarily on 4×4 and with representative spawn/removal on 8×8. Nonempty cases are headless until M7.6b.

## User manual checks

The user reported that all proposed manual checks passed. These checks are primarily regression coverage; empty-player removal is the directly observable new behavior. Inventory contents, capacities, ownership and nonempty deletion confirmation are covered headlessly, with interactive nonempty cases deferred until M7.6b.
