# Active Maces

**Scarcity, anti-dupe, combat balance and a 100% in-game configurable control panel for Maces on PaperMC 1.21.4+.**

Active Maces turns the Mace into a tracked, serialized legendary item. Every mace receives a unique UUID, live stat lore, server-wide caps and first-come enchantment quotas. The instant the configured legendary slots fill, the **Ascension Purge** shatters every lesser mace. Everything — rules, messages, command blocks, recipes, tracked maces, dropped maces and presets — is configured live inside a polished **54-slot (6×9) Double-Chest GUI** with `/activemaces`, without ever editing `config.yml` by hand.

> Built against **Paper API 1.21.4** on **Java 21**. Uses dynamic material lookup and entity-type string checks for 1.21.9+ / 26.x content such as wooden shelves, copper chests and copper golems, so the jar never crashes on older builds.

---

## Highlights

- **One command, one 6×9 interface**: `/activemaces` (`/am`, `/maces`, `/activemace`) opens the Admin Dashboard for operators, or the read-only **Player Mace Codex** for everyone else.
- **Zero mandatory dependencies**: custom Double-Chest GUI engine, chat-input prompt system, SQLite persistence, combat tagger, Discord webhook client and statistics are all built in.
- **Lazy, offline-safe revocation**: offline `.dat` files are never edited. Revoked, destroyed and expired maces are withheld lazily the next time they are seen, while loaded copies are removed immediately.
- **Live duplicate UUID detection**: two stacks presenting the same `mace_uuid` trigger immediate removal, an audit entry, an OP alert and an optional Discord alert.
- **First-come enchantment quotas**: each mace enchant has a server-wide claim limit and level cap. Filled enchants lock across enchanting tables, anvils, grindstones, villagers, loot and book combining.
- **Ascension Purge**: when every trigger enchant quota is full, every non-trigger Active Mace is revoked in one tick — online inventories, ender chests, loaded containers, item frames, armor stands and dropped items.
- **Five storage policy presets + full granular toggles**: from strict carry-only to unrestricted, with hopper/dropper/crafter/bundle/shulker/frame/stand/shelf/copper-chest/minecart/chest-boat/llama guards and per-command blocking while carrying a mace.
- **Deep PvP balance**: multipliers, hard hit cap, anti-one-shot hearts floor, Breach bypass cap, Totem overflow cap, fall-damage physics, AoE knockback, shield disable, persistent native cooldowns, anti-Elytra/Riptide swaps, anti-Wind-Burst loops and WorldGuard region controls.
- **Live editing ergonomics**: numeric click/shift/Q/middle-click chat input, enum cycles, clickable `[Cancel]`, automatic reopening of the exact menu and page, consistent audio feedback, debounced async config writes.
- **SQLite persistence**: `tracked_maces`, `audit_log` and `custom_presets` in `plugins/ActiveMaces/data.db`, plus one-click `VACUUM INTO` snapshots.
- **Optional soft hooks**: PlaceholderAPI, WorldGuard, CombatLogX and Vault are detected at runtime and never required.

---

## Installation

1. Drop `ActiveMaces-1.0.0.jar` into your server's `plugins/` folder.
2. Start **Paper** or **Purpur** 1.21.4+ on **Java 21**.
3. Run `/am` in-game as an operator.
4. Everything starts with the **Strict 2-Mace Ascension Purge** ruleset:
   - 2 maces total, 4 plain maces, 1 per player
   - 1 Density + 1 Breach trigger the Ascension Purge
   - `INVENTORY_ONLY` storage, maces drop on death, `/ec`, `/pv`, `/ah` and other stash/teleport commands blocked while carrying
   - 20 HP hard hit cap, 1.0-heart leave-target floor, 6s smash cooldown
   - Custom 3×3 recipe replacing the vanilla recipe

No other plugin is required.

---

## Controls Inside the 6×9 GUI

| Control | Action |
|---|---|
| **Boolean toggle** | Left-Click flips immediately |
| **Number** | Left-Click `+step` · Right-Click `-step` · Shift = fast step (`+5` / `+1.0`) · **Q** = reset default / toggle `-1` (Unlimited) · **Middle-Click** = type an exact value in chat |
| **Cycle / Enum** | Left-Click forward · Right-Click backward · active choice marked `▸` |
| **Text / Template / Command** | Click → type in chat → `[Cancel]` is clickable → menu and page reopen automatically |
| **List editors** | `+ Add Entry` via chat · Left-Click an entry to remove it |
| **Save & Reload** | Footer `52`: Left-Click force-saves `config.yml`; Shift + Right-Click reloads from disk and applies live |
| **Reset category** | Footer `47` on category menus: Shift + Left-Click then confirm in the 54-slot modal |

Every screen uses the same layout: styled header bar (slots 0–8, banner at 4), framed 4×7 content canvas (9–44) and navigation footer (45–53).

---

## Complete GUI Map

| # | Menu | What it controls |
|---|---|---|
| 1 | **Main Dashboard** (`MainHubMenu`) | Live server banner + 10 centered category tiles. Footer Back previews the Player Codex; footer 47 opens Presets & System. |
| 2 | **Scarcity & Ascension Purge** (`ScarcityMenu`) | Global cap, plain cap, per-player cap, 1-by-1 crafting, global craft cooldown, untracked/creative policies, bypass permission toggle, purge master toggle, 9 trigger-enchant toggles, Heavy Core refund, 2-step Manual Purge Now. |
| 3 | **Enchantment Quotas & Level Caps** (`EnchantmentsMenu`) | Master enchanting toggle, Wind Burst + damage combo rule, Curse block, Mending repair, Breeze Rod repair, mace combining, grindstone policy, loot stripping, villager trade enforcement, plus a quota card and a max-level card for all 9 enchants. |
| 4 | **Storage Modes & Command Blocks** (`StorageMenu`) | Five one-click policy selectors, 17 granular container/entity toggles (including 1.21.9+ shelves and copper chests), 4 workstation whitelist toggles, 5 mob pickup guards, Blocked Commands Manager. |
| 5 | **Death, Drops & Expiry** (`DeathExpiryMenu`) | On-death policy, keepInventory override, Void-spite toggle and mode, dropped glow and color, pickup cooldown, fire/lava immunity, custom despawn timer, combat-log drop, combat tag duration, inactivity expiry hours/action, anti-dupe toggle. |
| 6 | **Combat, Damage, Fall & Cooldowns** (`CombatMenu`) | PvP toggle, base/PvP/PvE multipliers, hard hit cap, anti-one-shot floor, Breach armor bypass cap, Totem overflow toggle/cap, min/max fall distance, fall-damage reduction, AoE knockback multiplier/radius, shield disable toggle/seconds, mace cooldown/scope/ActionBar, Wind Charge cooldown + mace-only toggle, Ender Pearl penalty, Disabled Combat Worlds manager. |
| 7 | **Durability, Offhand & Combo Counters** (`BalanceExtrasMenu`) | Indestructible maces, smash durability cost, block-breaking guard, anti-Elytra/anti-Riptide toggles + windows, anti-Wind-Burst loop toggle/bounces/cooldown, offhand mace block, Totem/Shield offhand block, WorldGuard flag toggle, flag name editor and region blacklist manager. |
| 8 | **Recipe, Vaults & Ritual** (`RecipeRitualMenu`, 2 pages) | Page 1: click/drag-paint a real 3×3 template grid, result preview, Save, Clear, Load Vanilla, custom/vanilla recipe toggles, ritual toggle. Page 2: Heavy Core cap, capped vault drop block, fallback reward, Ominous Vault Heavy Core chance override, ritual duration/coords/lightning/cancel settings, Disabled Crafting Worlds manager. |
| 9 | **Holder Effects, Tracking & Bounties** (`EffectsBountyMenu`, paginated) | Carried vs held scope, Glowing/Speed/Slowness/Strength/Weakness/Resistance/Health Boost/Max Health modifier, colored nametag + four tier colors, join/leave and ownership announcements + template, `/am track` mode/interval/fuzz/cross-dimension/no-signal message, periodic coordinate broadcast + template, BossBar mode/range/color/title/progress, Vault or item bounties with streak scaling. |
| 10 | **Broadcasts, Aesthetics & Discord** (`NotificationsMenu` + editors) | 9 event cards, each opening an editor for Chat/Title/Sound/Lightning/Discord toggles and three MiniMessage templates; Appearance & FX editor for display name, live stat lore, tier badges, CustomModelData, smash particle/sound/pitch and lethal lightning; Discord editor with URL, username, avatar, and **Send Test Webhook**; global message prefix editor. |
| 11 | **Active & Dropped Maces Registry** (`RegistryMenu`, `MaceInspectorMenu`, `AuditLogMenu`) | Persistent tabs `ACTIVE`, `DROPPED IN WORLD`, `REVOKED / EXPIRED`, `DESTROYED`, `ALL`, plus `View Audit Log`. Left-Click teleports, Right-Click opens the Inspector (record, history, strip enchants, change owner, mint replacement, teleport, revoke), Shift+Right-Click opens the 2-step Confirm Revoke modal. Paginated Audit Log browser. |
| 12 | **Presets & System** (`PresetsSystemMenu`) | Five built-in presets with confirmation, custom snapshot save/apply/delete via SQLite, SQLite snapshot export, and the Player Read-Only Codex toggle. |

**Extra 6×9 screens:** Confirm modal, read-only Player Codex (and admin preview), per-event Notification editor, Appearance & Smash FX editor, Discord editor, and reusable list editors.

---

## Commands & Permissions

### Commands

| Command | Description | Permission |
|---|---|---|
| `/activemaces` | Opens the Admin Dashboard if allowed, otherwise the Player Codex. | `activemaces.admin` / `activemaces.status` |
| `/am gui` | Opens the Admin 6×9 Dashboard. | `activemaces.admin` (or `activemaces.admin.gui`) |
| `/am status` | Chat summary: active maces, remaining slots, claimed quotas, legendary lock. | `activemaces.status` |
| `/am track` | Gives/updates the Mace Locator compass and/or enables the ActionBar radar. | `activemaces.track` |
| `/am list` | Chat list of Active Maces. | `activemaces.admin` (or `.list`) |
| `/am dropped` | Chat list of maces currently dropped in the world with coordinates. | `activemaces.admin` (or `.list`) |
| `/am give <player> [plain\|density\|breach\|wind_burst] [--bypass]` | Mints a properly tracked mace. Without `--bypass`, caps and quotas apply. Target must be online. | `activemaces.admin` (or `.give`) |
| `/am revoke <serial\|uuid\|player>` | Revokes a mace (or every mace owned by a player) and frees its slot/claims immediately. | `activemaces.admin` (or `.revoke`) |
| `/am purge` | Manually triggers the Ascension Purge. | `activemaces.admin` (or `.purge`) |
| `/am preset <name>` | Applies a built-in ID/title or a custom preset name. | `activemaces.admin` (or `.preset`) |
| `/am reload` | Reloads `config.yml`, recipe, hooks, effects and open GUIs live. | `activemaces.admin` (or `.reload`) |

Aliases: `/am`, `/maces`, `/activemace`. Full tab completion is included.

### Permissions

| Permission | Default | Purpose |
|---|---|---|
| `activemaces.admin` | OP | Parent of every admin child node and `activemaces.bypass`. |
| `activemaces.admin.gui` / `.give` / `.revoke` / `.purge` / `.preset` / `.reload` / `.list` | OP | Granular admin subcommands. |
| `activemaces.status` | Everyone | `/am status` and the Player Codex. |
| `activemaces.track` | Everyone | `/am track` locator compass / radar. |
| `activemaces.bypass` | OP (configurable) | While `allow-bypass-permission: true`, bypasses scarcity caps, quota locks, crafting lock/cooldown, storage restrictions and tracking cap checks. `--bypass` is still required to make `/am give` exceed caps. |

---

## PlaceholderAPI Expansion (`activemaces`)

| Placeholder | Returns |
|---|---|
| `%activemaces_active%` | Number of active maces |
| `%activemaces_max%` | Total cap, or `unlimited` |
| `%activemaces_remaining%` | Remaining global slots, or `unlimited` |
| `%activemaces_density_claimed%` / `%activemaces_density_max%` | Density claims / quota |
| `%activemaces_breach_claimed%` / `%activemaces_breach_max%` | Breach claims / quota |
| `%activemaces_windburst_claimed%` / `%activemaces_windburst_max%` | Wind Burst claims / quota |
| `%activemaces_holder_density%` | Holder name of the first Density mace, or `None` |
| `%activemaces_holder_breach%` | Holder name of the first Breach mace, or `None` |
| `%activemaces_purge_triggered%` | `true` while all trigger quotas are full and the legendary lock is active |
| `%activemaces_player_carrying%` | `true` if the player-specific request target carries an Active Mace |
| `%activemaces_storage_mode%` | Current storage policy enum (`INVENTORY_ONLY`, …) |

Bonus placeholders: `%activemaces_plain_active%`, `%activemaces_plain_max%`.

---

## Feature Reference

### 1. Identity, Anti-Dupe & Lazy Revocation

Every legitimate mace is tagged in its `PersistentDataContainer`:

- `activemaces:mace_uuid` — UUID string
- `activemaces:serial` — integer serial (`#1`, `#2`, …)
- `activemaces:kills`, `activemaces:best_smash`, `activemaces:forger` — live PDC stats

`MaceTracker` keeps an in-memory presence map of every active `mace_uuid` (player inventory slot, ender chest slot, loaded container slot, dropped Item entity, frame or armor stand). If a second physical stack presents the same UUID while the first is still alive, the duplicate is removed, audited as `DUPE_DETECTED`, reported to online OPs and forwarded to Discord if enabled.

Revoked / expired / destroyed maces are:

1. Removed immediately from online players (inventory, cursor, ender chest, open container), loaded containers, dropped items, item frames and armor stands.
2. Recorded in SQLite with the new state.
3. Removed lazily when an offline copy is next scanned on join, inventory open/click, item held, swap, pickup, chunk load, etc.

Offline player `.dat` files are **never** modified. For offline `DROP_AT_LAST_LOCATION` inactivity expiry, a same-UUID copy is dropped at the recorded location and the stale offline inventory copy is removed as a duplicate on the holder's next login.

`untracked-mace-policy` handles creative / `/give` / legacy untracked maces: `REGISTER_IF_SPACE`, `DELETE`, `STRIP_ENCHANTS` or `IGNORE`. `track-creative-and-command-maces` and `allow-bypass-permission` refine that behaviour.

### 2. Scarcity, Enchant Quotas & Ascension Purge

- **Global cap**: `-1` unlimited, `0` creation disabled, `X` maximum.
- **Plain cap**: separate `-1` / `0` / `X` limit for zero-claim maces.
- **Per-player cap**: `-1` / `0` / `X` active maces owned.
- **One-by-one crafting**: shift-click bulk mace crafting is cancelled and pending-click reservations close same-tick races between players.
- **Global craft cooldown**: after a `DESTROYED` mace, forging is blocked for the configured seconds (persisted from the latest `MACE_DESTROYED` audit timestamp across restarts).
- **Per-enchant quotas**: `-1` unlimited, `0` banned, `X` only X Active Maces may claim it. First claim locks the enchant server-wide as soon as the quota fills.
- **Level caps**: per-enchant maximum level; generated books/loot over the cap are stripped or rejected.

**Ascension Purge exact flow**

1. Every `trigger-enchants` entry must have a finite quota `> 0` and be full (`claimed >= quota`).
2. The instant that becomes true — or when a non-trigger mace is otherwise created/seen while all triggers are full — every Active Mace that does **not** claim a trigger enchant is marked `REVOKED` and purged immediately from loaded locations; offline copies are lazily withheld.
3. If `refund-heavy-core-on-purge` is true, one Heavy Core drops for each shattered mace; otherwise Heavy Cores are burned.
4. Ascension Purge notification fires (chat, title, sound, optional cosmetic lightning, optional Discord).
5. Crafting is locked while all trigger quotas remain full. Destroying, expiring or revoking any trigger mace immediately frees its quota and reopens crafting.

**Destruction detection**: permanent item loss via lava/fire/cactus/explosion (`EntityDamageEvent` on Item), item despawn timer, `PlayerItemBreakEvent`, extra smash durability wear and `/am revoke` all mark the mace `DESTROYED`, free global + enchant slots and notify players.

### 3. Storage Modes & Anti-Hoarding

| Policy | Effective storage |
|---|---|
| `INVENTORY_ONLY` | Inventory/hotbar only. All container/entity toggles OFF. |
| `ENDER_CHEST_ONLY` | Personal inventory + personal Ender Chest. |
| `WORLD_CHESTS_ONLY` | Normal, trapped and copper chests + barrels. Ender Chests, shulkers, bundles, etc. blocked. |
| `UNRESTRICTED` | Every supported container enabled. |
| `CUSTOM` | Uses the individual toggles. Editing any granular toggle switches the policy to `CUSTOM`. |

Granular coverage: Ender Chests, Shulker Boxes (including moving a Shulker that contains a Mace), Bundles, Chests, Trapped Chests, Copper Chests (1.21.9+), Barrels, Hoppers, Droppers/Dispensers, Auto-Crafters (plus Heavy Core insertion and `CrafterCraftEvent`), Item/Glow Item Frames, Armor Stands, Decorated Pots, Wooden Shelves (1.21.9+), Minecarts, Chest Boats and Donkey/Mule/Llama inventories. Workstations (Anvil, Enchanting Table, Grindstone, Smithing Table) are independently whitelisted. Mob pickup can be blocked for Zombies, Piglins, Foxes, Allays and Copper Golems (1.21.9+).

Guard paths include `InventoryOpenEvent`, `InventoryClickEvent` (normal, shift `MOVE_TO_OTHER_INVENTORY`, `HOTBAR_SWAP`/number key, offhand swap, collect-to-cursor), `InventoryDragEvent`, `InventoryMoveItemEvent`, `PlayerInteractEvent`, `PlayerInteractEntityEvent`, `BlockPlaceEvent`, `EntityPickupItemEvent`, `CrafterCraftEvent` and `PlayerCommandPreprocessEvent`.

`blocked-commands-while-carrying` defaults to `/ec`, `/enderchest`, `/pv`, `/playervault`, `/vault`, `/ah`, `/auction`, `/trade`, `/backpack`, `/bp`, `/tpa`, `/home`, `/spawn`, `/warp`. Namespaced commands (such as `essentials:ec`) are normalized and matched. `/am` itself always remains usable.

### 4. Death, Dropped Maces & Inactivity

- `on-death-policy`: `DROP`, `KEEP`, `DELETE_AND_FREE_SLOT`, `DIRECT_TO_KILLER`.
  - `DROP` respects `keepInventory` unless `override-keep-inventory` is ON; when overriding, only maces are forced to drop while other items stay safely in the inventory.
  - `DIRECT_TO_KILLER` extracts the mace straight into the killer's inventory (or drops at the killer's feet if full), stopping void/lava griefing.
- `prevent-void-spite-drop`: transfers to the last PvP attacker within 15 seconds (`TRANSFER_OR_BOUNCE`) or bounces to the nearest safe solid block. Works on void deaths, drops near/in the void, and dropped Item entities taking void damage.
- Dropped maces: scoreboard team glow color, pickup cooldown for the dropper, fire/lava/cactus/explosion immunity toggle, custom despawn timer (`-1` never, `300` vanilla, or custom seconds), and coordinates kept in sync with the moving Item entity.
- `combat-log-drop`: lightweight PvP tagger (`combat-tag-seconds`) plus optional CombatLogX detection. Quitting while tagged drops carried Active Maces.
- Inactivity expiry: hours + `REVOKE_AND_FREE_SLOT` or `DROP_AT_LAST_LOCATION`.

### 5. Combat, Movement, Durability & World Rules

- Damage: `disable-pvp-damage`, base/PvP/PvE multipliers, `hard-max-damage-cap`, `leave-target-min-hearts`, `breach-armor-bypass-cap-percent`, `prevent-totem-bypass-overflow` + `totem-overflow-damage-cap`.
- Smash physics: `min-fall-distance-for-smash`, `max-fall-distance-counted` (removes vanilla fall bonus above the cap), `fall-damage-reduction-on-smash-percent`, `aoe-knockback-multiplier` and radius, shield disable toggle/seconds, smash FX, lethal cosmetic lightning.
- Cooldowns: native `Player.setCooldown(Material.MACE, ticks)` with scope `SMASH_ONLY`, `PVP_HITS_ONLY` or `ALL_HITS`, optional ActionBar countdown. Wind Charge cooldown (+ mace-only toggle) and Ender Pearl cooldown penalty while carrying.
- Anti-swap: Elytra lock after mace combat (`EntityToggleGlideEvent`), Riptide lock (`PlayerRiptideEvent`), Wind Burst bounce limiter + clamp + cooldown.
- Durability: `indestructible-maces`, extra smash wear (`smash-durability-cost`, 1 = vanilla), `disable-mace-block-breaking`.
- Offhand: `block-offhand-mace`, `block-totem-or-shield-in-offhand-while-wielding`.
- Worlds: `disabled-crafting-worlds`, `disabled-combat-worlds`, WorldGuard custom StateFlag `allow-active-mace` (configurable name) and region ID blacklist.

### 6. Acquisition, Recipe, Vaults & Forging Ritual

- Heavy Core cap counted across online inventories, ender chests, dropped items and loaded container inventories.
- Vault loot: capped Heavy Cores are replaced by `vault-fallback-reward` (`MATERIAL` or `MATERIAL:AMOUNT`, or `NONE`) when blocking is ON. Ominous vault loot can override the Heavy Core chance (`-1` vanilla, `0.0–1.0`); vault display items mirror the rule.
- 3×3 custom recipe: click a grid slot with an item on your cursor to copy its material (the cursor item is never consumed), drag across slots to paint, right-click to clear. Save force-writes `config.yml` and re-registers `activemaces:custom_mace` live. `disable-vanilla-recipe` removes `minecraft:mace`.
- Optional Forging Ritual: crafting a mace starts a timed ritual with escrowed ingredients. Broadcasts approximate coordinates (rounded to ±100 blocks), cosmetic lightning, progress ActionBar, cancel on damage/death/disconnect with ingredient refund, completion mints the tracked mace (or refunds if no slot remains).

### 7. Holder Presence, Hype, Tracking & Bounties

- Passive potion effects while carrying or holding: Glowing, Speed, Slowness, Strength, Weakness, Resistance, Health Boost, plus a direct Max Health modifier in hearts (negative cursed trade-off or positive buff).
- Tier-colored nametag/tab name for Plain, Density, Breach and Wind Burst holders.
- Join/leave and ownership-transfer broadcasts with editable MiniMessage templates.
- `/am track`: locator compass (lodestone-targeted, untracked) and/or ActionBar radar; deterministic ± fuzz radius rotating every five minutes; cross-dimension toggle; no-signal message.
- BossBar global or proximity mode, color/range/title/progress.
- Periodic fuzzed coordinate broadcast every X minutes.
- Kill/streak tracking per mace and optional bounty for killing a Mace holder: Vault money or item reward, scaling per streak, with max item cap.

### 8. Notifications, Aesthetics & Discord

Each event supports Chat, Title, Sound, Lightning and Discord toggles plus Chat/Title/Discord templates:

`FORGED`, `ENCHANT_CLAIMED`, `ASCENSION_PURGE`, `DESTROYED`, `STOLEN_ON_KILL`, `HOLDER_JOIN_LEAVE`, `EXPIRED`, `DUPE_ALERT`, `BOUNTY_CLAIMED`.

- Templates are MiniMessage; `{prefix}` is trusted config MiniMessage, while all event values are escaped to prevent tag injection.
- Placeholders include `{prefix}`, `{summary}`, `{player}`, `{tier}`, `{serial}`, `{victim}`, `{enchant}`, `{level}`, `{claimed}`, `{quota}`, `{reward}`, `{purged}`, `{survivors}`, `{reason}`, `{action}`, etc.
- Discord delivery uses Java 21 `java.net.http.HttpClient` asynchronously; only `https://discord.com/api/webhooks/...` style URLs are accepted. Discord messages strip MiniMessage tags and support Markdown + `{summary}`.
- Item display name and live stat lore are MiniMessage templates using `{serial}`, `{tier}`, `{tier_badge}`, `{forger}`, `{holder}`, `{kills}`, `{kill_streak}`, `{best_smash}`, `{enchants}`, `{uuid_short}` and `{state}`. Per-tier badges and CustomModelData are configurable.
- Smash FX: particle type/count, sound key/pitch and lethal-smash cosmetic lightning.

---

## Built-in Presets

| Preset | Summary |
|---|---|
| **Strict 2-Mace Ascension Purge** | Total 2, plain 4, per-player 1; 1 Density + 1 Breach trigger purge; `INVENTORY_ONLY`; `DROP` death with keepInventory override; default blocked commands including `/ec`, `/pv`, `/ah`. |
| **4 Plain Maces Only** | Total 4, plain 4, per-player 1; enchanting OFF; `WORLD_CHESTS_ONLY`; purge OFF. |
| **OneMace Hardcore SMP** | Total 1, plain 1, per-player 1; `INVENTORY_ONLY`; Glowing ON; Locator Compass + ActionBar ON; dropped glow ON; item bounty ON (5 Diamonds + 2/streak, max 64). |
| **Balanced Competitive SMP** | Total 3, quotas 1 Density / 1 Breach / 1 Wind Burst, purge OFF; hard cap 20 HP, leave floor 1.0 heart, 6s smash cooldown, anti-Elytra ON, fall reduction 100%; `ENDER_CHEST_ONLY`; third-party stash commands blocked (Ender Chest commands allowed). |
| **Vanilla+ PvP Balance Only** | Unlimited maces and quotas, vanilla recipe restored, unrestricted storage, death/drop/inactivity protections OFF; keeps combat/cooldown/durability balance (4s smash cooldown, 2× smash wear, anti-swap windows). |

Built-in presets reset gameplay sections to defaults and then apply their ruleset. **Notifications, Discord/webhook settings and templates are preserved.** Custom presets saved in the GUI capture the entire config snapshot.

---

## Configuration & Data

| Path | Purpose |
|---|---|
| `plugins/ActiveMaces/config.yml` | Fully commented default file in the jar. At runtime it is rewritten atomically (temp file + move) after debounced async saves. |
| `plugins/ActiveMaces/data.db` | SQLite database (bundled `sqlite-jdbc`, native drivers shaded). |
| `plugins/ActiveMaces/backups/activemaces-snapshot-YYYYMMDD-HHmmss.db` | One-click SQLite `VACUUM INTO` snapshots. |

### SQLite Schema

`tracked_maces`: `mace_uuid`, `serial_number`, `state`, `enchant_claims`, `holder_uuid`, `holder_name`, `location_type`, `last_world`, `last_x`, `last_y`, `last_z`, `kills`, `kill_streak`, `max_smash_damage`, `forger_uuid`, `forger_name`, `created_at`, `last_seen_at`, plus two lazy-offline extension flags `expiry_drop_pending` and `pending_strip`.

`audit_log`: `id`, `timestamp`, `event_type`, `actor`, `mace_uuid`, `details`.

`custom_presets`: `name`, `yaml`, `created_at`, `updated_at`.

---

## Optional Soft Hooks

| Plugin | Behaviour when present | Behaviour when absent |
|---|---|---|
| **PlaceholderAPI** | Registers the `activemaces` expansion and resolves PAPI placeholders in notifications. | Placeholders are simply skipped. |
| **WorldGuard** | Registers/uses the custom `StateFlag` (default `allow-active-mace`) and checks region blacklist; `DENY` or blacklisted region blocks Active Mace combat. | Region rules are skipped; everything else works. |
| **CombatLogX** | Consulted as an additional combat-tag source for combat-log drops. | Built-in lightweight tagger handles combat-log drops. |
| **Vault** | Enables `VAULT_MONEY` bounty payouts. | Item bounties work with zero dependencies; Vault money mode reports that no economy is available. |

Hooks use runtime reflection (except PlaceholderAPI's expansion API, which is an optional compile-time dependency) and fail soft.

---

## Building From Source

Requirements: **JDK 21**.

```bash
./gradlew build
# Windows: gradlew.bat build
```

The self-contained plugin jar is written to `build/libs/ActiveMaces-1.0.0.jar` (SQLite JDBC and native drivers bundled; Paper supplies slf4j).

```bash
./gradlew clean build
```

---

## Verification

The plugin was built and exercised against a real **Paper 1.21.4 build 232** server with a scripted Minecraft client in addition to code review:

- **GUI suite — 74/74 checks:** all 10 dashboard tiles open 54-slot menus; 2-page recipe editor; pagination; storage policy switches and CUSTOM fallback; toggle, numeric chat input, invalid input re-prompt, [Cancel]; event/appearance/Discord submenus; presets right-click routing; Save & Reload; Codex preview and read-only footer.
- **Gameplay suite — 47/47 checks:** non-op Codex, permission denial, locator compass, `/am give` caps, `--bypass`, `status`, Registry tabs, Inspector + per-mace audit history, change-owner invalid/cancel re-prompt, Confirm modal cancel, live Codex cards, `/ec` command block for non-bypass carrier, dropped-mace registry coordinates, pickup cooldown then re-pickup, automatic Ascension Purge removing a bypass-minted plain mace, legendary lock reopening on revoke, player revoke, SQLite snapshot export, zero plugin exceptions.
- **Storage suite — 14/14 checks:** physical chest open blocked while carrying; `/pv` and `/ah` blocked; chest opens after revoke; shift-click `MOVE_TO_OTHER_INVENTORY`, `HOTBAR_SWAP` number key and cursor placement of a mace into a blocked chest all cancelled while the mace remains owned.
- **Preset suite — 9/9 checks:** GUI chat-input save of a custom preset, custom preset apply and delete confirmations, built-in preset apply confirmation and return to dashboard.
- **Death-drop regression:** killing a holder with a tracked mace produces the dropped-mace registry entry with no false duplicate alert.

Detailed notes are in [`docs/TESTING.md`](docs/TESTING.md).

Runtime test caveat: forward-compatible material/entity paths for 1.21.9+/26.x (wooden shelves, copper chests, copper golems) are implemented defensively and compile against 1.21.4; they were not executed on a 1.21.9+/26.x server in this environment.

---

## Design Notes & Limits

- **One mace = one active record.** Dropped maces keep their record and slot until picked up, destroyed, despawned or revoked. Graceful shutdown restores the vanilla recipe if the plugin had removed it.
- **Heavy Core cap** counts online inventory/ender chest contents, dropped items and loaded container inventories; it is not a full offline database scan.
- **Breach bypass cap** is applied as a damage-scaling approximation based on the victim's armor points and vanilla 15% armor-effectiveness reduction per Breach level.
- **Totem overflow** caps lethal overkill damage when a Totem is about to pop; `leave-target-min-hearts` is evaluated first.
- **Custom presets** include notification and webhook configuration; built-in presets intentionally preserve them.
- **`config.yml` comments:** the jar ships the fully commented reference file; runtime GUI saves rewrite the file atomically without comments. Re-copy from the jar to restore the reference comments.
- **WorldGuard flag name changes** re-register the hook live; old flag registrations in WorldGuard remain harmless until restart.

---

## License

MIT © 2026 chiragwastaken. See [`LICENSE`](LICENSE).
