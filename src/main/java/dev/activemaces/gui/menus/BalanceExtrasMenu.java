package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Menu 7 — Durability, Offhand & Combo Counters (+ WorldGuard world/region blacklist).
 */
public final class BalanceExtrasMenu extends AbstractDoubleChestMenu {

    public BalanceExtrasMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#d0d0d0:#8a8a8a><bold>Balance Extras</bold></gradient> <dark_gray>»</dark_gray> <white>Durability, Offhand & Counters</white>");
    }

    @Override
    protected String bannerTitle() {
        return "DURABILITY, OFFHAND & COMBO COUNTERS";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.ANVIL;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "balance";
    }

    @Override
    protected void resetCategory() {
        plugin.config().update(cfg -> {
            cfg.balance = new ActiveMacesConfig.Balance();
            cfg.combat.worldGuardFlagEnabled = true;
            cfg.combat.worldGuardFlagName = "allow-active-mace";
            cfg.combat.worldGuardBlacklistedRegions = new ArrayList<>();
        });
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Balance b = cfg.balance;
        ActiveMacesConfig.Combat c = cfg.combat;
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.toggle(this, "Indestructible Maces", Material.NETHERITE_INGOT, b.indestructibleMaces,
                List.of("<gray>Marks every Active Mace unbreakable (ItemMeta#setUnbreakable).", "<gray>Applied live to online maces on save/reload."),
                value -> {
                    plugin.config().update(x -> x.balance.indestructibleMaces = value);
                    plugin.tracker().refreshOnlineItemsLater();
                }));

        items.add(GuiWidgets.number(this, "Smash Durability Cost", Material.ANVIL, b.smashDurabilityCost,
                1, 5, 1, 1, 100, false, false, " wear", "Unlimited", "0",
                List.of("<gray>Durability drained per smash attack.", "<gray>1 = vanilla wear. 5 = heavy wear (adds 4 extra damage).", "<gray>Ignored while Indestructible Maces is ON."),
                value -> plugin.config().update(x -> x.balance.smashDurabilityCost = (int) value)));

        items.add(GuiWidgets.toggle(this, "Disable Mace Block Breaking", Material.IRON_PICKAXE, b.disableMaceBlockBreaking,
                List.of("<gray>Prevents accidental durability waste and mining", "<gray>with a Mace in the main hand."),
                value -> plugin.config().update(x -> x.balance.disableMaceBlockBreaking = value)));

        items.add(GuiWidgets.toggle(this, "Anti-Elytra Swap", Material.ELYTRA, b.antiElytraSwap,
                List.of("<gray>After mace combat, blocks toggling Elytra flight", "<gray>for the configured window (EntityToggleGlideEvent)."),
                value -> plugin.config().update(x -> x.balance.antiElytraSwap = value)));

        items.add(GuiWidgets.number(this, "Anti-Elytra Window", Material.ELYTRA, b.antiElytraWindowSeconds,
                0.5, 5.0, 5.0, 0.0, 60.0, false, true, "s", "Unlimited", "Instant",
                List.of("<gray>How long Elytra flight stays locked after mace combat."),
                value -> plugin.config().update(x -> x.balance.antiElytraWindowSeconds = value)));

        items.add(GuiWidgets.toggle(this, "Anti-Riptide Swap", Material.TRIDENT, b.antiRiptideSwap,
                List.of("<gray>After mace combat, cancels Riptide launches", "<gray>for the configured window (PlayerRiptideEvent)."),
                value -> plugin.config().update(x -> x.balance.antiRiptideSwap = value)));

        items.add(GuiWidgets.number(this, "Anti-Riptide Window", Material.TRIDENT, b.antiRiptideWindowSeconds,
                0.5, 5.0, 5.0, 0.0, 60.0, false, true, "s", "Unlimited", "Instant",
                List.of("<gray>How long Riptide stays locked after mace combat."),
                value -> plugin.config().update(x -> x.balance.antiRiptideWindowSeconds = value)));

        items.add(GuiWidgets.toggle(this, "Anti-Wind-Burst Loop", Material.WIND_CHARGE, b.antiWindBurstLoop,
                List.of("<gray>Limits chained Wind Burst smash launches.", "<gray>Exceeding the bounce limit clamps the launch", "<gray>and applies a mace cooldown."),
                value -> plugin.config().update(x -> x.balance.antiWindBurstLoop = value)));

        items.add(GuiWidgets.number(this, "Anti-Wind-Burst Max Bounces", Material.FEATHER, b.antiWindBurstLoopMaxBounces,
                1, 5, 2, 0, 50, false, false, " bounces", "Unlimited", "Every bounce limited",
                List.of("<gray>Maximum Wind Burst launches allowed inside", "<gray>the anti-loop cooldown window."),
                value -> plugin.config().update(x -> x.balance.antiWindBurstLoopMaxBounces = (int) value)));

        items.add(GuiWidgets.number(this, "Anti-Wind-Burst Cooldown Window", Material.CLOCK, b.antiWindBurstCooldownSeconds,
                0.5, 5.0, 4.0, 0.0, 60.0, false, true, "s", "Unlimited", "Instant",
                List.of("<gray>Window for counting Wind Burst bounces and", "<gray>the cooldown applied when the limit is exceeded."),
                value -> plugin.config().update(x -> x.balance.antiWindBurstCooldownSeconds = value)));

        items.add(GuiWidgets.toggle(this, "Block Offhand Mace", Material.SHIELD, b.blockOffhandMace,
                List.of("<gray>Blocks putting an Active Mace in the offhand", "<gray>via F-key or inventory clicks."),
                value -> plugin.config().update(x -> x.balance.blockOffhandMace = value)));

        items.add(GuiWidgets.toggle(this, "Block Totem/Shield Offhand While Wielding", Material.TOTEM_OF_UNDYING, b.blockTotemOrShieldInOffhandWhileWielding,
                List.of("<gray>While an Active Mace is in the main hand, players", "<gray>cannot place a Totem of Undying or Shield in the offhand."),
                value -> plugin.config().update(x -> x.balance.blockTotemOrShieldInOffhandWhileWielding = value)));

        boolean wgReady = plugin.hooks() != null && plugin.hooks().isWorldGuardReady();
        items.add(GuiWidgets.toggle(this, "WorldGuard Custom Flag Check", Material.WHITE_BANNER, c.worldGuardFlagEnabled,
                List.of("<gray>Enforces the custom WorldGuard StateFlag", "<white>" + c.worldGuardFlagName + "</white> <gray>when a mace is used in combat.",
                        "<gray>WorldGuard detected: " + (wgReady ? "<green>yes</green>" : "<red>no — hook inactive</red>")),
                value -> {
                    plugin.config().update(x -> x.combat.worldGuardFlagEnabled = value);
                    if (plugin.hooks() != null) plugin.hooks().reloadWorldGuard();
                }));

        items.add(GuiItem.of(ItemBuilder.of(Material.NAME_TAG)
                .name("<white><bold>WorldGuard Flag Name</bold></white> <dark_gray>»</dark_gray> <aqua>" + c.worldGuardFlagName + "</aqua>")
                .lore("<gray>The custom StateFlag registered with WorldGuard", "<gray>on startup / reload. Default: <white>allow-active-mace</white>.")
                .lore("<gray>Regions with the flag set to <red>DENY</red> block mace combat.")
                .lore("<gray>WorldGuard detected: " + (wgReady ? "<green>yes</green>" : "<red>no</red>"))
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type a new flag name</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(),
                "Enter a WorldGuard flag name <gray>(a-z, 0-9, underscore, hyphen; max 32 chars)</gray>", input -> {
                    String cleaned = input.trim().toLowerCase(Locale.ROOT).replace(' ', '-');
                    if (!cleaned.matches("[a-z0-9_\\-]{1,32}")) return ChatInputManager.InputResult.error("Flag names may only contain a-z, 0-9, _ and - (1-32 chars).");
                    plugin.config().update(x -> x.combat.worldGuardFlagName = cleaned);
                    if (plugin.hooks() != null) plugin.hooks().reloadWorldGuard();
                    return ChatInputManager.InputResult.ok("WorldGuard flag name set to " + cleaned + ".");
                })));

        List<String> regionLore = new ArrayList<>();
        regionLore.add("<gray>Region IDs where Active Mace combat is blocked,");
        regionLore.add("<gray>even if the custom flag is not set.");
        regionLore.add("<gray>Current: <white>" + (c.worldGuardBlacklistedRegions.isEmpty() ? "none" : String.join(", ", c.worldGuardBlacklistedRegions)) + "</white>");
        regionLore.add("");
        regionLore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Manage blacklisted regions</gray>");
        items.add(GuiItem.of(ItemBuilder.of(Material.FILLED_MAP)
                .name("<gradient:#d0d0d0:#8a8a8a><bold>WorldGuard Blacklisted Regions</bold></gradient> <dark_gray>(" + c.worldGuardBlacklistedRegions.size() + ")</dark_gray>")
                .lore(regionLore).glow(!c.worldGuardBlacklistedRegions.isEmpty()).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new ListEditorMenu(plugin, ctx.player(),
                        ListEditorMenu.ListKind.WG_BLACKLIST_REGIONS, () -> new BalanceExtrasMenu(plugin, viewer)))));

        return items;
    }
}
