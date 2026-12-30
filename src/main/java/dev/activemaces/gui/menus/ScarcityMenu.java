package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.UntrackedPolicy;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Menu 2 — Scarcity, Caps & Ascension Purge.
 */
public final class ScarcityMenu extends AbstractDoubleChestMenu {

    public ScarcityMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>Scarcity</bold></gradient> <dark_gray>»</dark_gray> <white>Caps & Ascension Purge</white>");
    }

    @Override
    protected String bannerTitle() {
        return "SCARCITY, CAPS & ASCENSION PURGE";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.HEAVY_CORE;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "scarcity";
    }

    private void apply(Consumer<ActiveMacesConfig> mutator) {
        plugin.config().update(mutator);
        plugin.scarcity().scheduleAscensionCheck();
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Scarcity sc = cfg.scarcity;
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiItem.display(ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>Live Scarcity Overview</bold></gradient>")
                .lore("<gray>Active maces: <white>" + plugin.tracker().activeCount() + "</white> <dark_gray>|</dark_gray> <gray>Remaining: " + (plugin.scarcity().remainingGlobal() < 0 ? "<gold>Unlimited</gold>" : "<green>" + plugin.scarcity().remainingGlobal() + "</green>") + "</gray>")
                .lore("<gray>Plain maces: <white>" + plugin.scarcity().plainCount() + "</white> <dark_gray>|</dark_gray> <gray>Ascension lock: " + (plugin.scarcity().isAscensionLocked() ? "<red><bold>ACTIVE</bold></red>" : "<green>open</green>") + "</gray>")
                .lore("<gray>Global forge cooldown remaining: <yellow>" + Text.duration(plugin.scarcity().globalCraftCooldownRemainingMillis()) + "</yellow>")
                .glow(true).build()));

        items.add(GuiWidgets.number(this, "Max Total Maces", Material.HEAVY_CORE, sc.maxTotalMaces,
                1, 5, 2, 0, 100000, true, false, "", "Unlimited", "Disabled",
                List.of("<gray>Server-wide cap on Active Maces.", "<gray>-1 = unlimited, 0 = mace creation disabled."),
                value -> apply(cfg2 -> cfg2.scarcity.maxTotalMaces = (int) value)));

        items.add(GuiWidgets.number(this, "Max Unenchanted Maces", Material.MACE, sc.maxUnenchantedMaces,
                1, 5, 4, 0, 100000, true, false, "", "Unlimited", "Disabled",
                List.of("<gray>Separate cap for plain maces with zero claims.", "<gray>Example: 4 plain maces even when total cap is lower."),
                value -> apply(cfg2 -> cfg2.scarcity.maxUnenchantedMaces = (int) value)));

        items.add(GuiWidgets.number(this, "Max Maces Per Player", Material.PLAYER_HEAD, sc.maxPerPlayer,
                1, 5, 1, 0, 1000, true, false, "", "Unlimited", "Nobody",
                List.of("<gray>How many Active Maces one player may hold.", "<gray>Stored (non-dropped) maces still count toward ownership."),
                value -> apply(cfg2 -> cfg2.scarcity.maxPerPlayer = (int) value)));

        items.add(GuiWidgets.toggle(this, "Enforce One-by-One Crafting", Material.CRAFTING_TABLE, sc.enforceOneByOneCrafting,
                List.of("<gray>Blocks shift-click bulk crafting of maces", "<gray>so multiple maces can never pass the cap in one tick."),
                value -> apply(cfg2 -> cfg2.scarcity.enforceOneByOneCrafting = value)));

        items.add(GuiWidgets.number(this, "Global Craft Cooldown", Material.CLOCK, sc.globalCraftCooldownSeconds,
                1, 10, 0, 0, 86400, false, false, "s", "Unlimited", "Off",
                List.of("<gray>Server-wide wait after a mace is destroyed", "<gray>before a replacement can be forged."),
                value -> apply(cfg2 -> cfg2.scarcity.globalCraftCooldownSeconds = (int) value)));

        List<String> policies = Arrays.stream(UntrackedPolicy.values()).map(p -> p.label).toList();
        items.add(GuiWidgets.cycle(this, "Untracked / Legacy Mace Policy", Material.BARREL, policies, sc.untrackedMacePolicy.ordinal(),
                List.of("<gray>Applied to maces without ActiveMaces PDC tags:", "<gray>creative items, /give maces and old plugin items.", "<gray>" + sc.untrackedMacePolicy.description),
                index -> apply(cfg2 -> cfg2.scarcity.untrackedMacePolicy = UntrackedPolicy.values()[index])));

        items.add(GuiWidgets.toggle(this, "Track Creative & Command Maces", Material.COMMAND_BLOCK, sc.trackCreativeAndCommandMaces,
                List.of("<gray>When ON, maces pulled from Creative or /give", "<gray>are adopted and count against caps and quotas."),
                value -> apply(cfg2 -> cfg2.scarcity.trackCreativeAndCommandMaces = value)));

        items.add(GuiWidgets.toggle(this, "Allow activemaces.bypass Permission", Material.NAME_TAG, sc.allowBypassPermission,
                List.of("<gray>Lets holders of <white>activemaces.bypass</white> exceed caps,", "<gray>claim full quotas, bypass storage blocks", "<gray>and bypass cooldowns / crafting locks."),
                value -> apply(cfg2 -> cfg2.scarcity.allowBypassPermission = value)));

        items.add(GuiWidgets.toggle(this, "Ascension Purge Master Toggle", Material.NETHER_STAR, sc.ascension.enabled,
                List.of("<gray>When every enabled trigger enchant quota is full,", "<gray>all lesser maces are revoked instantly.", "<gray>Only trigger-claiming legendary maces remain."),
                value -> apply(cfg2 -> cfg2.scarcity.ascension.enabled = value)));

        for (MaceEnchant enchant : MaceEnchant.values()) {
            boolean active = sc.ascension.triggerEnchants.contains(enchant);
            items.add(GuiWidgets.toggle(this, "Purge Trigger: " + enchant.display(), triggerIcon(enchant), active,
                    List.of("<gray>Require the <white>" + enchant.display() + "</white> quota to be full", "<gray>for the Ascension Purge to fire.", "<gray>ALL enabled triggers must be full."),
                    value -> apply(cfg2 -> {
                        if (value) {
                            if (!cfg2.scarcity.ascension.triggerEnchants.contains(enchant)) cfg2.scarcity.ascension.triggerEnchants.add(enchant);
                        } else {
                            cfg2.scarcity.ascension.triggerEnchants.remove(enchant);
                        }
                    })));
        }

        items.add(GuiWidgets.toggle(this, "Refund Heavy Core on Purge", Material.HEAVY_CORE, sc.ascension.refundHeavyCoreOnPurge,
                List.of("<gray>When a mace is shattered by Ascension Purge,", "<gray>drop one Heavy Core at its location instead of burning it."),
                value -> apply(cfg2 -> cfg2.scarcity.ascension.refundHeavyCoreOnPurge = value)));

        int triggerCount = sc.ascension.triggerEnchants.size();
        items.add(GuiItem.of(ItemBuilder.of(Material.TNT)
                .name("<dark_red><bold>Manual Purge Now</bold></dark_red>")
                .lore("<gray>Immediately shatter every Active Mace that", "<gray>does not claim any configured trigger enchant.")
                .lore("<gray>Current keep rule: <white>" + (triggerCount == 0 ? "no triggers — all active maces are lesser" : "keep maces claiming any of " + triggerSummary(sc)) + "</white>")
                .blank().lore("<red>Requires 2-step confirmation.</red>")
                .build(), ctx -> plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                "Manual Ascension Purge", List.of(
                "Shatter every Active Mace that does not claim a trigger enchant.",
                "Slots and enchant quotas reopen immediately.",
                triggerCount == 0 ? "<red>No trigger enchants are enabled — this would purge every active mace!</red>" : "Legendary survivors: maces claiming " + triggerSummary(sc) + ".",
                "This cannot be undone."),
                Material.TNT, "Purge Now", player -> {
            int purged = plugin.scarcity().performAscensionPurge(true, player.getName(), player);
            if (purged > 0) {
                player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Manual Ascension Purge shattered <white>" + purged + "</white> lesser mace(s).</green>"));
                GuiSounds.save(player);
            } else {
                player.sendMessage(Text.parse(plugin.config().get().prefix + "<yellow>No lesser maces were eligible for purge.</yellow>"));
                GuiSounds.error(player);
            }
        }, () -> this))));

        return items;
    }

    private static Material triggerIcon(MaceEnchant enchant) {
        return switch (enchant) {
            case DENSITY -> Material.ANVIL;
            case BREACH -> Material.IRON_AXE;
            case WIND_BURST -> Material.WIND_CHARGE;
            case MENDING -> Material.EXPERIENCE_BOTTLE;
            case UNBREAKING -> Material.OBSIDIAN;
            case FIRE_ASPECT -> Material.BLAZE_POWDER;
            case SMITE -> Material.GOLDEN_SWORD;
            case BANE_OF_ARTHROPODS -> Material.SPIDER_EYE;
            case CURSE_OF_VANISHING -> Material.WITHER_ROSE;
        };
    }

    private static String triggerSummary(ActiveMacesConfig.Scarcity sc) {
        if (sc.ascension.triggerEnchants.isEmpty()) return "none";
        StringBuilder builder = new StringBuilder();
        for (MaceEnchant enchant : sc.ascension.triggerEnchants) {
            if (builder.length() > 0) builder.append(" + ");
            builder.append(enchant.display());
        }
        return builder.toString();
    }
}
