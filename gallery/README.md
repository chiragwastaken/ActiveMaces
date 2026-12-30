# ActiveMaces Gallery

Real in-game screenshots of **ActiveMaces 1.1.0** on **Paper 1.21.11**, captured with a real **Minecraft 1.21.11 Java** client at 1920x1080. Every image is a raw F2 screenshot with the mouse hovering a real GUI item; no pixels were edited and no AI image tools were used. F1 was toggled only to hide the chat, hotbar and boss bar so the open GUI and hover tooltip stay clean.

**Demo data:** 7 active tracked maces - Plain #1 (Alex), Plain #2 (Steve), Density #3 (Maya), Breach #4 (Kai), Wind Burst #5 (Nova), dropped Plain #6, Plain #7 (Orion). That means 7/8 global slots used, 4/6 plain maces, and 1/2 claimed for Density, Breach and Wind Burst.

For Modrinth titles, descriptions and alt text, see [`ALT_TEXT.md`](ALT_TEXT.md).

## 01 - Command Center

Run `/am` (or `/activemaces`, `/maces`, `/activemace`) as an operator. The 54-slot dashboard shows ten feature tiles with live counts; hovering a tile previews its rules. Here Scarcity reports cap 8, plain cap 6, 5 per player, one-by-one crafting ON, Ascension Purge ON and lock open.

![ActiveMaces Command Center GUI with the Scarcity tile hovered](01-command-center.png)

## 02 - Scarcity, Caps & Ascension Purge

Global cap, plain cap, per-player limit, one-by-one crafting, forge cooldown, untracked mace policy, bypass permission, Ascension Purge triggers and a confirmed Manual Purge Now. The hovered Live Scarcity Overview shows 7 active, 1 remaining, 4 plain and the Purge lock open.

![Scarcity, Caps and Ascension Purge GUI with the Live Scarcity Overview tooltip](02-scarcity-ascension.png)

## 03 - Enchantment Quotas & Level Caps

First-come, server-wide claim quotas and max levels for all nine mace enchantments, plus enchanting toggles, grindstone policy, loot stripping and villager-trade enforcement. Density is 1/2 claimed and still OPEN.

![Enchantment Quotas GUI with the Density quota tooltip](03-enchantment-quotas.png)

## 04 - Storage & Anti-Hoarding

Five one-click storage policies plus granular guards for every container and workstation. Inventory Only is active; hovering the Normal Chests guard shows it is disabled and can be toggled.

![Storage Anti-Hoarding GUI with the Allow Normal Chests tooltip](04-storage-policy.png)

## 05 - Combat, Damage, Fall & Cooldowns

Damage multipliers, hard hit cap, leave-target hearts floor, Breach bypass cap, Totem overflow cap, fall rules, knockback, shield disable, mace/wind-charge cooldowns and pearl penalties. The hovered Hard Max Damage Cap is 20 HP.

![Combat Balance GUI with the Hard Max Damage Cap tooltip](05-combat-balance.png)

## 06 - Custom 3x3 Recipe & Forging Ritual

Interactive shaped-recipe editor with Heavy Core and Breeze Rod slots, custom recipe and vanilla recipe toggles, plus page 2 for vault and Forging Ritual settings. Hovering the result confirms custom recipe enabled and vanilla recipe disabled.

![Recipe and Ritual GUI with the Result Mace tooltip](06-recipe-ritual.png)

## 07 - Tracked Maces Registry

Filter tabs for Active, Dropped in World, Revoked/Expired, Destroyed and All Records. Hovering a record shows serial, UUID, state, location, holder, claims, coordinates, kills, streak, best smash, forger, last seen and expiry. Left-click teleports, right-click inspects, Shift+Right-click revokes.

![Registry GUI with a Plain Mace #1 tooltip](07-registry.png)

## 08 - Mace Inspector

A full per-mace record with live holder status, claims, stats, last position and recent audit history, plus actions to strip enchants, change owner, mint a replacement, revoke and free the slot, or teleport. This is Density Mace #3 held by Maya.

![Mace Inspector GUI with the Density Mace #3 record tooltip](08-mace-inspector.png)

## 09 - Two-Step Confirmation

Destructive actions open a separate confirm modal that spells out the consequences. Lime Confirm executes only on a second click; red Cancel returns safely. This example is the revoke prompt for Density Mace #3.

![Confirm Revoke Mace #3 modal with warning tooltip](09-confirm-revoke.png)

## 10 - Player Mace Codex

Non-admins running `/activemaces` see a read-only Codex of every rule, quota and active mace holder. Operators can preview it from the dashboard with Back. Hovering Density shows Claimed 1, Quota 2, max level III and OPEN.

![Player Mace Codex GUI with the Density enchant tooltip](10-player-codex.png)

## 11 - Presets & System

Five built-in presets with two-step confirmation, custom SQLite presets, a hot `VACUUM INTO` snapshot export, the update screen shortcut and the Player Codex toggle. Hovering Strict 2-Mace Ascension Purge previews its full ruleset.

![Presets and System GUI with the Strict 2-Mace Ascension Purge tooltip](11-presets-system.png)

## 12 - Auto-Update & Empty-Server Restart

GitHub Release checks, verified downloads, staged jar swaps and an empty-server restart window with configurable confirm/poll/countdown delays, maintenance window, restart mode and manual apply/force/cancel buttons. The status tooltip shows v1.1.0 is current with Auto Update and Auto Install both enabled.

![Auto Update GUI with the Update Status tooltip](12-auto-update.png)
