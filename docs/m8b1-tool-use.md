# M8b.1 — Starter tools and tool use: design contract

## Status

The decisions below are approved by the user for design, not implemented or user-accepted. BUILD scope and acceptance require a separate approved specification. M8a is implemented and accepted; its active slot and ownership contract remain in force.

## Starter tools

- Every successful creation of a new player, including procedural spawn, grants one individual iron pickaxe and one individual iron shovel to that player's personal inventory. Both use unique instance IDs and count toward normal inventory mass, volume and slot limits. The active slot remains empty until the player chooses a tool.
- Spawn and both grants are atomic: invalid placement or failure to grant both safely rejects creation without a player, partial items, or committed IDs from that attempt. Existing unique ownership and allocator invariants remain in force.
- Loading an existing player, resetting UI or switching modes never grants the items again. Existing saves whose player lacks the items are not automatically supplemented; until normal gameplay acquisition exists, the existing sandbox catalog can supply them.

## PLAYER tool requirements

- Mining fixed rock requires an active pickaxe; collecting granular material requires an active shovel. An empty slot or unsuitable tool cannot begin or continue the corresponding action. Suitability distinguishes purpose, not merely the general `TOOL` category; exact representation must be based on the existing catalog and agreed BUILD scope.
- With the appropriate tool, existing mining and collection speeds, reach, geometry, material and ore conservation remain unchanged. No wear is applied in M8b.1; durability is a later M8c decision.
- Changing or unequipping the tool during a held action cancels it. The player must release and press again to resume. Existing accumulated block-mining progress remains as before; failed actions do not delete material.
- The HUD reports “Требуется кирка” / “Требуется лопата” (or corresponding UI-language wording) for a missing or unsuitable tool without a stream of repeated messages. Existing inaccessible-target and inventory-capacity feedback remains available.
- Existing PLAYER action buttons and modes remain for this transitional slice; the active tool does not automatically switch modes. Dump behaves as before. SANDBOX and its controls and tools remain unchanged.

## Later direction, not implemented here

The user intends PLAYER eventually to select the action and cursor through the active item, with the active slot in the action menu rather than separate Mining/Collect/Dump buttons. Dumping would start through inventory and granular-material selection. Exact layout, interaction and transition rules remain open for a later separately approved slice. A future carousel selects for the same single active slot; it is not part of M8b.1.
