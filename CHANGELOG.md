# Changelog

## 1.2.0 – 2027-01-01

### Added

- **Density I + Breach I Only** built-in preset (`density_breach_only`), placed first in the Presets & System list: total cap 2 maces, plain cap 1, per player 1, quotas 1 Density I and 1 Breach I, every other enchantment banned (quota 0 and max level 0), Ascension Purge ON with Density + Breach as the trigger pair. Applying it resets the other gameplay sections to defaults, so once both quotas fill only one Density I mace and one Breach I mace remain.

### Fixed

- **Main Dashboard centering:** the 5×2 category tile grid now occupies slots `20–24` / `29–33`, leaving one empty content pane on each side (previously it was offset left with two empty panes on the right).
- **Wind Charge cooldown:** `PlayerInteractEvent` for `RIGHT_CLICK_AIR` is born cancelled by Paper; the handler now uses `useItemInHand()` semantics so the configured Wind Charge cooldown is actually enforced and blocks projectiles/items correctly.
- **Cooldown bypass consistency:** `activemaces.bypass` now bypasses the mace cooldown, ActionBar countdown and Wind Charge cooldown when `allow-bypass-permission` is enabled, matching the documented permission behavior.
- **Vault Heavy Core cap:** capped Heavy Cores are now removed even when `vault-fallback-reward` is `NONE` (previously they still dropped). Vault display-item mirroring clears the display instead of showing a Diamond when fallback is `NONE`.
- **Storage guards:** support 1.21.4+ colored bundles (`*_BUNDLE`), block Heavy Core insertion and crafting in disabled Auto-Crafters through click/drag/move paths, freeze nested Shulker/Bundle goods during hopper moves, and map Zombified Piglins to the zombie pickup guard instead of the piglin guard.
- **Death & anti-dupe:** `KEEP` and `override-keep-inventory` death paths now clear event drops so kept items cannot duplicate; cancelled near-void drops no longer leave a returned copy in the inventory while also transferring/bouncing the mace; dropped maces are no longer marked fully invulnerable so void-spite bouncing and hazard rules work; offline expiry drops rebuild claimed enchantments; Heavy Core refunds work for offline purge victims; dropped-mace glow scoreboard entries are cleaned up on pickup/removal.
- **Combat:** shield disable now only triggers on smash attacks as documented; offhand drag paths are guarded; Riptide cancellation uses the newer Paper cancellable event when available; combat tags honor the current configured duration; untracked `/give`/creative maces are adopted immediately on first attack.
- **Enchantments:** reconciliation now strips bans/curse/Mending-disabled/zero-level claimed enchants and releases their claims; online players are re-scanned after config/preset reloads; existing villager trades with locked results are blocked; `activemaces.bypass` bypasses quota locks; disabling enchanting no longer blocks anvil repair/rename of a plain mace.
- **Effects & BossBar:** fixed cross-world `Location#distance` exception in global BossBar mode and repaired mojibake UI strings (`∞`, `»`, `±`, `–`, `…`).
- **Auto-update:** staged jars are re-verified (SHA-256 + `plugin.yml`) when resuming from disk after restart; Windows relaunch helper guards a null target path.

### Verified

- Baseline compile on Paper API 1.21 / JDK 21 and compatibility compile on Paper API 26.4.1 / JDK 25 both pass.
- Targeted 1.2.0 live bot test: centered dashboard slots and void-spite drop no-duplication 5/5.
- Existing cooldown verification suite (mace scopes, ActionBar, Wind Charge, Ender Pearl, bypass) and storage restriction suite 14/14 re-run on Paper 1.21.4 with no plugin exceptions.
- Gameplay/lifecycle suite re-run (45/45 non-timing checks) and registry/inspector flows pass with the updated dashboard tile slot.

## 1.1.0 – 2026-12-31

### Added

- **Paper 1.21 – 26.4.x compatibility baseline:** release jar now compiles against Paper API 1.21 (Java 21) and is compile-checked against Paper API 26.4.1 (JDK 25).
- Runtime compatibility layer: reflective `Attribute` constant resolution (`MAX_HEALTH`/`GENERIC_MAX_HEALTH`, `ARMOR`/`GENERIC_ARMOR`), dynamically registered `VaultDisplayItemEvent` (absent on 1.21.0, present from 1.21.1), and existing dynamic material/entity checks for shelves, copper chests and copper golems.
- Runtime-verified on Paper 1.21, 1.21.1, 1.21.3, 1.21.4, 1.21.5, 1.21.8, 1.21.11, 26.1.2, 26.2, 26.3 and 26.4.1.
- **Automatic self-update engine** (`UpdateService`):
  - Polls the latest stable GitHub Release (or custom feed URL), compares semantic versions, downloads the plugin jar asynchronously.
  - Verifies asset size, SHA-256 digest (when provided) and plugin.yml (`name`, `main` class, version matching release tag) before staging.
  - Persists a staged-update marker and verifies/resumes pending updates across restarts.
  - Replaces the installed `plugins/ActiveMaces.jar` with the staged jar, removes the pending marker/jar and keeps a timestamped backup of the old jar.
  - Windows PowerShell helper waits for JVM exit, swaps the locked jar, backs up the old one, self-deletes and relaunches when enabled; POSIX uses in-place replacement and/or a shell helper.
  - Restart modes `AUTO`, `SUPERVISOR`, `COMMAND`, `DISABLED` with optional restart command and automatic launch-command detection.
  - **Empty-server restart scheduler:** immediate auto-restart when 0 players are online and the confirm/countdown windows elapse; waits when players are online, cancels any countdown if someone joins, and applies at the next zero-player window. Optional local-time maintenance window with overnight ranges.
  - Installation receipt creates an `UPDATE_APPLIED` audit entry on next startup; failure backoff prevents retry loops.
- **Update & Auto-Restart 6×9 GUI** (`UpdateMenu`) reachable from Presets & System, `/am update gui`, or the new update card: live status, toggles, timings, restart mode, maintenance times, restart command, repository/feed URL editors, Check Now, Apply When Empty, Force Apply & Restart (2-step confirm), Cancel, and detected launch preview.
- New commands: `/am update status|check|apply [--force]|cancel|gui`, permission `activemaces.admin.update`.
- New PlaceholderAPI placeholders: `%activemaces_update_current%`, `%activemaces_update_latest%`, `%activemaces_update_staged%`, `%activemaces_update_available%`.
- New `auto-update` config section (fully commented in default `config.yml`), category reset support and GUI editors.
- GitHub Actions `Release` workflow: pushing a `v*` tag builds the matching jar version and publishes/uploads the release asset automatically.
- Gradle build properties `-PbuildVersion`, `-PpaperApi`, `-PjavaVersion` for release versioning and API compatibility checks.

### Changed

- `build.gradle.kts` default compile dependency moved from Paper API 1.21.4 to Paper API 1.21 to preserve binary compatibility with the oldest supported builds.
- README, testing notes and release documentation updated for the 1.21 – 26.4 support range and automatic updates.

### Verified

- 1.1.0 functional suites on Paper 1.21.4: GUI 74/74, gameplay 47/47, storage 14/14, presets 9/9, update GUI 9/9, death-drop regression passed.
- Full self-update integration tests: empty server 14/14 and player-online wait 17/17 on Paper 1.21.4; empty server 14/14 on Paper 26.4.1 with Java 25.
- Cross-version startup/status matrix clean on 11 Paper versions from 1.21 to 26.4.1; live bot GUI + mint tests passed on 1.21 and 1.21.5.

## 1.0.0 — 2026-12-31

### Added

- Complete Active Maces plugin for Paper 1.21.4+ on Java 21 with zero mandatory dependencies.
- 54-slot (6×9) Double-Chest GUI engine (`AbstractDoubleChestMenu`, `GuiManager`, `ChatInputManager`, `ConfirmModalMenu`, standardized widgets and audio feedback).
- 12 admin menus plus Player Codex, Mace Inspector, Audit Log browser, per-event Notification editor, Appearance & Smash FX editor, Discord editor and reusable list editors.
- PDC mace identity (`mace_uuid`, serial, kills, best smash, forger), live presence map, duplicate UUID detection, lazy revocation and offline-safe handling.
- Scarcity caps, per-player limit, one-by-one crafting reservations, global forge cooldown, per-enchant quotas and level caps, first-claim locking across enchanting tables/anvils/grindstones/villagers/loot, and the Ascension Purge engine with optional Heavy Core refunds.
- Five storage policy modes, 17 granular container/entity toggles, workstation whitelist, mob pickup guards, nested Shulker/Bundle guards, Auto-Crafter guards, 1.21.9+/26.x shelf and copper-chest string checks, and configurable blocked commands.
- Death policies (`DROP`, `KEEP`, `DELETE_AND_FREE_SLOT`, `DIRECT_TO_KILLER`), keepInventory override, Void-spite transfer/bounce, dropped mace glow/color, pickup cooldown, hazard immunity, custom despawn timer, combat-log drops and offline inactivity expiry.
- Combat balance: PvP toggle, multipliers, hard cap, anti-one-shot heart floor, Breach bypass cap, Totem overflow cap, fall distance cap, fall-damage reduction, AoE knockback, shield disable, native cooldowns with scope and ActionBar, Wind Charge/Ender Pearl cooldowns, anti-Elytra/Riptide/Wind-Burst loops, durability and offhand rules, world lists and WorldGuard flag/region blacklist.
- Acquisition: Heavy Core cap, vault fallback reward, Ominous Vault chance override, live 3×3 custom recipe editor, vanilla recipe toggle, and optional timed Forging Ritual with escrow/refund.
- Holder passive effects, max-health modifier, tier nametags, join/leave and ownership announcements, locator compass / ActionBar radar with fuzzing, BossBar, periodic coordinate broadcasts, kill streaks and Vault/item bounties.
- Nine configurable notification events with Chat/Title/Sound/Lightning/Discord toggles and editable MiniMessage templates, item name/stat lore, tier badges, CustomModelData, smash FX and async Java 21 Discord webhook client with test button.
- Native SQLite persistence (bundled SQLite JDBC), audit log, custom presets, hot `VACUUM INTO` snapshot export.
- Full `/activemaces` command suite with aliases, tab completion, permissions and PlaceholderAPI expansion.
- Five built-in presets, custom preset snapshots and Player Codex read-only mode toggle.
- Fully commented default `config.yml` mirroring every GUI option.
- Verification against real Paper 1.21.4 build 232 with scripted GUI, gameplay, storage, preset and death-drop test suites.
