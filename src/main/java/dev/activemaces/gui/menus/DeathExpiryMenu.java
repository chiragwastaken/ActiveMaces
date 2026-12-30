package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.InactivityAction;
import dev.activemaces.config.ConfigEnums.OnDeathPolicy;
import dev.activemaces.config.ConfigEnums.VoidSpiteMode;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 5 — Death, Dropped Maces & Inactivity Expiry.
 */
public final class DeathExpiryMenu extends AbstractDoubleChestMenu {

    public DeathExpiryMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#ffe066:#ff9f1a><bold>Death & Drops</bold></gradient> <dark_gray>»</dark_gray> <white>Expiry & Anti-Dupe</white>");
    }

    @Override
    protected String bannerTitle() {
        return "DEATH, DROPPED MACES & INACTIVITY EXPIRY";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.TOTEM_OF_UNDYING;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "death";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Death d = cfg.death;
        List<GuiItem> items = new ArrayList<>();

        List<String> deathPolicies = Arrays.stream(OnDeathPolicy.values()).map(p -> p.label).toList();
        items.add(GuiWidgets.cycle(this, "On-Death Policy", Material.TOTEM_OF_UNDYING, deathPolicies, d.onDeathPolicy.ordinal(),
                List.of("<gray>" + d.onDeathPolicy.description,
                        "<gray>DROP: normal death drops. KEEP: keeps maces.",
                        "<gray>DELETE_AND_FREE_SLOT: slot reopens instantly.",
                        "<gray>DIRECT_TO_KILLER: straight into killer's inventory."),
                index -> plugin.config().update(c -> c.death.onDeathPolicy = OnDeathPolicy.values()[index])));

        items.add(GuiWidgets.toggle(this, "Override Keep-Inventory", Material.CHEST, d.overrideKeepInventory,
                List.of("<gray>ON: maces still drop under DROP policy even when", "<gray>the world's keepInventory gamerule is ON.", "<gray>Other items remain safely kept."),
                value -> plugin.config().update(c -> c.death.overrideKeepInventory = value)));

        items.add(GuiWidgets.toggle(this, "Prevent Void Spite Drop", Material.END_STONE, d.preventVoidSpiteDrop,
                List.of("<gray>ON: maces dropped or lost on death in the Void", "<gray>are transferred to the last PvP attacker within 15s,", "<gray>otherwise bounced to the nearest solid block."),
                value -> plugin.config().update(c -> c.death.preventVoidSpiteDrop = value)));

        List<String> voidModes = Arrays.stream(VoidSpiteMode.values()).map(p -> p.label).toList();
        items.add(GuiWidgets.cycle(this, "Void-Spite Protection Mode", Material.ENDER_PEARL, voidModes, d.voidSpiteMode.ordinal(),
                List.of("<gray>" + d.voidSpiteMode.description),
                index -> plugin.config().update(c -> c.death.voidSpiteMode = VoidSpiteMode.values()[index])));

        items.add(GuiWidgets.toggle(this, "Dropped Mace Glow", Material.GLOWSTONE_DUST, d.droppedMaceGlowEnabled,
                List.of("<gray>Makes dropped Active Maces glow in the", "<gray>configured scoreboard team color."),
                value -> plugin.config().update(c -> c.death.droppedMaceGlowEnabled = value)));

        int colorIndex = Math.max(0, ActiveMacesConfig.GLOW_COLORS.indexOf(d.droppedMaceGlowColor.name()));
        items.add(GuiWidgets.cycle(this, "Dropped Mace Glow Color", Material.AMETHYST_SHARD, ActiveMacesConfig.GLOW_COLORS, colorIndex,
                List.of("<gray>Scoreboard team color for glowing dropped maces.", "<gray>Current: <" + d.droppedMaceGlowColor.name().toLowerCase() + ">" + d.droppedMaceGlowColor.name() + "</" + d.droppedMaceGlowColor.name().toLowerCase() + ">"),
                index -> {
                    ChatColor color = ChatColor.valueOf(ActiveMacesConfig.GLOW_COLORS.get(index));
                    plugin.config().update(c -> c.death.droppedMaceGlowColor = color);
                }));

        items.add(GuiWidgets.number(this, "Dropped Mace Pickup Cooldown", Material.CLOCK, d.droppedMacePickupCooldownSeconds,
                1, 5, 3, 0, 300, false, false, "s", "Unlimited", "Instant",
                List.of("<gray>After dropping a mace, the same player", "<gray>cannot pick it back up for this many seconds."),
                value -> plugin.config().update(c -> c.death.droppedMacePickupCooldownSeconds = (int) value)));

        items.add(GuiWidgets.toggle(this, "Dropped Mace Fire/Lava Immunity", Material.MAGMA_CREAM, d.droppedMaceFireLavaImmune,
                List.of("<gray>ON: Netherite-style immunity to fire, lava,", "<gray>cactus and explosions. OFF: those hazards destroy", "<gray>the dropped mace and free its slot."),
                value -> plugin.config().update(c -> c.death.droppedMaceFireLavaImmune = value)));

        items.add(GuiWidgets.number(this, "Dropped Mace Despawn Timer", Material.SOUL_SAND, d.droppedMaceDespawnSeconds,
                1, 15, 300, 0, 86400, true, false, "s", "Never", "Instant",
                List.of("<gray>-1 = never despawn. 300 = vanilla five minutes.", "<gray>Custom value in seconds; tracked and managed by ActiveMaces."),
                value -> plugin.config().update(c -> c.death.droppedMaceDespawnSeconds = (int) value)));

        items.add(GuiWidgets.toggle(this, "Combat-Log Drop", Material.IRON_SWORD, d.combatLogDropEnabled,
                List.of("<gray>Built-in lightweight PvP combat tagger", "<gray>(plus optional CombatLogX detection).", "<gray>Drops carried Active Maces if the holder quits mid-fight."),
                value -> plugin.config().update(c -> c.death.combatLogDropEnabled = value)));

        items.add(GuiWidgets.number(this, "Combat Tag Duration", Material.REDSTONE_TORCH, d.combatTagSeconds,
                1, 5, 15, 1, 300, false, false, "s", "Unlimited", "Off",
                List.of("<gray>How long after PvP damage a player remains", "<gray>combat-tagged for combat-log drops and CombatLogX."),
                value -> plugin.config().update(c -> c.death.combatTagSeconds = (int) value)));

        items.add(GuiWidgets.number(this, "Offline Inactivity Expiry", Material.HOPPER, d.inactivityExpiryHours,
                1, 12, 0, 0, 8760, false, false, "h", "Unlimited", "Off",
                List.of("<gray>0 = disabled. Otherwise, holders inactive for this", "<gray>many hours trigger the inactivity action.", "<gray>Offline data is never edited directly; expiry is lazy."),
                value -> plugin.config().update(c -> c.death.inactivityExpiryHours = (int) value)));

        List<String> inactivityActions = Arrays.stream(InactivityAction.values()).map(p -> p.label).toList();
        items.add(GuiWidgets.cycle(this, "Inactivity Action", Material.COMPOSTER, inactivityActions, d.inactivityAction.ordinal(),
                List.of("<gray>" + d.inactivityAction.description),
                index -> plugin.config().update(c -> c.death.inactivityAction = InactivityAction.values()[index])));

        items.add(GuiWidgets.toggle(this, "Anti-Dupe Detection", Material.SHIELD, d.duplicateDetection,
                List.of("<gray>Maintains the live mace_uuid presence map.", "<gray>If two stacks ever present the same UUID, the duplicate", "<gray>is removed, audited, OPs alerted and Discord notified."),
                value -> plugin.config().update(c -> c.death.duplicateDetection = value)));

        return items;
    }
}
