# M8a — Active tool equipment: design contract

## Status and scope

M8a is **accepted by the user** after the abbreviated manual checks passed. Later M8 slices remain separate.

## Slot and ownership

- A player has one active tool slot. It references a specific, uniquely identified item instance in that player's personal inventory; it is not a copy or a transfer of ownership.
- The item continues to occupy its inventory slot and count toward its mass and volume limits. A newly created player starts with an empty active slot.
- Only individual items in the existing `TOOL` category are eligible. The built-in catalog contains the iron pickaxe and shovel; no additional category is introduced.
- Equipping another eligible instance replaces the active reference; both items remain in the personal inventory. Unequipping clears the reference without moving the item.
- A successful removal or transfer of the equipped instance automatically unequips it atomically with that operation. If the operation fails, the item and equipment remain unchanged. This rule also applies to such operations when they are introduced or supported; it does not authorize implementing new transfer or deletion features in M8a.

## Modes and player lifecycle

- The selection belongs to the player and survives switching between `PLAYER` and `SANDBOX`. It does not affect sandbox editing tools.
- When the player is removed, the player's slot disappears with that player; a new player starts with an empty slot. Existing player-removal and inventory ownership contracts remain in force.

## Interaction and presentation

- In the player's personal inventory, select a tool instance and use an Equip action; an equipped instance has an indication and an Unequip action. Selection and actions apply only to eligible instances in the player's personal inventory.
- In PLAYER, while the inventory is closed, the upper-right HUD shows ACTIVE TOOL with its icon and name, or None. It is independent of F3 and hidden in SANDBOX. In the personal inventory, Equip / Unequip acts on the selected instance; E marks the equipped cell independently of selection.
- Do not draw the equipped tool in the player's hands in M8a. A future tool carousel is a way to select the same single active slot, not extra simultaneously active slots or copies; its controls, positions and handling of removed items remain undecided and it is not part of M8a.

## Persistence and validation

- Save the active item ID with player data, or save an empty slot. On load, validate that the referenced instance is present in that player's personal inventory and is an eligible tool.
- Reject invalid references safely without changing the current world or damaging the save file. Preserve identity and inventory ownership; do not create a replacement instance.
- Save-format evolution follows the repository's Pre-Alpha policy. Migration or compatibility with historical versions is not mandatory unless specifically requested in the BUILD specification.
- MSIM v10 appends a big-endian signed 64-bit active instance ID after the player inventory; zero denotes empty. Readers retain v2–v9 support and load their slot empty. Nonzero references must resolve to an individual TOOL in the player's inventory. CRC32, atomic path replacement and pre-publication validation remain in force.

## Out of scope and open decisions

- Existing mining remains unchanged whether the slot is empty or occupied. Tool requirements and their effect on mining and collection are for M8b; wear is for M8c. No tool-in-hand rendering, carousel, crafting or repair is authorized here.
- Future removal and transfer operations must clear an active reference atomically only on success. Existing `removeInstance` does so; failed removals do not change it.

## Verification

On Windows with the process-local Corretto 25 environment specified in `AGENTS.md`, focused `ActiveToolTest`, `InventoryPanelTest`, `PlayerMiningInputTest`, `PlayerPersistenceV9Test`, `PlayerInventoryTest`, `OreContentTest` and `PhysicalExtractionTest` passed. The first full run reported two v9 version expectations; they were updated to v10 without weakening their other assertions. The subsequent `.\gradlew.bat test build compileGpuBridgeJava` passed. No GUI or benchmark was run by the agent.

The user reported **5/5 PASS** for the abbreviated manual cases on 4×4 using Native GPU World, including resize. Java2D and GPU Bridge were not manually checked; the user considered those checks unnecessary. This result does not establish manual acceptance on those backends.
