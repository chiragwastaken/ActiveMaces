package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceTier;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Read-only Player Mace Codex opened by /activemaces for non-administrators (and previewable from
 * the Main Dashboard via the Back button).
 */
public final class PlayerCodexMenu extends AbstractDoubleChestMenu {

    private final Supplier<AbstractDoubleChestMenu> back;

    public PlayerCodexMenu(ActiveMacesPlugin plugin, Player viewer, Supplier<AbstractDoubleChestMenu> back) {
        super(plugin, viewer, "<gradient:#66e0ff:#2f80ed><bold>Mace Codex</bold></gradient> <dark_gray>»</dark_gray> <white>Server Rules & Holders</white>");
        this.back = back;
    }

    @Override
    protected String bannerTitle() {
        return "PLAYER MACE CODEX";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.BOOK;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of(
                "<gray>Read-only overview of every active mace,</gray>",
                "<gray>claimed enchantment quota and server rule.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return back;
    }

    @Override
    protected GuiItem contextAction() {
        return null;
    }

    @Override
    protected GuiItem quickShortcut() {
        return GuiItem.display(ItemBuilder.of(Material.PAPER)
                .name("<aqua><bold>Read-Only Codex</bold></aqua>")
                .lore("<gray>Any administrator can change every option</gray>")
                .lore("<gray>live from the 6×9 Double-Chest dashboard.</gray>")
                .lore("<gray>Run <white>/am track</white> to locate the nearest holder.</gray>")
                .build());
    }

    @Override
    protected boolean canSaveReload() {
        return false;
    }

    @Override
    protected String resetSectionId() {
        return null;
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<GuiItem> items = new ArrayList<>();

        int onlineHolders = 0;
        int active = 0;
        for (MaceRecord record : plugin.tracker().activeRecords()) {
            active++;
            if (record.holderUuid != null) {
                try {
                    if (Bukkit.getPlayer(UUID.fromString(record.holderUuid)) != null) onlineHolders++;
                } catch (Exception ignored) {
                }
            }
        }
        int remaining = plugin.scarcity().remainingGlobal();
        int finalOnlineHolders = onlineHolders;
        int finalActive = active;
        items.add(GuiItem.display(ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>Server Mace Slots</bold></gradient>")
                .lore("<gray>Active maces: <white>" + active + "</white> <dark_gray>|</dark_gray> <gray>Cap: <white>" + (cfg.scarcity.maxTotalMaces < 0 ? "Unlimited" : cfg.scarcity.maxTotalMaces == 0 ? "Disabled" : cfg.scarcity.maxTotalMaces) + "</white>")
                .lore("<gray>Remaining slots: " + (remaining < 0 ? "<gold>Unlimited</gold>" : "<green>" + remaining + "</green>") + "</gray>")
                .lore("<gray>Owned by online holders: <white>" + finalOnlineHolders + "</white> <dark_gray>|</dark_gray> <gray>Active records: <white>" + finalActive + "</white>")
                .lore("<gray>Plain maces: <white>" + plugin.scarcity().plainCount() + "</white><gray>/</gray><white>" + (cfg.scarcity.maxUnenchantedMaces < 0 ? "∞" : cfg.scarcity.maxUnenchantedMaces) + "</white> <dark_gray>|</dark_gray> <gray>Per player: <white>" + (cfg.scarcity.maxPerPlayer < 0 ? "∞" : cfg.scarcity.maxPerPlayer) + "</white>")
                .glow(true).build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.ENDER_CHEST)
                .name("<gradient:#b388ff:#7c4dff><bold>Storage Rules</bold></gradient>")
                .lore("<gray>Mode: <white>" + cfg.storage.policy.label + "</white>")
                .lore("<gray>" + cfg.storage.policy.description + "</gray>")
                .lore("<gray>Allowed storage: <white>" + allowedStorage(cfg) + "</white>")
                .lore("<gray>Blocked commands while carrying: <yellow>" + cfg.storage.blockedCommandsWhileCarrying.size() + "</yellow>")
                .build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.TOTEM_OF_UNDYING)
                .name("<gradient:#ffe066:#ff9f1a><bold>Death & Dropped Mace Rules</bold></gradient>")
                .lore("<gray>On death: <white>" + cfg.death.onDeathPolicy.label + "</white> <dark_gray>|</dark_gray> <gray>Override keepInventory: " + onOff(cfg.death.overrideKeepInventory) + "</gray>")
                .lore("<gray>Dropped glow: " + onOff(cfg.death.droppedMaceGlowEnabled) + (cfg.death.droppedMaceGlowEnabled ? " <" + cfg.death.droppedMaceGlowColor.name().toLowerCase() + ">(" + cfg.death.droppedMaceGlowColor.name() + ")</" + cfg.death.droppedMaceGlowColor.name().toLowerCase() + ">" : "") + "</gray>")
                .lore("<gray>Pickup cooldown: <white>" + cfg.death.droppedMacePickupCooldownSeconds + "s</white> <dark_gray>|</dark_gray> <gray>Fire/lava immune: " + onOff(cfg.death.droppedMaceFireLavaImmune) + "</gray>")
                .lore("<gray>Despawn: <white>" + (cfg.death.droppedMaceDespawnSeconds < 0 ? "Never" : cfg.death.droppedMaceDespawnSeconds + "s") + "</white> <dark_gray>|</dark_gray> <gray>Combat-log drop: " + onOff(cfg.death.combatLogDropEnabled) + " (" + cfg.death.combatTagSeconds + "s tag)</gray>")
                .lore("<gray>Void spite protection: " + onOff(cfg.death.preventVoidSpiteDrop) + " <dark_gray>|</dark_gray> <gray>Inactivity expiry: <white>" + (cfg.death.inactivityExpiryHours <= 0 ? "Off" : cfg.death.inactivityExpiryHours + "h " + cfg.death.inactivityAction.label) + "</white>")
                .build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.DIAMOND_SWORD)
                .name("<gradient:#ff6b6b:#c92a2a><bold>Combat Rules</bold></gradient>")
                .lore("<gray>PvP mace damage: " + onOff(!cfg.combat.disablePvpDamage) + " <dark_gray>|</dark_gray> <gray>Hard hit cap: <white>" + (cfg.combat.hardMaxDamageCap < 0 ? "Off" : cfg.combat.hardMaxDamageCap + " HP") + "</white>")
                .lore("<gray>Damage multipliers — base <white>" + cfg.combat.baseDamageMultiplier + "</white>, PvP <white>" + cfg.combat.pvpDamageMultiplier + "</white>, PvE <white>" + cfg.combat.pveDamageMultiplier + "</white>")
                .lore("<gray>Single-hit floor: <white>" + cfg.combat.leaveTargetMinHearts + " hearts</white> <dark_gray>|</dark_gray> <gray>Breach bypass cap: <white>" + cfg.combat.breachArmorBypassCapPercent + "%</white>")
                .lore("<gray>Smash cooldown: <white>" + cfg.combat.maceCooldownSeconds + "s</white> (" + cfg.combat.maceCooldownScope.label + ") <dark_gray>|</dark_gray> <gray>Fall reduction: <white>" + cfg.combat.fallDamageReductionOnSmashPercent + "%</white>")
                .lore("<gray>Min/max fall counted: <white>" + cfg.combat.minFallDistanceForSmash + " / " + cfg.combat.maxFallDistanceCounted + "</white> <dark_gray>|</dark_gray> <gray>Shield disable: " + (cfg.combat.shieldDisableEnabled ? "<white>" + cfg.combat.shieldDisableSeconds + "s</white>" : "<red>Off</red>") + "</gray>")
                .build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.ENCHANTED_BOOK)
                .name("<gradient:#66e0ff:#2f80ed><bold>Enchantment Rules</bold></gradient>")
                .lore("<gray>Enchanting allowed: " + onOff(cfg.enchanting.allowEnchanting) + " <dark_gray>|</dark_gray> <gray>Wind Burst + damage combo: " + onOff(cfg.enchanting.allowWindBurstWithDamageEnchants) + "</gray>")
                .lore("<gray>Curse of Vanishing blocked: " + onOff(cfg.enchanting.blockCurseOfVanishing) + " <dark_gray>|</dark_gray> <gray>Mace combining: " + onOff(cfg.enchanting.allowMaceCombining) + "</gray>")
                .lore("<gray>Grindstone policy: <white>" + cfg.enchanting.grindstonePolicy.label + "</white> <dark_gray>|</dark_gray> <gray>Breeze Rod repair: " + onOff(cfg.enchanting.allowBreezeRodAnvilRepair) + "</gray>")
                .lore("<gray>Locked maces must be crafted one at a time: " + onOff(cfg.scarcity.enforceOneByOneCrafting) + "</gray>")
                .build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.NETHER_STAR)
                .name("<gradient:#ffcc33:#ff7b00><bold>Ascension Purge</bold></gradient>")
                .lore("<gray>Enabled: " + onOff(cfg.scarcity.ascension.enabled) + " <dark_gray>|</dark_gray> <gray>Status: " + (plugin.scarcity().isAscensionLocked() ? "<red><bold>LEGENDARY LOCK ACTIVE</bold></red>" : "<green>Slots open</green>") + "</gray>")
                .lore("<gray>Trigger enchants: <white>" + triggerList(cfg) + "</white></gray>")
                .lore("<gray>When every trigger quota fills, all lesser maces shatter</gray>")
                .lore("<gray>and only the trigger-claiming legendary maces remain.</gray>")
                .lore("<gray>Refund Heavy Cores on purge: " + onOff(cfg.scarcity.ascension.refundHeavyCoreOnPurge) + "</gray>")
                .build()));

        items.add(GuiItem.display(ItemBuilder.of(Material.RECOVERY_COMPASS)
                .name("<gradient:#5eead4:#0d9488><bold>Tracking & Holder Info</bold></gradient>")
                .lore("<gray>Track mode: <white>" + cfg.effects.trackMode.label + "</white> <dark_gray>|</dark_gray> <gray>Fuzz radius: <white>±" + cfg.effects.trackCoordinateFuzzRadius + " blocks</white>")
                .lore("<gray>BossBar: " + (cfg.effects.bossBarEnabled ? "<white>" + cfg.effects.bossBarMode.label + "</white>" : "<red>Off</red>") + " <dark_gray>|</dark_gray> <gray>Bounty: " + (cfg.effects.bountyEnabled ? "<white>" + cfg.effects.bountyType.label + "</white>" : "<red>Off</red>") + "</gray>")
                .lore("<gray>Run <white>/am track</white> for a locator compass or ActionBar radar.</gray>")
                .build()));

        for (MaceEnchant enchant : MaceEnchant.values()) {
            int claimed = plugin.scarcity().claimedCount(enchant);
            int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
            int cap = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
            boolean locked = plugin.scarcity().isEnchantLocked(enchant, cfg);
            String quotaText = quota < 0 ? "<gold>Unlimited</gold>" : quota == 0 ? "<red>Banned</red>" : "<yellow>" + quota + "</yellow>";
            items.add(GuiItem.display(ItemBuilder.of(enchantIcon(enchant))
                    .name("<white><bold>" + enchant.display() + "</bold></white> <dark_gray>»</dark_gray> " + (locked ? "<red>LOCKED</red>" : "<green>OPEN</green>"))
                    .lore("<gray>Claimed: <aqua>" + claimed + "</aqua> <dark_gray>|</gray> <gray>Quota: " + quotaText + "</gray>")
                    .lore("<gray>Max level cap: <yellow>" + (cap <= 0 ? "0 (disabled)" : MaceTracker.roman(cap)) + "</yellow>")
                    .lore("<gray>" + (locked ? "This enchant is locked server-wide." : "Still open — the next mace can claim it.") + "</gray>")
                    .glow(claimed > 0).build()));
        }

        for (MaceRecord record : plugin.tracker().activeRecords()) {
            Player holder = null;
            if (record.holderUuid != null) {
                try {
                    holder = Bukkit.getPlayer(UUID.fromString(record.holderUuid));
                } catch (Exception ignored) {
                }
            }
            String holderName = record.holderName == null || record.holderName.isBlank() ? "Unclaimed / Dropped" : record.holderName;
            String holderStatus = holder != null ? "<green>online</green>" : (record.holderUuid == null ? "<gray>no holder</gray>" : "<red>offline</red>");
            items.add(GuiItem.display(ItemBuilder.of(Material.MACE)
                    .name("<gradient:#ffcc33:#ff7b00><bold>" + record.tier().label() + " Mace #" + record.serialNumber + "</bold></gradient>")
                    .lore("<gray>Holder: <white>" + Text.safe(holderName) + "</white> <dark_gray>|</dark_gray> " + holderStatus)
                    .lore("<gray>Tier: <white>" + record.tier().label() + "</white> <dark_gray>|</dark_gray> <gray>Claims: <aqua>" + Text.safe(MaceTracker.formatClaims(record)) + "</aqua>")
                    .lore("<gray>PvP kills: <white>" + record.kills + "</white> <dark_gray>|</dark_gray> <gray>Streak: <gold>" + record.killStreak + "</gold> <dark_gray>|</dark_gray> <gray>Best smash: <yellow>" + Text.number(record.maxSmashDamage) + " HP</yellow>")
                    .lore("<gray>Location: <white>" + record.locationType.name() + "</white>" + (record.lastWorld == null ? "" : " <gray>in</gray> <aqua>" + Text.safe(record.lastWorld) + "</aqua>"))
                    .glow(tierGlow(record.tier())).build()));
        }
        return items;
    }

    private static Material enchantIcon(MaceEnchant enchant) {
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

    private static boolean tierGlow(MaceTier tier) {
        return tier != MaceTier.PLAIN;
    }

    private static String onOff(boolean value) {
        return value ? "<green>ON</green>" : "<red>OFF</red>";
    }

    private static String triggerList(ActiveMacesConfig cfg) {
        StringBuilder builder = new StringBuilder();
        for (MaceEnchant enchant : cfg.scarcity.ascension.triggerEnchants) {
            if (builder.length() > 0) builder.append(" + ");
            builder.append(enchant.display());
        }
        return builder.length() == 0 ? "None" : builder.toString();
    }

    private static String allowedStorage(ActiveMacesConfig cfg) {
        ActiveMacesConfig.Storage s = cfg.storage;
        Set<String> allowed = new LinkedHashSet<>();
        if (s.allowEnderChests) allowed.add("Ender Chests");
        if (s.allowChests) allowed.add("Chests");
        if (s.allowTrappedChests) allowed.add("Trapped Chests");
        if (s.allowCopperChests) allowed.add("Copper Chests");
        if (s.allowBarrels) allowed.add("Barrels");
        if (s.allowShulkerBoxes) allowed.add("Shulker Boxes");
        if (s.allowBundles) allowed.add("Bundles");
        if (s.allowHoppers) allowed.add("Hoppers");
        if (s.allowDroppersDispensers) allowed.add("Droppers/Dispensers");
        if (s.allowAutoCrafters) allowed.add("Auto-Crafters");
        if (s.allowItemFrames) allowed.add("Item Frames");
        if (s.allowArmorStands) allowed.add("Armor Stands");
        if (s.allowDecoratedPots) allowed.add("Decorated Pots");
        if (s.allowWoodenShelves) allowed.add("Wooden Shelves");
        if (s.allowMinecarts) allowed.add("Minecarts");
        if (s.allowChestBoats) allowed.add("Chest Boats");
        if (s.allowDonkeyMuleLlama) allowed.add("Donkey/Mule/Llama");
        return allowed.isEmpty() ? "Inventory only" : String.join(", ", allowed);
    }
}
