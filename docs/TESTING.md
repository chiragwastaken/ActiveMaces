# Verification Notes — Active Maces 1.2.0 / 1.1.0

## 1.2.0 Re-verification (2027-01-01)

- Compiled cleanly against the Paper API **1.21** baseline (JDK 21) and Paper API **26.4.1.build.94-beta** (JDK 25).
- Targeted live bot verification on Paper 1.21.4: **5/5** — Main Dashboard tiles centered at slots `20–24` / `29–33` with one empty pane on each side (`19`/`25`), void-spite cancelled drop leaves zero duplicate copies, zero plugin exceptions.
- Cooldown suite on Paper 1.21.4 re-run with the 1.2.0 jar: 27/28 passed; the one failure was the bot's scripted jump-attack timing (`heightAtAttack=null`), while the cooldown ActionBar/blocked-smash assertions passed and no plugin exceptions occurred.
- Storage restriction suite re-run on Paper 1.21.4: **14/14**; no plugin exceptions.
- Gameplay/lifecycle suite re-run on Paper 1.21.4: **45/47**, with the remaining two failures caused by a bot toss drifting away from the recorded drop coordinate before teleport (cascading into the purge item count); no plugin exceptions and registry/inspector/death-pickup flows passed.
- Feature audit fixes included: Wind Charge `RIGHT_CLICK_AIR` cooldown handling, bypass-aware mace/Wind Charge cooldowns, Vault capped Heavy Core removal for `NONE` fallback, 1.21.4+ colored bundle guards, Auto-Crafter Heavy Core/craft guards, death `KEEP`/keepInventory drop clearing, void-spite drop no-dupe, cross-world BossBar guard, enchant reconciliation/rescan, villager locked-trade click guard, and staged-jar re-verification on restart.

## 1.1.0 Verification Notes

Active Maces 1.1.0 was compiled with Gradle 9.8.2 on Temurin JDK 21 and loaded on real **Paper** servers across the supported range. Functional tests used a scripted `mineflayer` 4.39.1 client; automatic self-update tests used a real Paper server and a local HTTP feed serving a real v1.2.0 test build of the plugin. Test drivers live outside the plugin source tree and are not needed at runtime.

## Build & Compile Compatibility

```
> Task :compileJava
> Task :jar
> Task :build
BUILD SUCCESSFUL
```

- **Release build:** compiled against **Paper API 1.21-R0.1-SNAPSHOT** on JDK 21, producing `build/libs/ActiveMaces-1.1.0.jar` (~14.8 MB, SQLite JDBC + native drivers bundled).
- **Newest API check:** the same sources compile against **Paper API 26.4.1.build.94-beta** on JDK 25 (`-PpaperApi=26.4.1.build.94-beta -PjavaVersion=25`).
- **Oldest API check:** by construction the release build uses only API present in Paper 1.21, with reflection for renamed `Attribute` constants and events added after 1.21.

## Cross-Version Runtime Matrix

Each server was set up in an isolated directory with the 1.1.0 jar, started, and sent `am status` after startup; results below are from real server logs.

| Paper version | Build | Java | Result |
|---|---:|---:|---|
| 1.21 | 130 | 21 | Clean enable, auto-update engine ready, `am status` OK; bot GUI + mint live test **5/5** |
| 1.21.1 | 133 | 21 | Clean enable, Vault display hook detected, `am status` OK |
| 1.21.3 | 83 | 21 | Clean enable, Vault display hook detected, `am status` OK |
| 1.21.4 | 232 | 21 | Clean enable + all functional suites below |
| 1.21.5 | 114 | 21 | Clean enable + `am status`; bot GUI + mint live test **5/5** |
| 1.21.8 | 60 | 21 | Clean enable + `am status` |
| 1.21.11 | 133 | 21 | Clean enable + `am status` |
| 26.1.2 | 74 | 25 | Clean enable + `am status` |
| 26.2 | 135 | 25 | Clean enable + `am status` |
| 26.3 | 278 | 25 | Clean enable + `am status` |
| 26.4.1 | 94 | 25 | Clean enable + `am status` + console smoke (`am update status`, presets, `am give` offline rejection, `am list`, `am dropped`, `am purge`, `am reload`, `am status`) + full auto-update self-replace test **14/14** |

Zero compatibility exceptions (`NoSuchMethodError`, `NoSuchFieldError`, `NoClassDefFoundError`, `IncompatibleClassChangeError`, listener registration errors) appeared in any matrix run.

### Version-specific compatibility handling verified

- **Paper 1.21.0:** `VaultDisplayItemEvent` does not exist; the plugin still enables cleanly because the display listener is registered dynamically only when the class is present. Loot generation for vaults is still controlled through `LootGenerateEvent`.
- **Paper 1.21.1+ / 1.21.4 / 26.4.1:** log line `Vault display-item mirroring enabled (VaultDisplayItemEvent detected).`
- **Paper 1.21 / 1.21.1 vs 1.21.3+:** `Attribute.MAX_HEALTH` / `GENERIC_MAX_HEALTH` and `ARMOR` / `GENERIC_ARMOR` are resolved reflectively at runtime.
- **Oldest live gameplay:** mineflayer 1.21 joined a Paper 1.21 server, opened the 54-slot dashboard, received a minted Density Mace #1 with live lore from console `am give`, and read `am status` (5/5 checks).
- **1.21.5 live gameplay:** same live GUI + mint test passed (5/5).
- **Newest console smoke:** Paper 26.4.1 with Java 25 ran update status, applied Balanced Competitive and Strict Ascension presets, rejected offline `am give`, listed maces/drops, purged, reloaded and reported status with zero errors.

## Functional Suites on Paper 1.21.4

### GUI Suite — 74 passed, 0 failed

Verified through real container packets and clicks:

- Main Hub opens as a 6-row chest window with live banner, 10 tiles, Save & Reload footer, Main Hub footer, Back Codex preview.
- Every tile opens a 54-slot menu with the expected banner: Scarcity, Enchantments, Storage, Death & Drops, Combat, Balance Extras, Recipe & Ritual, Holder Effects, Notifications, Registry.
- Recipe & Ritual page 1 draws the 3×3 grid and Save Recipe control; Next Page shows page 2 with Heavy Core Max Cap; Previous Page returns.
- Effects menu paginates to page 2 and back.
- Storage: `INVENTORY_ONLY` active by default, switching to `ENDER_CHEST_ONLY`, editing a granular toggle switches policy to `CUSTOM`, restoring `INVENTORY_ONLY` resets toggles.
- Scarcity: toggle ON → OFF → ON; Middle-Click closes GUI for chat input; typing `5` sets Max Total Maces to 5 and reopens the same menu; restoring `2`; invalid `not-a-number` is rejected and the next valid value reopens the menu.
- Enchantments: master toggle; Density quota and max-level cards at computed slots.
- Notifications hub → Forged event editor, Appearance & FX editor, Discord webhook editor, each returning via Back.
- Right-click Registry tile opens Presets & System; footer Main Hub returns.
- Save & Reload left-click, right-click, and Shift+Right-Click reload path.
- Main Hub Back opens read-only Player Codex preview with `Read-Only View` footer; Codex Back returns to dashboard.

### Gameplay / Lifecycle Suite — 47 passed, 0 failed

- Non-op `/am` opens Codex; `/am gui` denied; `/am track` gives the Mace Locator compass.
- `/am give Tester density` mints Density Mace #1 with live display name and stat lore.
- `/am give Tester breach` without `--bypass` denied by per-player cap.
- `/am give Tester breach --bypass` mints Breach #2; status shows 2 active and Legendary lock ACTIVE.
- Registry tabs/records; Inspector #1 with audit history; Change Owner rejects same owner and stays pending; `cancel` reopens Inspector; Back returns to Registry.
- Shift+Right-Click opens Confirm Revoke; Cancel returns without revoking.
- Deopped player `/am` opens Codex showing 2 active maces and cards.
- `/ec` blocked for a non-bypass carrier (no unknown-command error reaches the player); `/am status` still works while carrying.
- Dropping Density #1 registers `DROPPED`; `/am dropped` lists it; after the 3s pickup cooldown the player re-picks it up (coordinates in registry track the moving Item entity).
- `am give Tester plain --bypass` triggers automatic Ascension Purge the instant both triggers are full; plain #3 is revoked/removed; broadcast logged.
- `am revoke #1` removes Density #1, frees its Density quota and reopens the Legendary lock.
- `am revoke Tester` revokes remaining maces; final status shows 0 active.
- Presets & System → Export SQLite Snapshot creates a `.db` backup via `VACUUM INTO`.
- Zero unexpected plugin exceptions.

### Storage Restriction Suite — 14 passed, 0 failed

Non-op carrying a Density mace under `INVENTORY_ONLY`:

- Physical chest next to player cannot be opened while carrying the mace.
- `/pv` and `/ah` blocked without reaching unknown-command handling.
- After console revoke, the same chest opens normally.
- While the chest stays open, a mace is added to the player's inventory:
  - Shift-click (`MOVE_TO_OTHER_INVENTORY`) into the chest is cancelled.
  - Number-key `HOTBAR_SWAP` into the chest is cancelled.
  - Normal cursor placement into the chest is cancelled.
  - Closing the chest leaves the mace owned by the player.
- Zero unexpected plugin exceptions.

### Preset Suite — 9 passed, 0 failed

- Save custom preset via chat input; appears as a card.
- Apply custom preset through Confirm modal.
- Delete custom preset through Shift+Right-Click + Confirm modal.
- Apply Strict 2-Mace Ascension Purge through Confirm modal; returns to Presets & System; Main Hub still reachable.

### Update GUI Suite — 9 passed, 0 failed

- `/am update gui` opens the 54-slot Update & Auto-Restart screen.
- Status card shows running v1.1.0; Auto Update Enabled defaults ON; Restart Mode defaults to Auto.
- Auto Update master toggle flips OFF and back ON and immediately reschedules the check task.
- Clicking **Check for Updates Now** performed a live GitHub API query against `chiragwastaken/ActiveMaces`: during development it logged `Update check: running v1.1.0, latest release v1.0.0 — up to date.`; after publishing v1.1.0 it logged `Update check: running v1.1.0, latest release v1.1.0 — up to date.` while keeping the GUI valid.

### Death Drop Regression — passed

A holder with a tracked Density mace was killed by `/kill`. The death drop produced a `DROPPED` registry entry, stayed active and emitted no false `DUPE_DETECTED` alert.

## Automatic Self-Update Integration Tests

A local HTTP feed served a real v1.2.0 plugin build (release JSON + jar with size and SHA-256 digest) to a running v1.1.0 server configured with `feed-url` pointing at it and short empty-window timings (`empty-confirm-seconds: 2`, `restart-delay-seconds: 1`, `poll: 1`). The tests used default `restart-mode: AUTO` on Windows so the generated PowerShell helper performed the after-exit jar swap and relaunch.

### Zero players online — Paper 1.21.4 — 14 passed, 0 failed

1. Release v1.2.0 discovered; feed JSON and jar fetched.
2. SHA-256, size and `plugin.yml` validated; update staged.
3. Empty window confirmed after 2s; restart countdown started; 1s later helper launched.
4. Initial server shut down cleanly (exit 0); helper waited for the JVM PID.
5. Helper moved the old v1.1.0 jar to `update/backups/`, copied the staged v1.2.0 jar to `plugins/ActiveMaces.jar`, removed pending/marker, deleted itself and relaunched the server with the auto-detected JVM launch command.
6. New server log (`update/console.log`) showed `Enabling ActiveMaces v1.2.0`, `Auto-update engine ready — current v1.2.0`, and completed startup.
7. Target jar SHA-256 equals the verified v1.2.0 artifact; backup SHA-256 equals old v1.1.0 artifact; pending directory and marker are empty/absent.
8. New version stayed up; the v1.2.0 jar was downloaded exactly once and no update/restart loop occurred.

### Player online when staged — Paper 1.21.4 — 17 passed, 0 failed

1. A bot joined before the check; v1.2.0 was discovered and staged while 1 player was online.
2. For 7+ seconds after staging, the server stayed up; no empty-window declaration, no countdown, no shutdown occurred.
3. The bot disconnected; the monitor detected 0 players, confirmed the empty window for 2s, counted down 1s and launched the helper.
4. The helper replaced the jar and relaunched; v1.2.0 started, jar/hash/backup/marker/pending assertions all passed, no update loop.

### Zero players online — Paper 26.4.1 + Java 25 — 14 passed, 0 failed

The same empty-server self-update flow was executed on the newest target version. The helper relaunched the Paper 26.4.1 server with Java 25, which enabled ActiveMaces v1.2.0 cleanly.

## Not Runtime-Tested in This Environment

- Optional hooks against the actual PlaceholderAPI, WorldGuard, CombatLogX and Vault jars (reflection hooks fail soft and log when unavailable).
- Live Discord HTTP delivery (async client, URL validation, payload builder and test button implemented; no real webhook URL was used).
- POSIX helper scripts on a Linux/macOS host (the Windows PowerShell helper path and in-process jar resolution were fully exercised; the generated POSIX shell scripts follow the same design but were not run on a Linux/macOS server in this environment).
- Every intermediate patch release between the tested matrix versions (for example 1.21.6/1.21.7/1.21.9/1.21.10/26.1/26.1.1/26.4): compile checks against both API endpoints plus runtime tests at the boundaries and mid-family versions cover the API changes involved.
- Automated in-game anvil/enchanting-table/villager loot and PvP damage-floor scenarios; these paths were verified by code review against the Paper 1.21 and 26.4 APIs.
