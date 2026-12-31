package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ClickContext;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 1 — Main Dashboard: live server banner + 10 category tiles in a centered 5×2 showcase.
 */
public final class MainHubMenu extends AbstractDoubleChestMenu {

    // Centered 5x2 showcase inside the 7-wide content canvas: one empty column on each side.
    private static final int[] TILE_SLOTS = {20, 21, 22, 23, 24, 29, 30, 31, 32, 33};

    public MainHubMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>ActiveMaces</bold></gradient> <dark_gray>»</dark_gray> <white>Command Center</white>");
    }

    @Override
    protected String bannerTitle() {
        return "ACTIVE MACES COMMAND CENTER";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.MACE;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new PlayerCodexMenu(plugin, viewer, () -> new MainHubMenu(plugin, viewer));
    }

    @Override
    protected GuiItem contextAction() {
        return GuiItem.of(ItemBuilder.of(Material.COMPARATOR)
                .name("<gradient:#ffcc33:#ff7b00><bold>Presets & System</bold></gradient>")
                .lore("<gray>One-click presets, SQLite snapshots</gray>")
                .lore("<gray>and the Player Codex toggle.</gray>")
                .blank()
                .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open Presets & System</gray>")
                .build(), ctx -> plugin.guiManager().open(ctx.player(), new PresetsSystemMenu(plugin, ctx.player())));
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<GuiItem> items = new ArrayList<>();
        items.add(tile(Material.HEAVY_CORE, "<gradient:#ffcc33:#ff7b00><bold>Scarcity, Caps & Ascension Purge</bold></gradient>", List.of(
                "<gray>Global cap: <white>" + (cfg.scarcity.maxTotalMaces < 0 ? "Unlimited" : cfg.scarcity.maxTotalMaces == 0 ? "Disabled" : cfg.scarcity.maxTotalMaces) + "</white> <dark_gray>|</dark_gray> <gray>Plain cap: <white>" + (cfg.scarcity.maxUnenchantedMaces < 0 ? "Unlimited" : cfg.scarcity.maxUnenchantedMaces) + "</white>",
                "<gray>Per player: <white>" + (cfg.scarcity.maxPerPlayer < 0 ? "Unlimited" : cfg.scarcity.maxPerPlayer) + "</white> <dark_gray>|</dark_gray> <gray>1-by-1 craft: " + onOff(cfg.scarcity.enforceOneByOneCrafting) + "</gray>",
                "<gray>Ascension Purge: " + onOff(cfg.scarcity.ascension.enabled) + " <dark_gray>|</dark_gray> <gray>Lock: " + (plugin.scarcity().isAscensionLocked() ? "<red>ACTIVE</red>" : "<green>open</green>") + "</gray>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new ScarcityMenu(plugin, ctx.player()))));

        long locked = 0;
        for (MaceEnchant enchant : MaceEnchant.values()) if (plugin.scarcity().isEnchantLocked(enchant, cfg)) locked++;
        items.add(tile(Material.ENCHANTED_BOOK, "<gradient:#66e0ff:#2f80ed><bold>Enchantment Quotas & Level Caps</bold></gradient>", List.of(
                "<gray>Enchanting: " + onOff(cfg.enchanting.allowEnchanting) + " <dark_gray>|</dark_gray> <gray>Locked enchants: <yellow>" + locked + "</yellow>/" + MaceEnchant.values().length + "</gray>",
                "<gray>Density <aqua>" + plugin.scarcity().claimedCount(MaceEnchant.DENSITY) + "</aqua> <dark_gray>|</dark_gray> <red>Breach " + plugin.scarcity().claimedCount(MaceEnchant.BREACH) + "</red> <dark_gray>|</dark_gray> <light_purple>Wind Burst " + plugin.scarcity().claimedCount(MaceEnchant.WIND_BURST) + "</light_purple>",
                "<gray>Grindstone policy: <white>" + cfg.enchanting.grindstonePolicy.label + "</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new EnchantmentsMenu(plugin, ctx.player()))));

        items.add(tile(Material.ENDER_CHEST, "<gradient:#b388ff:#7c4dff><bold>Storage Modes, Anti-Hoarding & Cmd Blocks</bold></gradient>", List.of(
                "<gray>Policy: <white>" + cfg.storage.policy.label + "</white>",
                "<gray>Blocked commands while carrying: <yellow>" + cfg.storage.blockedCommandsWhileCarrying.size() + "</yellow>",
                "<gray>Anvil <white>" + onOff(cfg.storage.allowAnvilWorkstation) + "</white> <dark_gray>|</dark_gray> <gray>Enchant <white>" + onOff(cfg.storage.allowEnchantingTableWorkstation) + "</white> <dark_gray>|</dark_gray> <gray>Grindstone <white>" + onOff(cfg.storage.allowGrindstoneWorkstation) + "</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new StorageMenu(plugin, ctx.player(), 0))));

        items.add(tile(Material.TOTEM_OF_UNDYING, "<gradient:#ffe066:#ff9f1a><bold>Death, Dropped Maces & Inactivity</bold></gradient>", List.of(
                "<gray>On death: <white>" + cfg.death.onDeathPolicy.label + "</white> <dark_gray>|</dark_gray> <gray>override keepInv: " + onOff(cfg.death.overrideKeepInventory) + "</gray>",
                "<gray>Dropped glow: " + onOff(cfg.death.droppedMaceGlowEnabled) + " <dark_gray>|</dark_gray> <gray>Despawn: <white>" + (cfg.death.droppedMaceDespawnSeconds < 0 ? "Never" : cfg.death.droppedMaceDespawnSeconds + "s") + "</white></gray>",
                "<gray>Inactivity expiry: <white>" + (cfg.death.inactivityExpiryHours <= 0 ? "Off" : cfg.death.inactivityExpiryHours + "h") + "</white> <dark_gray>|</dark_gray> <gray>Combat-log drop: " + onOff(cfg.death.combatLogDropEnabled) + "</gray>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new DeathExpiryMenu(plugin, ctx.player()))));

        items.add(tile(Material.DIAMOND_SWORD, "<gradient:#ff6b6b:#c92a2a><bold>Combat, Damage, Fall & Cooldowns</bold></gradient>", List.of(
                "<gray>Hard damage cap: <white>" + (cfg.combat.hardMaxDamageCap < 0 ? "Off" : cfg.combat.hardMaxDamageCap + " HP") + "</white> <dark_gray>|</dark_gray> <gray>Min leave: <white>" + cfg.combat.leaveTargetMinHearts + " hearts</white>",
                "<gray>Smash cooldown: <white>" + cfg.combat.maceCooldownSeconds + "s</white> <dark_gray>|</dark_gray> <gray>Scope: <white>" + cfg.combat.maceCooldownScope.label + "</white>",
                "<gray>PvP damage: " + onOff(!cfg.combat.disablePvpDamage) + " <dark_gray>|</dark_gray> <gray>Fall reduction: <white>" + TextNumber.number(cfg.combat.fallDamageReductionOnSmashPercent) + "%</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new CombatMenu(plugin, ctx.player()))));

        items.add(tile(Material.ANVIL, "<gradient:#d0d0d0:#8a8a8a><bold>Durability, Offhand & Combo Counters</bold></gradient>", List.of(
                "<gray>Indestructible: " + onOff(cfg.balance.indestructibleMaces) + " <dark_gray>|</dark_gray> <gray>Smash wear: <white>" + cfg.balance.smashDurabilityCost + "</white>",
                "<gray>Anti-Elytra: " + onOff(cfg.balance.antiElytraSwap) + " <dark_gray>|</dark_gray> <gray>Anti-Riptide: " + onOff(cfg.balance.antiRiptideSwap) + " <dark_gray>|</dark_gray> <gray>Wind loop limit: " + onOff(cfg.balance.antiWindBurstLoop) + "</gray>",
                "<gray>Offhand mace block: " + onOff(cfg.balance.blockOffhandMace) + " <dark_gray>|</dark_gray> <gray>WG regions blocked: <white>" + cfg.combat.worldGuardBlacklistedRegions.size() + "</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new BalanceExtrasMenu(plugin, ctx.player()))));

        items.add(tile(Material.CRAFTING_TABLE, "<gradient:#8be9a8:#2ecc71><bold>Custom 3×3 Recipe, Vaults & Ritual</bold></gradient>", List.of(
                "<gray>Custom recipe: " + onOff(cfg.acquisition.customRecipeEnabled) + " <dark_gray>|</dark_gray> <gray>Vanilla recipe disabled: " + onOff(cfg.acquisition.disableVanillaRecipe) + "</gray>",
                "<gray>Heavy Core cap: <white>" + (cfg.acquisition.heavyCoreMaxCap < 0 ? "Unlimited" : cfg.acquisition.heavyCoreMaxCap) + "</white> <dark_gray>|</dark_gray> <gray>Vault fallback: <white>" + cfg.acquisition.vaultFallbackReward + "</white>",
                "<gray>Forging ritual: " + onOff(cfg.acquisition.forgingRitual.enabled) + " <dark_gray>|</dark_gray> <gray>Duration: <white>" + cfg.acquisition.forgingRitual.durationSeconds + "s</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new RecipeRitualMenu(plugin, ctx.player(), 0))));

        int passive = 0;
        if (cfg.effects.glowingEnabled) passive++;
        if (cfg.effects.speedEnabled) passive++;
        if (cfg.effects.slownessEnabled) passive++;
        if (cfg.effects.strengthEnabled) passive++;
        if (cfg.effects.weaknessEnabled) passive++;
        if (cfg.effects.resistanceEnabled) passive++;
        if (cfg.effects.healthBoostEnabled) passive++;
        if (cfg.effects.maxHealthEnabled) passive++;
        items.add(tile(Material.RECOVERY_COMPASS, "<gradient:#5eead4:#0d9488><bold>Holder Buffs, Nametags, Tracking & Bounties</bold></gradient>", List.of(
                "<gray>Passive effects: <white>" + passive + " active</white> <dark_gray>|</dark_gray> <gray>Scope: <white>" + cfg.effects.effectScope.label + "</white>",
                "<gray>Colored nametag: " + onOff(cfg.effects.coloredHolderNametag) + " <dark_gray>|</dark_gray> <gray>Track: <white>" + cfg.effects.trackMode.label + "</white> <dark_gray>|</dark_gray> <gray>BossBar: " + onOff(cfg.effects.bossBarEnabled) + "</gray>",
                "<gray>Bounty: " + onOff(cfg.effects.bountyEnabled) + " <dark_gray>|</dark_gray> <gray>Periodic coords: <white>" + (cfg.effects.periodicCoordinateBroadcastMinutes <= 0 ? "Off" : cfg.effects.periodicCoordinateBroadcastMinutes + "m") + "</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new EffectsBountyMenu(plugin, ctx.player()))));

        int enabledEvents = 0;
        NotificationCounts counts = countNotifications(cfg);
        items.add(tile(Material.BELL, "<gradient:#feca57:#ff6b6b><bold>Broadcasts, Smash FX, Lore & Discord</bold></gradient>", List.of(
                "<gray>Chat events: <white>" + counts.chat + "</white>/9 <dark_gray>|</dark_gray> <gray>Titles: <white>" + counts.title + "</white>/9 <dark_gray>|</dark_gray> <gray>Discord events: <white>" + counts.discord + "</white>/9</gray>",
                "<gray>Smash FX: particle " + onOff(cfg.notifications.smashParticleEnabled) + " <dark_gray>|</dark_gray> <gray>sound " + onOff(cfg.notifications.smashSoundEnabled) + " <dark_gray>|</dark_gray> <gray>lethal lightning " + onOff(cfg.notifications.lethalSmashLightning) + "</gray>",
                "<gray>Discord webhook: " + (dev.activemaces.util.DiscordWebhookService.isValidWebhookUrl(cfg.notifications.discordWebhookUrl) ? "<green>configured</green>" : "<red>not set</red>") + " <dark_gray>|</dark_gray> <gray>Dominant: <white>" + counts.dominant + "</white>"
        ), ctx -> plugin.guiManager().open(ctx.player(), new NotificationsMenu(plugin, ctx.player()))));

        items.add(tile(Material.MACE, "<gradient:#ffcc33:#ff7b00><bold>Active & Dropped Maces Registry + Presets</bold></gradient>", List.of(
                "<gray>Tracked maces: <white>" + plugin.tracker().allRecords().size() + "</white> <dark_gray>|</dark_gray> <gray>Active: <green>" + plugin.tracker().activeCount() + "</green> <dark_gray>|</dark_gray> <gray>Audit entries: <white>" + plugin.database().countAudit() + "</white>",
                "<gray>Inspect every mace, teleport to holders,</gray>",
                "<gray>revoke, strip, change owner or mint replacements.</gray>",
                "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Registry</gray> <dark_gray>|</dark_gray> <yellow>Right-Click <dark_gray>»</dark_gray> <gray>Presets & System</gray>"
        ), ctx -> {
            if (ctx.right()) plugin.guiManager().open(ctx.player(), new PresetsSystemMenu(plugin, ctx.player()));
            else plugin.guiManager().open(ctx.player(), new RegistryMenu(plugin, ctx.player()));
        }));

        return items;
    }

    private record NotificationCounts(int chat, int title, int discord, String dominant) {
    }

    private NotificationCounts countNotifications(ActiveMacesConfig cfg) {
        int chat = 0, title = 0, discord = 0;
        dev.activemaces.config.ActiveMacesConfig.EventSettings[] all = {
                cfg.notifications.forged, cfg.notifications.enchantClaimed, cfg.notifications.ascensionPurge,
                cfg.notifications.destroyed, cfg.notifications.stolenOnKill, cfg.notifications.holderJoinLeave,
                cfg.notifications.expired, cfg.notifications.dupeAlert, cfg.notifications.bountyClaimed
        };
        for (var s : all) {
            if (s.chat) chat++;
            if (s.title) title++;
            if (s.discord) discord++;
        }
        String dominant = chat >= title && chat >= discord ? "Chat" : (title >= discord ? "Title" : "Discord");
        return new NotificationCounts(chat, title, discord, dominant);
    }

    private static String onOff(boolean value) {
        return value ? "<green>ON</green>" : "<red>OFF</red>";
    }

    private static final class TextNumber {
        static String number(double value) {
            return dev.activemaces.util.Text.number(value);
        }
    }

    private GuiItem tile(Material icon, String name, List<String> lore, java.util.function.Consumer<ClickContext> action) {
        return GuiItem.of(ItemBuilder.of(icon).name(name).lore(lore).glow(true).build(), action);
    }

    @Override
    protected boolean customLayoutActive() {
        return true;
    }

    @Override
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        ItemStack filler = ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE).name(" ").hideTooltip(true).build();
        for (int slot : INNER_SLOTS) items[slot] = filler.clone();
        for (int i = 0; i < TILE_SLOTS.length && i < content.size(); i++) {
            GuiItem item = content.get(i);
            if (item != null && item.icon() != null) items[TILE_SLOTS[i]] = item.icon().clone();
        }
    }

    @Override
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        for (int i = 0; i < TILE_SLOTS.length; i++) {
            if (ctx.slot() == TILE_SLOTS[i] && i < content.size()) {
                GuiItem item = content.get(i);
                if (item != null && item.action() != null) item.action().accept(ctx);
                return;
            }
        }
    }
}
