package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.BossBarMode;
import dev.activemaces.config.ConfigEnums.BountyType;
import dev.activemaces.config.ConfigEnums.EffectScope;
import dev.activemaces.config.ConfigEnums.TrackMode;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * Menu 9 â€” Holder Effects, Nametags, Tracking, BossBar & Bounties.
 */
public final class EffectsBountyMenu extends AbstractDoubleChestMenu {

    public EffectsBountyMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#5eead4:#0d9488><bold>Holder Effects</bold></gradient> <dark_gray>Â»</dark_gray> <white>Nametags, Tracking & Bounties</white>");
    }

    @Override
    protected String bannerTitle() {
        return "HOLDER EFFECTS, TRACKING & BOUNTIES";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.RECOVERY_COMPASS;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "effects";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Effects e = cfg.effects;
        List<GuiItem> items = new ArrayList<>();

        // ---- Passive effects ----
        List<String> scopes = Arrays.stream(EffectScope.values()).map(s -> s.label).toList();
        items.add(GuiWidgets.cycle(this, "Effect Application Scope", Material.COMPARATOR, scopes, e.effectScope.ordinal(),
                List.of("<gray>" + e.effectScope.description),
                index -> plugin.config().update(x -> x.effects.effectScope = EffectScope.values()[index])));

        items.add(GuiWidgets.toggle(this, "Passive: Glowing", Material.GLOWSTONE_DUST, e.glowingEnabled,
                List.of("<gray>Highlights the holder with the Glowing effect."),
                value -> plugin.config().update(x -> x.effects.glowingEnabled = value)));
        items.add(amplifier("Glowing Amplifier", Material.GLOWSTONE, e.glowingAmplifier, value -> plugin.config().update(x -> x.effects.glowingAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Speed", Material.SUGAR, e.speedEnabled,
                List.of("<gray>Grants the holder a Speed buff."),
                value -> plugin.config().update(x -> x.effects.speedEnabled = value)));
        items.add(amplifier("Speed Amplifier", Material.FEATHER, e.speedAmplifier, value -> plugin.config().update(x -> x.effects.speedAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Slowness", Material.SOUL_SAND, e.slownessEnabled,
                List.of("<gray>Cursed trade-off: slows the holder."),
                value -> plugin.config().update(x -> x.effects.slownessEnabled = value)));
        items.add(amplifier("Slowness Amplifier", Material.SOUL_SAND, e.slownessAmplifier, value -> plugin.config().update(x -> x.effects.slownessAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Strength", Material.BLAZE_POWDER, e.strengthEnabled,
                List.of("<gray>Grants the holder a Strength buff."),
                value -> plugin.config().update(x -> x.effects.strengthEnabled = value)));
        items.add(amplifier("Strength Amplifier", Material.BLAZE_POWDER, e.strengthAmplifier, value -> plugin.config().update(x -> x.effects.strengthAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Weakness", Material.FERMENTED_SPIDER_EYE, e.weaknessEnabled,
                List.of("<gray>Cursed trade-off: weakens the holder."),
                value -> plugin.config().update(x -> x.effects.weaknessEnabled = value)));
        items.add(amplifier("Weakness Amplifier", Material.FERMENTED_SPIDER_EYE, e.weaknessAmplifier, value -> plugin.config().update(x -> x.effects.weaknessAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Resistance", Material.SHIELD, e.resistanceEnabled,
                List.of("<gray>Grants the holder a Resistance buff."),
                value -> plugin.config().update(x -> x.effects.resistanceEnabled = value)));
        items.add(amplifier("Resistance Amplifier", Material.SHIELD, e.resistanceAmplifier, value -> plugin.config().update(x -> x.effects.resistanceAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Health Boost", Material.GOLDEN_APPLE, e.healthBoostEnabled,
                List.of("<gray>Grants extra hearts via the Health Boost effect."),
                value -> plugin.config().update(x -> x.effects.healthBoostEnabled = value)));
        items.add(amplifier("Health Boost Amplifier", Material.GOLDEN_APPLE, e.healthBoostAmplifier, value -> plugin.config().update(x -> x.effects.healthBoostAmplifier = (int) value)));

        items.add(GuiWidgets.toggle(this, "Passive: Max Health Modifier", Material.APPLE, e.maxHealthEnabled,
                List.of("<gray>Applies a direct max-health modifier while holding.", "<gray>Negative values are a cursed trade-off;", "<gray>positive values are a legendary buff."),
                value -> plugin.config().update(x -> x.effects.maxHealthEnabled = value)));
        items.add(GuiWidgets.number(this, "Max Health Modifier", Material.APPLE, e.maxHealthHearts,
                0.5, 1.0, 0.0, -20.0, 20.0, false, true, " hearts", "Unlimited", "No change",
                List.of("<gray>Change to the holder's maximum health in hearts.", "<gray>Example: <white>-2</white> = cursed -2 hearts, <white>+2</white> = +2 hearts."),
                value -> plugin.config().update(x -> x.effects.maxHealthHearts = value)));

        // ---- Holder identity ----
        items.add(GuiWidgets.toggle(this, "Colored Holder Nametag", Material.NAME_TAG, e.coloredHolderNametag,
                List.of("<gray>Colors the holder's nametag and tab-list name", "<gray>using the color of their highest mace tier."),
                value -> plugin.config().update(x -> x.effects.coloredHolderNametag = value)));
        items.add(colorCycle("Tier Color: Plain", Material.NAME_TAG, e.plainColor, color -> plugin.config().update(x -> x.effects.plainColor = color)));
        items.add(colorCycle("Tier Color: Density", Material.ANVIL, e.densityColor, color -> plugin.config().update(x -> x.effects.densityColor = color)));
        items.add(colorCycle("Tier Color: Breach", Material.IRON_AXE, e.breachColor, color -> plugin.config().update(x -> x.effects.breachColor = color)));
        items.add(colorCycle("Tier Color: Wind Burst", Material.WIND_CHARGE, e.windBurstColor, color -> plugin.config().update(x -> x.effects.windBurstColor = color)));

        items.add(GuiWidgets.toggle(this, "Announce Holder Join / Leave", Material.BELL, e.announceHolderJoinLeave,
                List.of("<gray>Broadcasts when an Active Mace holder joins", "<gray>or leaves the server."),
                value -> plugin.config().update(x -> x.effects.announceHolderJoinLeave = value)));

        items.add(GuiWidgets.toggle(this, "Announce Ownership Transfer", Material.GOLD_INGOT, e.announceOwnershipTransfer,
                List.of("<gray>Broadcasts when a mace changes hands via", "<gray>kill, pickup, void protection or admin transfer."),
                value -> plugin.config().update(x -> x.effects.announceOwnershipTransfer = value)));
        items.add(textEditor("Ownership Transfer Template", Material.PAPER, e.ownershipTransferTemplate,
                List.of("<gray>MiniMessage broadcast template for ownership changes.", "<gray>Placeholders: {player} {previous} {tier} {serial} {prefix}"),
                "Enter the ownership transfer MiniMessage template <gray>(placeholders: {player} {previous} {tier} {serial})</gray>",
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("Template cannot be empty.");
                    plugin.config().update(x -> x.effects.ownershipTransferTemplate = input);
                    return ChatInputManager.InputResult.ok("Ownership transfer template updated.");
                }));

        // ---- Tracking ----
        List<String> trackModes = Arrays.stream(TrackMode.values()).map(s -> s.label).toList();
        items.add(GuiWidgets.cycle(this, "Locator /am track Mode", Material.COMPASS, trackModes, e.trackMode.ordinal(),
                List.of("<gray>" + e.trackMode.description),
                index -> plugin.config().update(x -> x.effects.trackMode = TrackMode.values()[index])));

        items.add(GuiWidgets.number(this, "Track Update Interval", Material.CLOCK, e.trackUpdateIntervalTicks,
                1, 5, 20, 5, 200, false, false, " ticks", "Unlimited", "5 ticks",
                List.of("<gray>How often the locator compass and ActionBar radar update.", "<gray>20 ticks = once per second."),
                value -> plugin.config().update(x -> x.effects.trackUpdateIntervalTicks = (int) value)));

        items.add(GuiWidgets.number(this, "Track Coordinate Fuzz Radius", Material.COMPASS, e.trackCoordinateFuzzRadius,
                10, 100, 150, 0, 5000, false, false, " blocks", "Unlimited", "Exact coordinates",
                List.of("<gray>Coordinates and compass targets are fuzzed by up to Â± this", "<gray>many blocks, rotating every five minutes.", "<gray>0 reveals exact coordinates."),
                value -> plugin.config().update(x -> x.effects.trackCoordinateFuzzRadius = (int) value)));

        items.add(GuiWidgets.toggle(this, "Track Cross-Dimension", Material.ENDER_EYE, e.trackCrossDimension,
                List.of("<gray>ON: /am track points to holders in other dimensions."),
                value -> plugin.config().update(x -> x.effects.trackCrossDimension = value)));
        items.add(textEditor("Track No-Signal Message", Material.BARRIER, e.trackNoSignalMessage,
                List.of("<gray>ActionBar message when no holder is available", "<gray>in the current dimension."),
                "Enter the no-signal MiniMessage message",
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("Message cannot be empty.");
                    plugin.config().update(x -> x.effects.trackNoSignalMessage = input);
                    return ChatInputManager.InputResult.ok("No-signal message updated.");
                }));

        items.add(GuiWidgets.number(this, "Periodic Coordinate Broadcast", Material.REDSTONE_TORCH, e.periodicCoordinateBroadcastMinutes,
                1, 10, 0, 0, 1440, false, false, " min", "Unlimited", "Off",
                List.of("<gray>0 = off. Otherwise broadcast every holder's fuzzed", "<gray>coordinates every X minutes."),
                value -> plugin.config().update(x -> x.effects.periodicCoordinateBroadcastMinutes = (int) value)));
        items.add(textEditor("Coordinate Broadcast Template", Material.MAP, e.coordinateBroadcastTemplate,
                List.of("<gray>MiniMessage template for periodic coordinate broadcasts.", "<gray>Placeholders: {holder} {world} {x} {y} {z} {fuzz} {tier} {serial}"),
                "Enter the coordinate broadcast MiniMessage template <gray>(placeholders: {holder} {world} {x} {y} {z} {fuzz})</gray>",
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("Template cannot be empty.");
                    plugin.config().update(x -> x.effects.coordinateBroadcastTemplate = input);
                    return ChatInputManager.InputResult.ok("Coordinate broadcast template updated.");
                }));

        // ---- BossBar ----
        items.add(GuiWidgets.toggle(this, "BossBar Enabled", Material.BEACON, e.bossBarEnabled,
                List.of("<gray>Shows a BossBar while Active Mace holders are online", "<gray>or nearby, depending on the mode."),
                value -> plugin.config().update(x -> x.effects.bossBarEnabled = value)));

        List<String> bossModes = Arrays.stream(BossBarMode.values()).map(s -> s.label).toList();
        items.add(GuiWidgets.cycle(this, "BossBar Mode", Material.COMPARATOR, bossModes, e.bossBarMode.ordinal(),
                List.of("<gray>" + e.bossBarMode.description),
                index -> plugin.config().update(x -> x.effects.bossBarMode = BossBarMode.values()[index])));

        items.add(GuiWidgets.number(this, "BossBar Proximity Range", Material.SPYGLASS, e.bossBarRange,
                4, 16, 64, 1, 1000, false, false, " blocks", "Unlimited", "1 block",
                List.of("<gray>Proximity mode only shows the BossBar within", "<gray>this distance of an Active Mace holder."),
                value -> plugin.config().update(x -> x.effects.bossBarRange = value)));
        items.add(colorCycle("BossBar Color", Material.BEACON, e.bossBarColor, color -> plugin.config().update(x -> x.effects.bossBarColor = color)));
        items.add(textEditor("BossBar Title Template", Material.NAME_TAG, e.bossBarTitle,
                List.of("<gray>MiniMessage BossBar title.", "<gray>Placeholders: {holders} {active} {max} {remaining} {nearest} {distance}"),
                "Enter the BossBar title MiniMessage template <gray>(placeholders: {holders} {nearest} {distance} {max} {remaining})</gray>",
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("BossBar title cannot be empty.");
                    plugin.config().update(x -> x.effects.bossBarTitle = input);
                    return ChatInputManager.InputResult.ok("BossBar title updated.");
                }));
        items.add(GuiWidgets.number(this, "BossBar Progress Override", Material.EXPERIENCE_BOTTLE, e.bossBarProgress,
                0.05, 0.25, -1.0, 0.0, 1.0, true, true, "", "Auto (holder pressure)", "0%",
                List.of("<gray>-1 = automatic: global mode uses holder pressure,", "<gray>proximity mode uses distance to the nearest holder.", "<gray>0.0â€“1.0 fixes the bar progress."),
                value -> plugin.config().update(x -> x.effects.bossBarProgress = value)));

        // ---- Bounties ----
        items.add(GuiWidgets.toggle(this, "Bounty System Enabled", Material.GOLD_INGOT, e.bountyEnabled,
                List.of("<gray>Pays whoever kills an Active Mace holder.", "<gray>Reward scales with the victim mace's kill streak."),
                value -> plugin.config().update(x -> x.effects.bountyEnabled = value)));

        List<String> bountyTypes = Arrays.stream(BountyType.values()).map(s -> s.label).toList();
        items.add(GuiWidgets.cycle(this, "Bounty Reward Type", Material.GOLD_BLOCK, bountyTypes, e.bountyType.ordinal(),
                List.of("<gray>" + e.bountyType.description),
                index -> plugin.config().update(x -> x.effects.bountyType = BountyType.values()[index])));

        items.add(GuiWidgets.number(this, "Vault Bounty Base Amount", Material.EMERALD, e.bountyVaultBaseAmount,
                10, 100, 500, 0, 10_000_000, false, false, "", "Unlimited", "None",
                List.of("<gray>Vault money paid for a 0-streak target.", "<gray>Requires Vault + an economy provider."),
                value -> plugin.config().update(x -> x.effects.bountyVaultBaseAmount = value)));
        items.add(GuiWidgets.number(this, "Vault Bounty Per Streak", Material.EMERALD_BLOCK, e.bountyVaultPerStreak,
                10, 100, 250, 0, 10_000_000, false, false, "", "Unlimited", "None",
                List.of("<gray>Extra Vault money per kill-streak point on the victim's mace."),
                value -> plugin.config().update(x -> x.effects.bountyVaultPerStreak = value)));

        items.add(textEditor("Bounty Item Reward Material", Material.DIAMOND, e.bountyItem,
                List.of("<gray>Item given for ITEM_REWARD bounties.", "<gray>Current: <white>" + e.bountyItem + "</white>"),
                "Enter the bounty reward item material <gray>(for example DIAMOND or NETHERITE_INGOT)</gray>",
                input -> {
                    Material material = Material.matchMaterial(input.trim().toUpperCase(Locale.ROOT));
                    if (material == null || material.isAir()) return ChatInputManager.InputResult.error("Unknown item material '" + input + "'.");
                    plugin.config().update(x -> x.effects.bountyItem = material.name());
                    return ChatInputManager.InputResult.ok("Bounty item reward material set to " + material.name() + ".");
                }));
        items.add(GuiWidgets.number(this, "Bounty Item Base Amount", Material.DIAMOND, e.bountyItemBaseAmount,
                1, 5, 2, 0, 64, false, false, " items", "Unlimited", "None",
                List.of("<gray>Base item count for a 0-streak target."),
                value -> plugin.config().update(x -> x.effects.bountyItemBaseAmount = (int) value)));
        items.add(GuiWidgets.number(this, "Bounty Item Per Streak", Material.DIAMOND, e.bountyItemPerStreak,
                1, 5, 1, 0, 64, false, false, " items", "Unlimited", "None",
                List.of("<gray>Extra reward items per kill-streak point."),
                value -> plugin.config().update(x -> x.effects.bountyItemPerStreak = (int) value)));
        items.add(GuiWidgets.number(this, "Bounty Item Max Amount", Material.DIAMOND_BLOCK, e.bountyMaxItemAmount,
                1, 8, 64, 1, 64, false, false, " items", "Unlimited", "1 item",
                List.of("<gray>Upper limit on a single item bounty payout."),
                value -> plugin.config().update(x -> x.effects.bountyMaxItemAmount = (int) value)));

        return items;
    }

    private GuiItem amplifier(String label, Material icon, int current, DoubleConsumer setter) {
        return GuiWidgets.number(this, label, icon, current, 1, 2, 0, 0, 10, false, false, "", "Unlimited", "Level I (amp 0)",
                List.of("<gray>Potion amplifier: 0 = level I, 1 = level II, 2 = level III, â€¦"),
                setter);
    }

    private GuiItem colorCycle(String label, Material icon, ChatColor current, Consumer<ChatColor> setter) {
        int index = Math.max(0, ActiveMacesConfig.GLOW_COLORS.indexOf(current.name()));
        return GuiWidgets.cycle(this, label, icon, ActiveMacesConfig.GLOW_COLORS, index,
                List.of("<gray>Current: <" + current.name().toLowerCase(Locale.ROOT) + ">" + current.name() + "</" + current.name().toLowerCase(Locale.ROOT) + ">"),
                selected -> setter.accept(ChatColor.valueOf(ActiveMacesConfig.GLOW_COLORS.get(selected))));
    }

    private GuiItem textEditor(String label, Material icon, String current, List<String> lore, String prompt, java.util.function.Function<String, ChatInputManager.InputResult> handler) {
        List<String> lines = new ArrayList<>(lore);
        lines.add("");
        String preview = current == null ? "" : current;
        if (preview.length() > 62) preview = preview.substring(0, 59) + "...";
        lines.add("<gray>Current: <white>" + Text.safe(preview) + "</white>");
        lines.add("<yellow>Left-Click <dark_gray>Â»</dark_gray> <gray>Edit via chat input</gray>");
        return GuiItem.of(ItemBuilder.of(icon).name("<white><bold>" + label + "</bold></white>").lore(lines).build(),
                ctx -> plugin.chatInput().request(ctx.player(), prompt, handler));
    }
}

