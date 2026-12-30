# Verification Notes

Active Maces 1.0.0 was compiled with Gradle 9.8.2 on Temurin JDK 21 and loaded on a real **Paper 1.21.4 build 232** server (offline mode, superflat test world) with a scripted `mineflayer` 4.39.1 client. The test drivers live outside the plugin source tree and are not required at runtime.

## Build

```
> Task :compileJava
> Task :jar
> Task :build
BUILD SUCCESSFUL
```

Output: `build/libs/ActiveMaces-1.0.0.jar` (~14.7 MB, includes `org/sqlite/*` classes and native drivers).

The plugin loaded with zero optional plugins installed:

```
[ActiveMaces] Enabling ActiveMaces v1.0.0
[ActiveMaces] Optional hooks — PlaceholderAPI: no, Vault: no, WorldGuard: no, CombatLogX: no
[ActiveMaces] ActiveMaces enabled in ... ms — 0 active mace(s), storage mode Inventory Only.
```

## GUI Suite — 74 passed, 0 failed

Verified through real container packets and clicks:

- Main Hub opens as a 6-row chest window with live banner, 10 tiles, Save & Reload footer, Main Hub footer, Back Codex preview.
- Every tile opens a 54-slot menu with the expected banner:
  Scarcity, Enchantments, Storage, Death & Drops, Combat, Balance Extras, Recipe & Ritual, Holder Effects, Notifications, Registry.
- Recipe & Ritual: page 1 draws the 3×3 grid and Save Recipe control; Next Page shows page 2 with Heavy Core Max Cap; Previous Page returns to the editor.
- Effects menu paginates to page 2 and back.
- Storage: `INVENTORY_ONLY` active by default, switching to `ENDER_CHEST_ONLY`, editing a granular toggle switches policy to `CUSTOM`, restoring `INVENTORY_ONLY` resets toggles.
- Scarcity: toggle ON → OFF → ON via Left-Click; Middle-Click closes GUI for chat input; typing `5` sets Max Total Maces to 5 and reopens the same menu; restoring `2`; invalid `not-a-number` is rejected and the next valid value reopens the menu.
- Enchantments: master Allow Enchanting toggle; Density quota and max-level cards at their computed slots.
- Notifications hub → Forged event editor (Discord toggle), Appearance & FX editor (Stat Lore toggle), Discord webhook editor, each returning via Back.
- Right-click Registry tile opens Presets & System; footer Main Hub returns.
- Save & Reload left-click, right-click, and Shift+Right-Click reload path.
- Main Hub Back opens read-only Player Codex preview with `Read-Only View` footer; Codex Back returns to admin dashboard.

## Gameplay Suite — 47 passed, 0 failed

- Non-op `/am` opens Player Codex; `/am gui` denied with permission message; `/am track` gives the Mace Locator compass.
- `/am give Tester density` mints Density Mace #1 with live display name and stat lore.
- `/am give Tester breach` without `--bypass` is denied by per-player cap (`you already hold the maximum of 1 mace`).
- `/am give Tester breach --bypass` mints Breach Mace #2; status shows 2 active and Legendary lock ACTIVE.
- Registry tabs/records; Right-Click opens Mace Inspector #1 with audit history; Change Owner chat prompt rejects same owner and stays pending; `cancel` reopens Inspector; Back returns to Registry.
- Shift+Right-Click on a registry row opens the Confirm Revoke modal; Cancel returns without revoking.
- Deopped player `/am` opens Codex showing 2 active maces and both active mace cards.
- `/ec` is blocked for a non-bypass carrier (no unknown-command error reaches the player); `/am status` still works while carrying.
- Dropping Density Mace #1 registers `DROPPED`; `/am dropped` lists it; after the 3s pickup cooldown and walking onto it, the player picks it back up.
- `am give Tester plain --bypass` triggers automatic Ascension Purge at the exact moment both triggers are full; plain mace #3 is revoked and removed from the online holder; broadcast appears in log.
- `am revoke #1` removes the Density mace from the online inventory, frees Density quota and reopens the Legendary lock.
- `am revoke Tester` revokes remaining owned maces; final status shows 0 active maces.
- Presets & System → Export SQLite Snapshot creates a `.db` backup via `VACUUM INTO`.
- Zero unexpected plugin exceptions in the server log.

## Storage Suite — 14 passed, 0 failed

Non-op player carrying a Density mace under `INVENTORY_ONLY`:

- Physical chest placed next to player cannot be opened while carrying the mace.
- `/pv` and `/ah` do not reach the server as unknown commands while carrying.
- After console revoke, the same chest opens normally.
- While the chest remains open, a mace is added to the player's inventory:
  - Shift-click (`MOVE_TO_OTHER_INVENTORY`) into the chest is cancelled and the mace remains in player inventory.
  - Number-key `HOTBAR_SWAP` into the chest is cancelled.
  - Normal click placement of a cursor-held mace into the chest is cancelled.
  - Closing the chest leaves the mace owned by the player.
- Zero unexpected plugin exceptions.

## Preset Suite — 9 passed, 0 failed

- Saving a custom preset via chat input ("My Test Preset") stores it in SQLite and reopens Presets & System with the new card.
- Custom preset card opens the confirmation modal; Confirm applies and returns to Presets & System.
- Shift+Right-Click opens delete confirmation; Confirm removes the card.
- Built-in preset card opens confirmation; Confirm applies Strict 2-Mace Ascension Purge and returns to Presets & System; Main Hub remains reachable.

Console smoke test also applied all five built-in presets, `/am reload`, `/am purge`, `/am list`, `/am dropped`, `/am status`, `/am give` offline rejection and `/am revoke #999` without errors.

## Death Drop Regression

A holder with a tracked Density mace was killed by `/kill`. The death drop produced a `DROPPED` registry entry, stayed active, and emitted **no** false `DUPE_DETECTED` alert. (During testing this caught a real race where the victim's inventory still contained the mace while death-drop Item entities spawned; the death listener now retires the `PLAYER_INV` presence before spawn.)

## Not Runtime-Tested in This Environment

- 1.21.9+ / 26.x block and mob materials (shelves, copper chests, copper golems) — code paths use `Material.matchMaterial` fallbacks and entity-type string checks so they compile and run safely on 1.21.4.
- Optional hooks with the actual PlaceholderAPI, WorldGuard, CombatLogX and Vault jars installed (soft hooks fail closed and log if unavailable).
- Live Discord HTTP delivery (the async client, URL validation, payload builder and test button are implemented; no real webhook URL was used in tests).
- Automated in-game anvil/enchanting-table/villager loot scenarios and PvP damage-floor combat tests; these paths were verified by code review against the Paper 1.21.4 API.
