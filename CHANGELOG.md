# Changelog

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
