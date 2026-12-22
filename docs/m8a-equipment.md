# M8a — Active tool equipment: design contract

## Status and scope

The decisions below were approved by the user for design. **M8a is not implemented or user-accepted.** A visual reference and a BUILD specification with acceptance criteria still require approval; this document does not authorize implementation. Later M8 slices remain separate.

## Slot and ownership

- A player has one active tool slot. It references a specific, uniquely identified item instance in that player's personal inventory; it is not a copy or a transfer of ownership.
- The item continues to occupy its inventory slot and count toward its mass and volume limits. A newly created player starts with an empty active slot.
- Only items marked as tools are eligible. The existing catalog includes the `TOOL` category and individual iron pickaxe and shovel instances; before BUILD, verify whether that category is sufficient or a separate eligibility marker is needed. No new category is approved by this contract.
- Equipping another eligible instance replaces the active reference; both items remain in the personal inventory. Unequipping clears the reference without moving the item.
- A successful removal or transfer of the equipped instance automatically unequips it atomically with that operation. If the operation fails, the item and equipment remain unchanged. This rule also applies to such operations when they are introduced or supported; it does not authorize implementing new transfer or deletion features in M8a.

## Modes and player lifecycle

- The selection belongs to the player and survives switching between `PLAYER` and `SANDBOX`. It does not affect sandbox editing tools.
- When the player is removed, the player's slot disappears with that player; a new player starts with an empty slot. Existing player-removal and inventory ownership contracts remain in force.

## Interaction and presentation

- In the player's personal inventory, select a tool instance and use an Equip action; an equipped instance has an indication and an Unequip action. Selection and actions apply only to eligible instances in the player's personal inventory.
- Show the active tool briefly in the in-game HUD when the inventory is closed. Agree the placement and appearance using a visual reference before BUILD.
- Do not draw the equipped tool in the player's hands in M8a. A future tool carousel is a way to select the same single active slot, not extra simultaneously active slots or copies; its controls, positions and handling of removed items remain undecided and it is not part of M8a.

## Persistence and validation

- Save the active item ID with player data, or save an empty slot. On load, validate that the referenced instance is present in that player's personal inventory and is an eligible tool.
- Reject invalid references safely without changing the current world or damaging the save file. Preserve identity and inventory ownership; do not create a replacement instance.
- Save-format evolution follows the repository's Pre-Alpha policy. Migration or compatibility with historical versions is not mandatory unless specifically requested in the BUILD specification.

## Out of scope and open decisions

- Existing mining remains unchanged whether the slot is empty or occupied. Tool requirements and their effect on mining and collection are for M8b; wear is for M8c. No tool-in-hand rendering, carousel, crafting or repair is authorized here.
- Before BUILD, agree the visual reference, detailed failure feedback and acceptance criteria; inspect the actual item, inventory, persistence and session APIs, including the representation of tool eligibility. The exact save format and compatibility approach remain subject to the Pre-Alpha policy and BUILD specification.
