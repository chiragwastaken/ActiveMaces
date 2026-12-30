package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.GrindstonePolicy;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.tracking.MaceTracker;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 3 — Enchantment Quotas & Level Caps (first-come, first-served locking).
 */
public final class EnchantmentsMenu extends AbstractDoubleChestMenu {

    public EnchantmentsMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#66e0ff:#2f80ed><bold>Enchantments</bold></gradient> <dark_gray>»</dark_gray> <white>Quotas & Level Caps</white>");
    }

    @Override
    protected String bannerTitle() {
        return "ENCHANTMENT QUOTAS & LEVEL CAPS";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.ENCHANTED_BOOK;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "enchanting";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Enchanting en = cfg.enchanting;
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.toggle(this, "Allow Enchanting (Master Toggle)", Material.ENCHANTING_TABLE, en.allowEnchanting,
                List.of("<gray>OFF = strictly unenchantable plain maces only.", "<gray>Enchanting tables, anvils, villagers and loot", "<gray>will refuse every tracked mace enchant."),
                value -> {
                    plugin.config().update(c -> c.enchanting.allowEnchanting = value);
                    plugin.scarcity().scheduleAscensionCheck();
                }));

        items.add(GuiWidgets.toggle(this, "Allow Wind Burst + Damage Enchants", Material.WIND_CHARGE, en.allowWindBurstWithDamageEnchants,
                List.of("<gray>ON: one mace may combine Wind Burst with", "<gray>Density or Breach.", "<gray>OFF: those enchant families are mutually exclusive."),
                value -> plugin.config().update(c -> c.enchanting.allowWindBurstWithDamageEnchants = value)));

        items.add(GuiWidgets.toggle(this, "Block Curse of Vanishing", Material.WITHER_ROSE, en.blockCurseOfVanishing,
                List.of("<gray>Stops spite-vanishing of scarce maces on death.", "<gray>Blocks the curse from enchanting, anvils,", "<gray>trades and loot while ON."),
                value -> plugin.config().update(c -> c.enchanting.blockCurseOfVanishing = value)));

        items.add(GuiWidgets.toggle(this, "Allow Mending Repair", Material.EXPERIENCE_BOTTLE, en.allowMendingRepair,
                List.of("<gray>ON: Mending may be claimed and may repair maces.", "<gray>OFF: Mending is rejected and XP repair is cancelled."),
                value -> plugin.config().update(c -> c.enchanting.allowMendingRepair = value)));

        items.add(GuiWidgets.toggle(this, "Allow Breeze Rod Anvil Repair", Material.BREEZE_ROD, en.allowBreezeRodAnvilRepair,
                List.of("<gray>Lets players repair an Active Mace with", "<gray>Breeze Rods in an anvil."),
                value -> plugin.config().update(c -> c.enchanting.allowBreezeRodAnvilRepair = value)));

        items.add(GuiWidgets.toggle(this, "Allow Mace Combining", Material.ANVIL, en.allowMaceCombining,
                List.of("<gray>Lets two maces be combined in an anvil or grindstone.", "<gray>The sacrificed mace's slot and claims are freed", "<gray>and the result can claim its enchantments."),
                value -> plugin.config().update(c -> c.enchanting.allowMaceCombining = value)));

        List<String> grindstoneOptions = Arrays.stream(GrindstonePolicy.values()).map(p -> p.label).toList();
        items.add(GuiWidgets.cycle(this, "Grindstone Policy", Material.GRINDSTONE, grindstoneOptions, en.grindstonePolicy.ordinal(),
                List.of("<gray>" + en.grindstonePolicy.description),
                index -> {
                    plugin.config().update(c -> c.enchanting.grindstonePolicy = GrindstonePolicy.values()[index]);
                    plugin.scarcity().scheduleAscensionCheck();
                }));

        items.add(GuiWidgets.toggle(this, "Strip Locked Enchants from Loot", Material.CHEST, en.stripLockedEnchantsFromLoot,
                List.of("<gray>Removes locked / over-cap mace enchants from", "<gray>loot-generated books when ON."),
                value -> plugin.config().update(c -> c.enchanting.stripLockedEnchantsFromLoot = value)));

        items.add(GuiWidgets.toggle(this, "Enforce Villager Trades", Material.EMERALD, en.enforceVillagerTrades,
                List.of("<gray>Removes librarian trades whose result contains", "<gray>a locked or over-cap tracked mace enchant."),
                value -> plugin.config().update(c -> c.enchanting.enforceVillagerTrades = value)));

        for (MaceEnchant enchant : MaceEnchant.values()) {
            int claimed = plugin.scarcity().claimedCount(enchant);
            int quota = en.quotas.getOrDefault(enchant, enchant.defaultQuota());
            boolean locked = plugin.scarcity().isEnchantLocked(enchant, cfg);
            items.add(GuiWidgets.number(this, "Quota: " + enchant.display(), icon(enchant), quota,
                    1, 5, enchant.defaultQuota(), 0, 10000, true, false, "", "Unlimited", "Banned",
                    List.of("<gray>Server-wide first-come claim limit for", "<gray>" + enchant.display() + " on Active Maces.",
                            "<gray>Claimed: <white>" + claimed + "</white> <dark_gray>|</dark_gray> <gray>Status: " + (locked ? "<red>LOCKED</red>" : "<green>OPEN</green>")),
                    value -> {
                        plugin.config().update(c -> c.enchanting.quotas.put(enchant, (int) value));
                        plugin.scarcity().scheduleAscensionCheck();
                    }));
        }

        for (MaceEnchant enchant : MaceEnchant.values()) {
            int current = en.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
            items.add(GuiWidgets.number(this, "Max Level: " + enchant.display(), Material.EXPERIENCE_BOTTLE, current,
                    1, 5, enchant.defaultMaxLevel(), 0, enchant.vanillaMaxLevel(), false, false, "", "Unlimited", "Disabled",
                    List.of("<gray>Highest level of " + enchant.display() + " allowed", "<gray>on a mace or generated book.", "<gray>Vanilla max: <white>" + MaceTracker.roman(enchant.vanillaMaxLevel()) + "</white> <dark_gray>|</dark_gray> <gray>Current: <yellow>" + (current <= 0 ? "disabled" : MaceTracker.roman(current)) + "</yellow>"),
                    value -> plugin.config().update(c -> c.enchanting.maxLevels.put(enchant, (int) value))));
        }

        return items;
    }

    private static Material icon(MaceEnchant enchant) {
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
}
