# Active Maces

**Scarcity, anti-dupe, combat balance and a 100% in-game configurable control panel for Maces — with a built-in self-update engine that replaces its own jar and restarts at the perfect zero-player window.**

Active Maces turns the Mace into a tracked, serialized legendary item. Every mace receives a unique UUID, live stat lore, server-wide caps and first-come enchantment quotas. The instant the configured legendary slots fill, the **Ascension Purge** shatters every lesser mace. Everything — rules, messages, command blocks, recipes, tracked maces, dropped maces, presets and updates — is configured live inside a polished **54-slot (6×9) Double-Chest GUI** with `/activemaces`, without editing `config.yml` by hand.

---

## Compatibility

| | |
|---|---|
| **Server software** | **Paper** and **Paper-compatible forks** such as Purpur, Pufferfish, Leaf, etc. (anything exposing the Paper API) |
| **Minecraft / Paper versions** | **1.21 through 26.4.x** — built against the **Paper API 1.21 baseline** for oldest compatibility and compile-checked against **Paper API 26.4.1** |
| **Runtime-verified versions** | Paper **1.21**, **1.21.1**, **1.21.3**, **1.21.4**, **1.21.5**, **1.21.8**, **1.21.11**, **26.1.2**, **26.2**, **26.3**, **26.4.1** |
| **Java** | Plugin bytecode targets **Java 21**. Use Java 21 on 1.21.x and the Java version required by your server on 26.x (Paper 26.x requires **Java 25**) |
| **Not supported** | Spigot/CraftBukkit (no Adventure/Paper events) and Folia (region-threaded scheduler is a different API) |

Compatibility is achieved by compiling against 1.21, reflecting renamed constants such as `Attribute.MAX_HEALTH` / `GENERIC_MAX_HEALTH`, dynamically registering events added after 1.21 (`VaultDisplayItemEvent`), and resolving post-1.21 blocks/mobs (wooden shelves, copper chests, copper golems) through `Material.matchMaterial` and entity-type string checks. `api-version` stays `1.21`, which Paper 26.4 accepts.

---

## Highlights

- **One command, one 6×9 interface**: `/activemaces` (`/am`, `/maces`, `/activemace`) opens the Admin Dashboard for operators, or the read-only **Player Mace Codex** for everyone else.
- **Zero mandatory dependencies**: custom Double-Chest GUI engine, chat-input prompt system, SQLite persistence, combat tagger, Discord webhook client and update engine are all built in.
- **Automatic self-update + smart restart**: checks the latest GitHub Release, downloads and cryptographically verifies the jar, validates `plugin.yml`, replaces the running plugin jar, and restarts immediately when 0 players are online — or waits for the next zero-player window when players are online.
- **Lazy, offline-safe revocation**: offline `.dat` files are never edited. Revoked, destroyed and expired maces are withheld lazily the next time they are seen, while loaded copies are removed immediately.
- **Live duplicate UUID detection**: two stacks presenting the same `mace_uuid` trigger immediate removal, an audit entry, an OP alert and an optional Discord alert.
- **First-come enchantment quotas**: each mace enchant has a server-wide claim limit and level cap. Filled enchants lock across enchanting tables, anvils, grindstones, villagers, loot and book combining.
- **Ascension Purge**: when every trigger enchant quota is full, every non-trigger Active Mace is revoked in one tick across online inventories, ender chests, loaded containers, frames, armor stands and drops.
- **Five storage policy presets + full granular toggles**, including hopper/dropper/crafter/bundle/shulker/frame/stand/shelf/copper-chest/minecart/chest-boat/llama guards and per-command blocking while carrying a mace.
- **Deep PvP balance**: multipliers, hard hit cap, anti-one-shot hearts floor, Breach bypass cap, Totem overflow cap, fall physics, AoE knockback, shield disable, persistent native cooldowns, anti-Elytra/Riptide/Wind-Burst loops and WorldGuard controls.
- **SQLite persistence**: `tracked_maces`, `audit_log` and `custom_presets` in `plugins/ActiveMaces/data.db`, plus one-click `VACUUM INTO` snapshots.

---

## Gallery

Real in-game screenshots of ActiveMaces 1.1.0 on Paper 1.21.11, captured at **1920x1080** with a real Minecraft 1.21.11 Java client. Every image is a raw F2 capture with a real item hovered; no pixels were edited and no AI image tools were used. F1 was used only to hide chat, the hotbar and the boss bar so the GUI and tooltip stay clean.

| | | |
|---|---|---|
| [![Command Center](gallery/01-command-center.png)](gallery/01-command-center.png)<br>**01 - Command Center** | [![Scarcity, Caps & Ascension Purge](gallery/02-scarcity-ascension.png)](gallery/02-scarcity-ascension.png)<br>**02 - Scarcity & Ascension Purge** | [![Enchantment Quotas](gallery/03-enchantment-quotas.png)](gallery/03-enchantment-quotas.png)<br>**03 - Enchantment Quotas** |
| [![Storage & Anti-Hoarding](gallery/04-storage-policy.png)](gallery/04-storage-policy.png)<br>**04 - Storage & Anti-Hoarding** | [![Combat, Damage, Fall & Cooldowns](gallery/05-combat-balance.png)](gallery/05-combat-balance.png)<br>**05 - Combat & Cooldowns** | [![Custom 3x3 Recipe & Forging Ritual](gallery/06-recipe-ritual.png)](gallery/06-recipe-ritual.png)<br>**06 - Recipe & Forging Ritual** |
| [![Tracked Maces Registry](gallery/07-registry.png)](gallery/07-registry.png)<br>**07 - Tracked Maces Registry** | [![Mace Inspector](gallery/08-mace-inspector.png)](gallery/08-mace-inspector.png)<br>**08 - Mace Inspector** | [![Two-Step Confirmation](gallery/09-confirm-revoke.png)](gallery/09-confirm-revoke.png)<br>**09 - Two-Step Confirmation** |
| [![Player Mace Codex](gallery/10-player-codex.png)](gallery/10-player-codex.png)<br>**10 - Player Mace Codex** | [![Presets & System](gallery/11-presets-system.png)](gallery/11-presets-system.png)<br>**11 - Presets & System** | [![Auto-Update & Empty-Server Restart](gallery/12-auto-update.png)](gallery/12-auto-update.png)<br>**12 - Auto-Update & Restart** |

Click any image for the full 1920x1080 PNG. Full-size screenshots with feature write-ups live in [`gallery/README.md`](gallery/README.md), and Modrinth titles, descriptions and alt text live in [`gallery/ALT_TEXT.md`](gallery/ALT_TEXT.md).

---

## Installation

1. Drop `ActiveMaces-1.2.0.jar` into your server's `plugins/` folder.
2. Start **Paper** or a Paper-compatible fork on the Java version it requires.
3. Run `/am` in-game as an operator, or `/am update status` from console.
4. Everything starts with the **Strict 2-Mace Ascension Purge** ruleset:
   - 2 maces total, 4 plain maces, 1 per player
   - 1 Density + 1 Breach trigger the Ascension Purge
   - `INVENTORY_ONLY` storage, maces drop on death, `/ec`, `/pv`, `/ah` and other stash/teleport commands blocked while carrying
   - 20 HP hard hit cap, 1.0-heart leave-target floor, 6s smash cooldown
   - Custom 3×3 recipe replacing the vanilla recipe

No other plugin is required.

---

## Automatic Updates & Empty-Server Restart

Active Maces can update itself from **GitHub Releases** without any external updater, panel plugin or manual jar replacement.

### How it works

1. **Check** — the update engine queries `https://api.github.com/repos/chiragwastaken/ActiveMaces/releases/latest` on the configured interval (default every 6 hours, 30s after startup). Only stable, non-draft releases count. An optional `feed-url` override supports mirrors, proxies or local update feeds.
2. **Download & verify** — if the release version is newer than the running plugin, the engine downloads the `ActiveMaces-*.jar` asset and verifies:
   - HTTP status and expected asset size
   - **SHA-256** against GitHub's asset digest (when the feed provides one)
   - The jar is a valid zip containing `plugin.yml` whose `name` is `ActiveMaces`, whose `main` class exists, and whose version matches the release tag (for example tag `v1.2.0` ↔ jar `1.2.0`)
3. **Stage** — the verified jar is stored in `plugins/ActiveMaces/update/pending/` with a `pending-update.yml` marker that survives restarts.
4. **Replace itself** — the running plugin resolves its own installed `plugins/ActiveMaces.jar` and replaces it with the staged jar, keeping the old jar in `plugins/ActiveMaces/update/backups/` (configurable). There is no plugin left beside the new one — the new jar takes its exact place.
5. **Restart at the perfect time**:
   - **Zero players online**: once the server has been empty for `empty-confirm-seconds` (default 10s) plus `restart-delay-seconds` (default 10s), the restart executes automatically. On startup with a staged update and zero players, this happens right after the confirm/delay windows.
   - **Players online**: the engine does nothing disruptive. It waits until the server naturally reaches **0 players**, starts the empty-window confirmation, and restarts only if the server stays empty for the whole confirm + countdown. If anyone joins during the countdown, the restart is cancelled and it waits again for the next empty window.
   - **Optional maintenance window**: enable `maintenance-window` to restrict automatic empty-server restarts to a local-time range such as `04:00–06:00` (overnight ranges supported). Forced restarts and manual `--force` ignore the window.
6. **Post-install** — the marker and pending jar are deleted, an `UPDATE_APPLIED` audit entry is written on the next startup, and the new version runs. If the new release is already current, it does not download or restart again.

### Replacing the jar safely

| Platform | Behaviour |
|---|---|
| **Linux / macOS (POSIX)** | The jar is replaced in place (`cp`/atomic copy while the JVM keeps its old inode open), then a tiny shell helper waits for the JVM to exit and relaunches it when a launch command is known. If in-place replacement is unavailable, a shell helper performs the swap after exit. |
| **Windows** | Windows locks the loaded jar. A generated PowerShell helper waits for the server PID to exit, moves the old jar to `update/backups/`, copies the staged jar to `plugins/ActiveMaces.jar`, removes the pending marker/jar, deletes itself, and launches the new server (when relaunch is enabled). |

Generated helpers and logs live in `plugins/ActiveMaces/update/` (`apply-update.ps1` / `.sh`, `restart-after-exit.*`, `apply-update.log`, `console.log`). The helper deletes itself after a successful swap. A five-minute retry backoff prevents failure loops.

### Restart modes

| Mode | Use it when | Behaviour |
|---|---|---|
| `AUTO` *(default)* | You launch the server directly with `java -jar paper.jar --nogui`, or a start script whose Java command is detectable | Swaps the jar and relaunches automatically using `restart-command` if set, otherwise the auto-detected current JVM launch line. If no launch line can be detected, it swaps the jar, stops cleanly and relies on your supervisor. |
| `SUPERVISOR` | Pterodactyl/Pelican, systemd, Docker, tmux scripts or any panel that auto-restarts the server process | Swaps the jar (in place on POSIX or via helper after exit on Windows), then stops cleanly so your platform starts the new jar. |
| `COMMAND` | You have a custom start command or script | Always runs `restart-command` after the swap. Required when using `COMMAND`. |
| `DISABLED` | You want downloads staged but never want the plugin to restart the server | Staged updates remain pending; apply manually after changing mode or replacing the jar yourself. |

> **Panels / containers:** use `SUPERVISOR` or `COMMAND`. In `AUTO` mode the relaunched standalone server writes its console to `plugins/ActiveMaces/update/console.log` instead of inheriting your current terminal's stdin/stdout.

### Publishing a new version

Tagging a version triggers the `Release` workflow, which builds the jar with the tag version and uploads it to GitHub Releases. Every running server with auto-update enabled will pick it up on its next check:

```bash
# 1. Bump the default version in build.gradle.kts (currently 1.2.0) and update CHANGELOG.md
# 2. Commit and push, then create and push a version tag:
git tag -a v1.2.0 -m "ActiveMaces 1.2.0"
git push origin main
git push origin v1.2.0
# 3. The Release workflow builds -PbuildVersion=1.2.0 and attaches ActiveMaces-1.2.0.jar
# 4. Active servers download, verify, stage, swap and restart at the next zero-player window
```

Release requirements: tag `vX.Y.Z`, a **stable** (non-draft, non-prerelease) GitHub Release, and a `.jar` asset whose `plugin.yml` version equals `X.Y.Z`. The workflow enforces the matching jar version automatically.

### Manual update controls

- **GUI:** `/am` → Presets & System → **Plugin Updates & Auto-Restart**, or `/am update gui`.
  - Update status, current/latest/staged versions, remaining empty-window state, detected launch command
  - Auto Update master toggle, Auto Install toggle, check interval, initial delay
  - Restart mode, empty-confirm seconds, poll interval, countdown delay, maintenance window start/end
  - Restart command, GitHub repository and feed URL editors (chat input)
  - **Check for Updates Now**, **Apply Staged Update (Wait for Empty)**, **Force Apply & Restart Now** (2-step confirmation, 5-second countdown), **Cancel Staged Update**
- **Commands:** `/am update status`, `/am update check`, `/am update apply`, `/am update apply --force`, `/am update cancel`, `/am update gui`.
- **Files:** `update/pending/`, `update/pending-update.yml`, `update/install-receipt.yml`, `update/backups/`, `update/apply-update.log`, `update/console.log`.

### Auto-update settings (also in `config.yml`)

| Key | Default | Description |
|---|---|---|
| `auto-update.enabled` | `true` | Master switch for scheduled checks/downloads/installs. Manual check still reports availability but does not download while disabled. |
| `auto-update.repository` | `chiragwastaken/ActiveMaces` | GitHub `owner/repo` checked for the latest Release. |
| `auto-update.feed-url` | `""` | Optional full URL returning a GitHub-release-shaped JSON object (mirror/proxy/local feed). |
| `auto-update.check-interval-minutes` | `360` | Minutes between scheduled checks. Minimum 1. |
| `auto-update.initial-delay-seconds` | `30` | Delay after startup before the first scheduled check. |
| `auto-update.auto-install` | `true` | Apply staged updates automatically at the next empty-server window. `false` = download/stage only. |
| `auto-update.restart-mode` | `AUTO` | `AUTO`, `SUPERVISOR`, `COMMAND` or `DISABLED`. |
| `auto-update.empty-confirm-seconds` | `10` | Required continuous zero-player time before the countdown starts. |
| `auto-update.empty-poll-seconds` | `2` | Online-count sampling interval while waiting for the empty window. |
| `auto-update.restart-delay-seconds` | `10` | Extra countdown after the empty window is confirmed. Any join cancels it. |
| `auto-update.restart-command` | `""` | Launch command used after swap. Blank = auto-detect. |
| `auto-update.maintenance-window.enabled` | `false` | Restrict automatic empty-window restarts to the local-time range below. |
| `auto-update.maintenance-window.start` / `end` | `04:00` / `06:00` | 24-hour `HH:mm`; overnight ranges supported. |
| `auto-update.keep-old-jar-backup` | `true` | Keep the previous jar in `update/backups/`. |

---

## Controls Inside the 6×9 GUI

| Control | Action |
|---|---|
| **Boolean toggle** | Left-Click flips immediately |
| **Number** | Left-Click `+step` · Right-Click `-step` · Shift = fast step (`+5` / `+1.0`) · **Q** = reset default / toggle `-1` (Unlimited) · **Middle-Click** = type an exact value in chat |
| **Cycle / Enum** | Left-Click forward · Right-Click backward · active choice marked `▸` |
| **Text / Template / Command / Time** | Click → type in chat → `[Cancel]` is clickable → the exact menu and page reopen automatically |
| **List editors** | `+ Add Entry` via chat · Left-Click an entry to remove it |
| **Save & Reload** | Footer `52`: Left-Click force-saves `config.yml`; Shift + Right-Click reloads from disk and applies live |
| **Reset category** | Footer `47` on category menus: Shift + Left-Click, then confirm in the 54-slot modal |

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
| 9 | **Holder Effects, Tracking & Bounties** (`EffectsBountyMenu`, paginated) | Carried vs held scope, eight passive effects, colored nametag + four tier colors, join/leave and ownership announcements + template, `/am track` mode/interval/fuzz/cross-dimension/no-signal message, periodic coordinate broadcast + template, BossBar mode/range/color/title/progress, Vault or item bounties with streak scaling. |
| 10 | **Broadcasts, Aesthetics & Discord** (`NotificationsMenu` + editors) | 9 event cards, each opening an editor for Chat/Title/Sound/Lightning/Discord toggles and three MiniMessage templates; Appearance & FX editor for display name, live stat lore, tier badges, CustomModelData, smash particle/sound/pitch and lethal lightning; Discord editor with URL, username, avatar and **Send Test Webhook**; global message prefix editor. |
| 11 | **Active & Dropped Maces Registry** (`RegistryMenu`, `MaceInspectorMenu`, `AuditLogMenu`) | Persistent tabs `ACTIVE`, `DROPPED IN WORLD`, `REVOKED / EXPIRED`, `DESTROYED`, `ALL`, plus `View Audit Log`. Left-Click teleports, Right-Click opens the Inspector (record, history, strip enchants, change owner, mint replacement, teleport, revoke), Shift+Right-Click opens the 2-step Confirm Revoke modal. Paginated Audit Log browser. |
| 12 | **Presets & System** (`PresetsSystemMenu`) | Six built-in presets with confirmation, custom snapshot save/apply/delete via SQLite, SQLite snapshot export, **Plugin Updates & Auto-Restart** entry, and the Player Read-Only Codex toggle. |
| + | **Updates & Auto-Restart** (`UpdateMenu`) | Live update status, check interval, toggles, restart mode, empty-window timings, maintenance window, restart command, repository/feed URL, Check Now, Apply when empty, Force Apply & Restart, Cancel, detected launch preview. |

**Other 6×9 screens:** Confirm modal, read-only Player Codex (and admin preview), per-event Notification editor, Appearance & Smash FX editor, Discord editor, and reusable list editors.

---

## Commands & Permissions

### Commands

| Command | Description | Permission |
|---|---|---|
| `/activemaces` | Opens the Admin Dashboard if allowed, otherwise the Player Codex. | `activemaces.admin` / `activemaces.status` |
| `/am gui` | Opens the Admin 6×9 Dashboard. | `activemaces.admin` (or `.admin.gui`) |
| `/am status` | Chat summary: active maces, remaining slots, claimed quotas, legendary lock. | `activemaces.status` |
| `/am track` | Gives/updates the Mace Locator compass and/or enables the ActionBar radar. | `activemaces.track` |
| `/am list` | Chat list of Active Maces. | `activemaces.admin` (or `.admin.list`) |
| `/am dropped` | Chat list of dropped maces with coordinates. | `activemaces.admin` (or `.admin.list`) |
| `/am give <player> [plain\|density\|breach\|wind_burst] [--bypass]` | Mints a tracked mace. Without `--bypass`, caps/quotas apply. Target must be online. | `activemaces.admin` (or `.admin.give`) |
| `/am revoke <serial\|uuid\|player>` | Revokes a mace (or every mace owned by a player) and frees its slot/claims immediately. | `activemaces.admin` (or `.admin.revoke`) |
| `/am purge` | Manually triggers the Ascension Purge. | `activemaces.admin` (or `.admin.purge`) |
| `/am preset <name>` | Applies a built-in ID/title or a custom preset name. | `activemaces.admin` (or `.admin.preset`) |
| `/am reload` | Reloads `config.yml`, recipe, hooks, effects, updater schedule and open GUIs live. | `activemaces.admin` (or `.admin.reload`) |
| `/am update [status\|check\|apply [--force]\|cancel\|gui]` | Checks the release feed, queues install at the next empty window, forces a 5-second restart, cancels a staged update or opens the Update GUI. | `activemaces.admin` (or `.admin.update`) |

Aliases: `/am`, `/maces`, `/activemace`. Full tab completion is included.

### Permissions

| Permission | Default | Purpose |
|---|---|---|
| `activemaces.admin` | OP | Parent of every admin child node and `activemaces.bypass`. |
| `activemaces.admin.gui` / `.give` / `.revoke` / `.purge` / `.preset` / `.reload` / `.list` / `.update` | OP | Granular admin subcommands. |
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
| `%activemaces_storage_mode%` | Current storage policy enum |
| `%activemaces_update_current%` | Running plugin version |
| `%activemaces_update_latest%` | Latest known release version, or `unknown` |
| `%activemaces_update_staged%` | Staged update version, or `false` |
| `%activemaces_update_available%` | `true` if a newer release is known or staged |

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

`untracked-mace-policy`: `REGISTER_IF_SPACE`, `DELETE`, `STRIP_ENCHANTS` or `IGNORE`. `track-creative-and-command-maces` and `allow-bypass-permission` refine that behaviour.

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

**Destruction detection**: permanent item loss via lava/fire/cactus/explosion (`EntityDamageEvent` on Item), item despawn timer, `PlayerItemBreakEvent`, extra smash durability wear and durability break all mark the mace `DESTROYED`, free global + enchant slots and notify players. `/am revoke` marks the mace `REVOKED` and frees its slot/claims immediately.

### 3. Storage Modes & Anti-Hoarding

| Policy | Effective storage |
|---|---|
| `INVENTORY_ONLY` | Inventory/hotbar only. All container/entity toggles OFF. |
| `ENDER_CHEST_ONLY` | Personal inventory + personal Ender Chest. |
| `WORLD_CHESTS_ONLY` | Normal, trapped and copper chests + barrels. Ender Chests, shulkers, bundles, etc. blocked. |
| `UNRESTRICTED` | Every supported container enabled. |
| `CUSTOM` | Uses the individual toggles. Editing any granular toggle switches the policy to `CUSTOM`. |

Granular coverage: Ender Chests, Shulker Boxes (including moving a Shulker that contains a Mace), Bundles (including 1.21.4+ colored bundles), Chests, Trapped Chests, Copper Chests (1.21.9+), Barrels, Hoppers, Droppers/Dispensers, Auto-Crafters (plus Heavy Core insertion and `CrafterCraftEvent`), Item/Glow Item Frames, Armor Stands, Decorated Pots, Wooden Shelves (1.21.9+), Minecarts, Chest Boats and Donkey/Mule/Llama inventories. Workstations (Anvil, Enchanting Table, Grindstone, Smithing Table) are independently whitelisted. Mob pickup can be blocked for Zombies, Piglins, Foxes, Allays and Copper Golems (1.21.9+).

Guard paths include `InventoryOpenEvent`, `InventoryClickEvent` (normal, shift `MOVE_TO_OTHER_INVENTORY`, `HOTBAR_SWAP`/number key, offhand swap, collect-to-cursor), `InventoryDragEvent`, `InventoryMoveItemEvent`, `PlayerInteractEvent`, `PlayerInteractEntityEvent`, `BlockPlaceEvent`, `EntityPickupItemEvent`, `CrafterCraftEvent` and `PlayerCommandPreprocessEvent`.

`blocked-commands-while-carrying` defaults to `/ec`, `/enderchest`, `/pv`, `/playervault`, `/vault`, `/ah`, `/auction`, `/trade`, `/backpack`, `/bp`, `/tpa`, `/home`, `/spawn`, `/warp`. Namespaced commands such as `essentials:ec` are normalized and matched. `/am` itself always remains usable.

### 4. Death, Dropped Maces & Inactivity

- `on-death-policy`: `DROP`, `KEEP`, `DELETE_AND_FREE_SLOT`, `DIRECT_TO_KILLER`.
  - `DROP` respects `keepInventory` unless `override-keep-inventory` is ON; when overriding, only maces are forced to drop while other items remain safely in the inventory.
  - `DIRECT_TO_KILLER` extracts the mace straight into the killer's inventory (or drops at the killer's feet if full), stopping void/lava griefing.
- `prevent-void-spite-drop`: transfers to the last PvP attacker within 15 seconds (`TRANSFER_OR_BOUNCE`) or bounces to the nearest safe solid block. Works on void deaths, drops near/in the void, and dropped Item entities taking void damage.
- Dropped maces: scoreboard team glow color, pickup cooldown for the dropper, fire/lava/cactus/explosion immunity toggle, custom despawn timer (`-1` never, `300` vanilla, or custom seconds), and registry coordinates kept in sync with the moving Item entity.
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
- Vault loot: capped Heavy Cores are replaced by `vault-fallback-reward` (`MATERIAL` or `MATERIAL:AMOUNT`, or `NONE`) when blocking is ON. Ominous vault loot can override the Heavy Core chance (`-1` vanilla, `0.0–1.0`); vault display items mirror the rule on servers that provide `VaultDisplayItemEvent` (1.21.1+).
- 3×3 custom recipe: click a grid slot with an item on your cursor to copy its material (the cursor item is never consumed), drag across slots to paint, right-click to clear. Save force-writes `config.yml` and re-registers `activemaces:custom_mace` live. `disable-vanilla-recipe` removes `minecraft:mace`.
- Optional Forging Ritual: crafting a mace starts a timed ritual with escrowed ingredients. Broadcasts approximate coordinates (rounded to ±100 blocks), cosmetic lightning, progress ActionBar, cancel on damage/death/disconnect with ingredient refund, completion mints the tracked mace (or refunds if no slot remains).

### 7. Holder Presence, Hype, Tracking & Bounties

- Passive potion effects while carrying or holding: Glowing, Speed, Slowness, Strength, Weakness, Resistance, Health Boost, plus a direct Max Health modifier in hearts.
- Tier-colored nametag/tab name for Plain, Density, Breach and Wind Burst holders.
- Join/leave and ownership-transfer broadcasts with editable MiniMessage templates.
- `/am track`: locator compass (lodestone-targeted, untracked) and/or ActionBar radar; deterministic ± fuzz radius rotating every five minutes; cross-dimension toggle; no-signal message.
- BossBar global or proximity mode, color/range/title/progress; periodic fuzzed coordinate broadcast every X minutes.
- Kill/streak tracking per mace and optional bounty for killing a Mace holder: Vault money or item reward, scaling per streak, with max item cap.

### 8. Notifications, Aesthetics & Discord

Each event supports Chat, Title, Sound, Lightning and Discord toggles plus Chat/Title/Discord templates:

`FORGED`, `ENCHANT_CLAIMED`, `ASCENSION_PURGE`, `DESTROYED`, `STOLEN_ON_KILL`, `HOLDER_JOIN_LEAVE`, `EXPIRED`, `DUPE_ALERT`, `BOUNTY_CLAIMED`.

- Templates are MiniMessage; `{prefix}` is trusted config MiniMessage, while all event values are escaped to prevent tag injection.
- Placeholders include `{prefix}`, `{summary}`, `{player}`, `{tier}`, `{serial}`, `{victim}`, `{enchant}`, `{level}`, `{claimed}`, `{quota}`, `{reward}`, `{purged}`, `{survivors}`, `{reason}`, `{action}`, etc.
- Discord delivery uses Java 21 `java.net.http.HttpClient` asynchronously; only Discord webhook HTTPS URLs are accepted. Discord messages strip MiniMessage tags and support Markdown + `{summary}`.
- Item display name and live stat lore are MiniMessage templates using `{serial}`, `{tier}`, `{tier_badge}`, `{forger}`, `{holder}`, `{kills}`, `{kill_streak}`, `{best_smash}`, `{enchants}`, `{uuid_short}` and `{state}`. Per-tier badges and CustomModelData are configurable.
- Smash FX: particle type/count, sound key/pitch and lethal-smash cosmetic lightning.

---

## Built-in Presets

| Preset | Summary |
|---|---|
| **Density I + Breach I Only** | Total 2, plain 1, per-player 1; quotas 1 Density I and 1 Breach I, every other enchant banned (quota 0, max level 0); combining OFF; Ascension Purge ON with Density + Breach triggers; `INVENTORY_ONLY`; `DROP` death with keepInventory override. Once both quotas fill, only one Density I mace and one Breach I mace remain. |
| **Strict 2-Mace Ascension Purge** | Total 2, plain 4, per-player 1; 1 Density + 1 Breach trigger purge; `INVENTORY_ONLY`; `DROP` death with keepInventory override; default blocked commands including `/ec`, `/pv`, `/ah`. |
| **4 Plain Maces Only** | Total 4, plain 4, per-player 1; enchanting OFF; `WORLD_CHESTS_ONLY`; purge OFF. |
| **OneMace Hardcore SMP** | Total 1, plain 1, per-player 1; `INVENTORY_ONLY`; Glowing ON; Locator Compass + ActionBar ON; dropped glow ON; item bounty ON (5 Diamonds + 2/streak, max 64). |
| **Balanced Competitive SMP** | Total 3, quotas 1 Density / 1 Breach / 1 Wind Burst, purge OFF; hard cap 20 HP, leave floor 1.0 heart, 6s smash cooldown, anti-Elytra ON, fall reduction 100%; `ENDER_CHEST_ONLY`; third-party stash commands blocked (Ender Chest commands allowed). |
| **Vanilla+ PvP Balance Only** | Unlimited maces and quotas, vanilla recipe restored, unrestricted storage, death/drop/inactivity protections OFF; keeps combat/cooldown/durability balance (4s smash cooldown, 2× smash wear, anti-swap windows). |

Built-in presets reset gameplay sections to defaults and then apply their ruleset. **Notifications, Discord/webhook, auto-update settings and custom presets are preserved.** Custom presets saved in the GUI capture the entire config snapshot.

---

## Configuration & Data

| Path | Purpose |
|---|---|
| `plugins/ActiveMaces/config.yml` | Fully commented default file in the jar. At runtime it is rewritten atomically (temp file + move) after debounced async saves. |
| `plugins/ActiveMaces/data.db` | SQLite database (bundled `sqlite-jdbc`, native drivers shaded). |
| `plugins/ActiveMaces/backups/activemaces-snapshot-YYYYMMDD-HHmmss.db` | One-click SQLite `VACUUM INTO` snapshots. |
| `plugins/ActiveMaces/update/pending/` | Verified staged update jars and temporary downloads. |
| `plugins/ActiveMaces/update/pending-update.yml` | Staged update marker, survives restarts. |
| `plugins/ActiveMaces/update/install-receipt.yml` | Brief receipt used to audit `UPDATE_APPLIED` after restart. |
| `plugins/ActiveMaces/update/backups/` | Previous plugin jar backups. |
| `plugins/ActiveMaces/update/apply-update.log`, `console.log`, `console-error.log` | Helper/update and relaunched standalone server logs. |

### SQLite Schema

`tracked_maces`: `mace_uuid`, `serial_number`, `state`, `enchant_claims`, `holder_uuid`, `holder_name`, `location_type`, `last_world`, `last_x`, `last_y`, `last_z`, `kills`, `kill_streak`, `max_smash_damage`, `forger_uuid`, `forger_name`, `created_at`, `last_seen_at`, plus lazy-offline flags `expiry_drop_pending` and `pending_strip`.

`audit_log`: `id`, `timestamp`, `event_type`, `actor`, `mace_uuid`, `details` (includes `UPDATE_*` events).

`custom_presets`: `name`, `yaml`, `created_at`, `updated_at`.

---

## Optional Soft Hooks

| Plugin | Behaviour when present | Behaviour when absent |
|---|---|---|
| **PlaceholderAPI** | Registers the `activemaces` expansion and resolves PAPI placeholders in notifications. | Placeholders are simply skipped. |
| **WorldGuard** | Registers/uses the custom `StateFlag` (default `allow-active-mace`) and checks region blacklist; `DENY` or blacklisted region blocks Active Mace combat. | Region rules are skipped; everything else works. |
| **CombatLogX** | Consulted as an additional combat-tag source for combat-log drops. | Built-in lightweight tagger handles combat-log drops. |
| **Vault** | Enables `VAULT_MONEY` bounty payouts. | Item bounties work with zero dependencies; Vault money mode reports that no economy is available. |

Hooks use runtime reflection (except PlaceholderAPI's expansion API) and fail soft.

---

## Building From Source

Requirements: **JDK 21** (for the release jar). JDK 25 is only needed if you want to run the optional 26.4 API compile-compatibility check.

```bash
./gradlew clean build
# Windows: gradlew.bat clean build
```

Output: `build/libs/ActiveMaces-1.2.0.jar` (SQLite JDBC + native drivers bundled; Paper supplies slf4j).

Build properties:

```bash
./gradlew clean build -PbuildVersion=1.2.0
./gradlew compileJava -PpaperApi=26.4.1.build.94-beta -PjavaVersion=25   # compatibility compile check (needs JDK 25)
```

GitHub Actions workflows:

- `.github/workflows/build.yml` — builds on pushes and pull requests.
- `.github/workflows/release.yml` — on a `v*` tag, builds with matching `-PbuildVersion` and creates/uploads the GitHub Release jar automatically.

---

## Verification

Active Maces 1.1.0 was built with Gradle 9.8.2 and tested against real Paper servers and a scripted Minecraft client.

**Cross-version runtime matrix** — every build loaded cleanly, started the auto-update engine, answered `/am status` and shut down with zero plugin exceptions:

| Version | Java used | Result |
|---|---|---|
| Paper 1.21 build 130 | 21 | Clean load + `/am status`; bot live test: GUI open + mint + status **5/5** |
| Paper 1.21.1 build 133 | 21 | Clean load + `/am status` |
| Paper 1.21.3 build 83 | 21 | Clean load + `/am status` |
| Paper 1.21.4 build 232 | 21 | Clean load + all bot suites below |
| Paper 1.21.5 build 114 | 21 | Clean load + `/am status`; bot live test **5/5** |
| Paper 1.21.8 build 60 | 21 | Clean load + `/am status` |
| Paper 1.21.11 build 133 | 21 | Clean load + `/am status` |
| Paper 26.1.2 build 74 | 25 | Clean load + `/am status` |
| Paper 26.2 build 135 | 25 | Clean load + `/am status` |
| Paper 26.3 build 278 | 25 | Clean load + `/am status` |
| Paper 26.4.1 build 94 | 25 | Clean load + `/am status` + console preset/reload/update/purge smoke; full auto-update self-replace/restart test **14/14** |

**Compile checks:** same source compiles against Paper API **1.21** (JDK 21, baseline for the release jar) and Paper API **26.4.1.build.94-beta** (JDK 25).

**Functional suites on Paper 1.21.4 (1.1.0 jar):**

- GUI suite — **74/74**
- Gameplay/lifecycle suite — **47/47**
- Storage restriction suite — **14/14**
- Preset suite — **9/9**
- Update GUI suite — **9/9** (including a live GitHub Release query)
- Death-drop false-duplicate regression — passed

**Automatic self-update integration tests (local release feed, real server):**

- **Zero players at stage time (Paper 1.21.4): 14/14** — release discovered, feed/jar fetched, SHA-256 + plugin.yml validated, empty window confirmed, helper replaced `plugins/ActiveMaces.jar` with v1.2.0, old v1.1.0 jar removed to backups, marker/pending cleaned, helper deleted itself, server relaunched automatically, v1.2.0 started, no update loop, jar downloaded once.
- **Player online at stage time (Paper 1.21.4): 17/17** — bot stayed online for 7+ seconds after staging; no restart/shutdown occurred; after the bot left, the empty-server window was detected, the restart followed, and v1.2.0 came back up.
- **Paper 26.4.1 empty-server self-update: 14/14** — the same full download → verify → swap → auto-relaunch flow on the newest target version using Java 25.

Detailed notes are in [`docs/TESTING.md`](docs/TESTING.md).

---

## Design Notes & Limits

- **One mace = one active record.** Dropped maces keep their record and slot until picked up, destroyed, despawned or revoked. Graceful shutdown restores the vanilla recipe if the plugin had removed it.
- **Heavy Core cap** counts online inventory/ender chest contents, dropped items and loaded container inventories; it is not a full offline database scan.
- **Breach bypass cap** is applied as a damage-scaling approximation based on the victim's armor points and vanilla 15% armor-effectiveness reduction per Breach level.
- **Totem overflow** caps lethal overkill damage when a Totem is about to pop; `leave-target-min-hearts` is evaluated first.
- **Built-in presets** reset gameplay sections and preserve notifications, Discord/webhook settings, custom presets and auto-update settings. **Custom presets** snapshot the entire config.
- **`config.yml` comments:** the jar ships the fully commented reference file; runtime GUI saves rewrite the file atomically without comments. Re-copy from the jar to restore the reference comments.
- **Optional hooks** were not tested against the actual third-party plugin jars in this environment; they are runtime-detected and fail soft.
- **Auto-update** relies on GitHub Releases being reachable from the server (or a configured feed-url mirror). If no launch command can be detected, it still swaps the jar and stops cleanly so a supervisor can start it. For panels/containers choose `SUPERVISOR`.
- **Release assets** must be the built plugin jar whose `plugin.yml` version matches the release tag; the included Release workflow guarantees this.
- **Folia / Spigot** are not supported; Paper and Paper-API-compatible forks are.

---

## License

MIT © 2026 chiragwastaken. See [`LICENSE`](LICENSE).
