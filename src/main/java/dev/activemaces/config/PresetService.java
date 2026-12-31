package dev.activemaces.config;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig.Acquisition;
import dev.activemaces.config.ActiveMacesConfig.Balance;
import dev.activemaces.config.ActiveMacesConfig.Combat;
import dev.activemaces.config.ActiveMacesConfig.Death;
import dev.activemaces.config.ActiveMacesConfig.Effects;
import dev.activemaces.config.ActiveMacesConfig.Enchanting;
import dev.activemaces.config.ActiveMacesConfig.Scarcity;
import dev.activemaces.config.ActiveMacesConfig.Storage;
import dev.activemaces.config.ConfigEnums.BountyType;
import dev.activemaces.config.ConfigEnums.CooldownScope;
import dev.activemaces.config.ConfigEnums.StoragePolicy;
import dev.activemaces.config.ConfigEnums.TrackMode;
import dev.activemaces.data.CustomPreset;
import org.bukkit.Material;

import java.io.File;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Built-in one-click presets, custom SQLite preset snapshots and SQLite database exports.
 */
public final class PresetService {

    public record BuiltInPreset(String id, String title, String subtitle, List<String> description, Material icon) {
    }

    private final ActiveMacesPlugin plugin;
    private final List<BuiltInPreset> builtIns;

    public PresetService(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.builtIns = List.of(
                new BuiltInPreset("density_breach_only", "Density I + Breach I Only", "Exactly one of each - no other maces or enchants",
                        List.of("Total cap: 2 maces, plain cap: 1, per player: 1", "Quotas: 1 Density I + 1 Breach I; all other enchants banned",
                                "Ascension Purge ON (Density + Breach trigger)", "Storage: INVENTORY_ONLY, death: DROP, override keepInventory"),
                        Material.NETHER_STAR),
                new BuiltInPreset("strict_ascension", "Strict 2-Mace Ascension Purge", "1 Density + 1 Breach",
                        List.of("Total cap: 2 maces, plain cap: 4, per player: 1", "Ascension Purge ON (Density + Breach trigger)",
                                "Storage: INVENTORY_ONLY, death: DROP, override keepInventory", "Blocked commands: /ec, /pv, /ah and more"),
                        Material.HEAVY_CORE),
                new BuiltInPreset("four_plain", "4 Plain Maces Only", "Unenchantable, raid-friendly",
                        List.of("Total cap: 4, plain cap: 4, per player: 1", "allow-enchanting: false",
                                "Storage: WORLD_CHESTS_ONLY", "Ascension Purge OFF"),
                        Material.MACE),
                new BuiltInPreset("one_mace_hardcore", "OneMace Hardcore SMP", "One mace. One legend.",
                        List.of("Total cap: 1, plain cap: 1, per player: 1", "Storage: INVENTORY_ONLY, death: DROP override ON",
                                "Glowing ON, Locator Compass + ActionBar ON", "Dropped Mace Glow ON, Item Bounty ON"),
                        Material.TOTEM_OF_UNDYING),
                new BuiltInPreset("balanced_competitive", "Balanced Competitive SMP", "1 Density / 1 Breach / 1 Wind Burst",
                        List.of("Total cap: 3, quotas 1 / 1 / 1, Ascension Purge OFF", "Hard max damage cap: 20 HP (10 hearts), min leave: 1.0 heart",
                                "Anti-Elytra Swap ON, 6s smash cooldown, fall reduction 100%", "Storage: ENDER_CHEST_ONLY, third-party stash commands blocked"),
                        Material.DIAMOND_SWORD),
                new BuiltInPreset("vanilla_plus", "Vanilla+ PvP Balance Only", "Unlimited maces, balance nerfs only",
                        List.of("Scarcity, quotas, storage, death and cooldown traps OFF", "Vanilla mace recipe + unlimited maces",
                                "4s smash cooldown, 2x smash wear, anti-swap windows on", "Combat/durability balance only"),
                        Material.DIAMOND)
        );
    }

    public List<BuiltInPreset> builtIns() {
        return builtIns;
    }

    public BuiltInPreset builtIn(String id) {
        for (BuiltInPreset preset : builtIns) {
            if (preset.id().equalsIgnoreCase(id)) return preset;
        }
        return null;
    }

    public BuiltInPreset builtInByName(String name) {
        String normalized = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        for (BuiltInPreset preset : builtIns) {
            if (preset.id().equalsIgnoreCase(normalized) || preset.title().toLowerCase(Locale.ROOT).equals(normalized)) return preset;
        }
        return null;
    }

    public boolean applyBuiltIn(String id, String actor) {
        BuiltInPreset preset = builtIn(id);
        if (preset == null) return false;
        plugin.config().update(cfg -> {
            // Reset gameplay sections to defaults, then apply the preset's deliberate deviations.
            // Notifications, webhook URL and templates are intentionally preserved.
            cfg.scarcity = new Scarcity();
            cfg.enchanting = new Enchanting();
            cfg.storage = new Storage();
            cfg.death = new Death();
            cfg.combat = new Combat();
            cfg.balance = new Balance();
            cfg.acquisition = new Acquisition();
            cfg.effects = new Effects();
            switch (preset.id()) {
                case "density_breach_only" -> {
                    cfg.scarcity.maxTotalMaces = 2;
                    cfg.scarcity.maxUnenchantedMaces = 1;
                    cfg.scarcity.maxPerPlayer = 1;
                    cfg.scarcity.ascension.enabled = true;
                    cfg.scarcity.ascension.triggerEnchants = new ArrayList<>(List.of(MaceEnchant.DENSITY, MaceEnchant.BREACH));
                    cfg.scarcity.ascension.refundHeavyCoreOnPurge = false;
                    cfg.enchanting.allowEnchanting = true;
                    cfg.enchanting.allowWindBurstWithDamageEnchants = false;
                    cfg.enchanting.allowMendingRepair = false;
                    cfg.enchanting.allowMaceCombining = false;
                    for (MaceEnchant enchant : MaceEnchant.values()) {
                        boolean allowed = enchant == MaceEnchant.DENSITY || enchant == MaceEnchant.BREACH;
                        cfg.enchanting.quotas.put(enchant, allowed ? 1 : 0);
                        cfg.enchanting.maxLevels.put(enchant, allowed ? 1 : 0);
                    }
                }
                case "strict_ascension" -> {
                    // Defaults already describe the strict 2-mace ascension ruleset.
                }
                case "four_plain" -> {
                    cfg.scarcity.maxTotalMaces = 4;
                    cfg.scarcity.maxUnenchantedMaces = 4;
                    cfg.scarcity.maxPerPlayer = 1;
                    cfg.scarcity.ascension.enabled = false;
                    cfg.enchanting.allowEnchanting = false;
                    ConfigManager.applyStoragePolicyToggles(cfg.storage, StoragePolicy.WORLD_CHESTS_ONLY);
                }
                case "one_mace_hardcore" -> {
                    cfg.scarcity.maxTotalMaces = 1;
                    cfg.scarcity.maxUnenchantedMaces = 1;
                    cfg.scarcity.maxPerPlayer = 1;
                    cfg.scarcity.ascension.enabled = false;
                    ConfigManager.applyStoragePolicyToggles(cfg.storage, StoragePolicy.INVENTORY_ONLY);
                    cfg.effects.glowingEnabled = true;
                    cfg.effects.glowingAmplifier = 0;
                    cfg.effects.trackMode = TrackMode.BOTH;
                    cfg.death.droppedMaceGlowEnabled = true;
                    cfg.effects.bountyEnabled = true;
                    cfg.effects.bountyType = BountyType.ITEM_REWARD;
                    cfg.effects.bountyItem = "DIAMOND";
                    cfg.effects.bountyItemBaseAmount = 5;
                    cfg.effects.bountyItemPerStreak = 2;
                    cfg.effects.bountyMaxItemAmount = 64;
                }
                case "balanced_competitive" -> {
                    cfg.scarcity.maxTotalMaces = 3;
                    cfg.scarcity.maxUnenchantedMaces = 3;
                    cfg.scarcity.maxPerPlayer = 1;
                    cfg.scarcity.ascension.enabled = false;
                    ConfigManager.applyStoragePolicyToggles(cfg.storage, StoragePolicy.ENDER_CHEST_ONLY);
                    List<String> commands = new ArrayList<>(Storage.defaultBlockedCommands());
                    commands.remove("/ec");
                    commands.remove("/enderchest");
                    cfg.storage.blockedCommandsWhileCarrying = commands;
                    cfg.combat.hardMaxDamageCap = 20.0;
                    cfg.combat.leaveTargetMinHearts = 1.0;
                    cfg.combat.maceCooldownSeconds = 6.0;
                    cfg.combat.maceCooldownScope = CooldownScope.SMASH_ONLY;
                    cfg.combat.fallDamageReductionOnSmashPercent = 100.0;
                    cfg.balance.antiElytraSwap = true;
                    cfg.balance.antiElytraWindowSeconds = 5.0;
                    cfg.balance.indestructibleMaces = true;
                }
                case "vanilla_plus" -> {
                    cfg.scarcity.maxTotalMaces = -1;
                    cfg.scarcity.maxUnenchantedMaces = -1;
                    cfg.scarcity.maxPerPlayer = -1;
                    cfg.scarcity.enforceOneByOneCrafting = false;
                    cfg.scarcity.globalCraftCooldownSeconds = 0;
                    cfg.scarcity.ascension.enabled = false;
                    cfg.enchanting.allowEnchanting = true;
                    cfg.enchanting.allowWindBurstWithDamageEnchants = true;
                    cfg.enchanting.blockCurseOfVanishing = false;
                    cfg.enchanting.allowMendingRepair = true;
                    cfg.enchanting.allowBreezeRodAnvilRepair = true;
                    cfg.enchanting.allowMaceCombining = true;
                    cfg.enchanting.grindstonePolicy = ConfigEnums.GrindstonePolicy.ALLOW_AND_FREE_SLOT;
                    for (MaceEnchant enchant : MaceEnchant.values()) {
                        cfg.enchanting.quotas.put(enchant, -1);
                        cfg.enchanting.maxLevels.put(enchant, enchant.vanillaMaxLevel());
                    }
                    ConfigManager.applyStoragePolicyToggles(cfg.storage, StoragePolicy.UNRESTRICTED);
                    cfg.storage.blockedCommandsWhileCarrying = new ArrayList<>();
                    cfg.storage.allowZombiePickup = true;
                    cfg.storage.allowPiglinPickup = true;
                    cfg.storage.allowFoxPickup = true;
                    cfg.storage.allowAllayPickup = true;
                    cfg.storage.allowCopperGolemPickup = true;
                    cfg.death.onDeathPolicy = ConfigEnums.OnDeathPolicy.DROP;
                    cfg.death.overrideKeepInventory = false;
                    cfg.death.preventVoidSpiteDrop = false;
                    cfg.death.droppedMaceGlowEnabled = false;
                    cfg.death.droppedMacePickupCooldownSeconds = 0;
                    cfg.death.droppedMaceFireLavaImmune = false;
                    cfg.death.droppedMaceDespawnSeconds = 300;
                    cfg.death.combatLogDropEnabled = false;
                    cfg.death.inactivityExpiryHours = 0;
                    cfg.death.duplicateDetection = true;
                    cfg.combat.disablePvpDamage = false;
                    cfg.combat.baseDamageMultiplier = 1.0;
                    cfg.combat.pvpDamageMultiplier = 1.0;
                    cfg.combat.pveDamageMultiplier = 1.0;
                    cfg.combat.hardMaxDamageCap = -1.0;
                    cfg.combat.leaveTargetMinHearts = 0.0;
                    cfg.combat.breachArmorBypassCapPercent = 100.0;
                    cfg.combat.preventTotemBypassOverflow = false;
                    cfg.combat.totemOverflowCap = 0.0;
                    cfg.combat.minFallDistanceForSmash = 1.5;
                    cfg.combat.maxFallDistanceCounted = 8.0;
                    cfg.combat.fallDamageReductionOnSmashPercent = 100.0;
                    cfg.combat.aoeKnockbackMultiplier = 1.0;
                    cfg.combat.shieldDisableEnabled = true;
                    cfg.combat.shieldDisableSeconds = 5.0;
                    cfg.combat.maceCooldownSeconds = 4.0;
                    cfg.combat.maceCooldownScope = CooldownScope.SMASH_ONLY;
                    cfg.combat.windChargeCooldownSeconds = 0.0;
                    cfg.combat.windChargeCooldownOnlyWithMace = false;
                    cfg.combat.enderPearlCooldownPenaltySeconds = 0.0;
                    cfg.combat.disabledCraftingWorlds = new ArrayList<>();
                    cfg.combat.disabledCombatWorlds = new ArrayList<>();
                    cfg.combat.worldGuardBlacklistedRegions = new ArrayList<>();
                    cfg.balance.indestructibleMaces = false;
                    cfg.balance.smashDurabilityCost = 2;
                    cfg.balance.disableMaceBlockBreaking = true;
                    cfg.balance.antiElytraSwap = true;
                    cfg.balance.antiElytraWindowSeconds = 3.0;
                    cfg.balance.antiRiptideSwap = true;
                    cfg.balance.antiRiptideWindowSeconds = 3.0;
                    cfg.balance.antiWindBurstLoop = true;
                    cfg.balance.antiWindBurstLoopMaxBounces = 2;
                    cfg.balance.antiWindBurstCooldownSeconds = 3.0;
                    cfg.balance.blockOffhandMace = false;
                    cfg.balance.blockTotemOrShieldInOffhandWhileWielding = false;
                    cfg.acquisition.heavyCoreMaxCap = -1;
                    cfg.acquisition.blockHeavyCoreVaultDropWhenCapped = true;
                    cfg.acquisition.ominousVaultHeavyCoreChanceOverride = -1.0;
                    cfg.acquisition.disableVanillaRecipe = false;
                    cfg.acquisition.customRecipeEnabled = false;
                    cfg.acquisition.customRecipeGrid = Acquisition.defaultRecipeGrid();
                    cfg.acquisition.forgingRitual.enabled = false;
                    cfg.effects.coloredHolderNametag = false;
                    cfg.effects.announceHolderJoinLeave = false;
                    cfg.effects.announceOwnershipTransfer = false;
                    cfg.effects.trackMode = TrackMode.COMPASS;
                    cfg.effects.periodicCoordinateBroadcastMinutes = 0;
                    cfg.effects.bossBarEnabled = false;
                    cfg.effects.bountyEnabled = false;
                }
                default -> {
                }
            }
        });
        finishApply("preset:" + preset.id(), actor);
        return true;
    }

    public boolean applyCustom(String name, String actor) {
        CustomPreset preset = plugin.database().getPreset(name);
        if (preset == null) return false;
        try {
            plugin.config().applySnapshot(preset.yaml);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Custom preset '" + name + "' could not be loaded: " + exception.getMessage());
            return false;
        }
        finishApply("custom_preset:" + name, actor);
        return true;
    }

    public void saveCurrent(String name, String actor) {
        String clean = cleanName(name);
        plugin.database().savePreset(clean, plugin.config().snapshot());
        plugin.database().addAudit("PRESET_SAVED", actor == null ? "SYSTEM" : actor, null, "Custom preset '" + clean + "' saved from current config");
    }

    public boolean deleteCustom(String name, String actor) {
        boolean deleted = plugin.database().deletePreset(name);
        if (deleted) plugin.database().addAudit("PRESET_DELETED", actor == null ? "SYSTEM" : actor, null, "Custom preset '" + name + "' deleted");
        return deleted;
    }

    public File exportSnapshot(String actor) throws SQLException {
        File backups = new File(plugin.getDataFolder(), "backups");
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
        File destination = new File(backups, "activemaces-snapshot-" + stamp + ".db");
        plugin.database().exportSnapshot(destination);
        plugin.database().addAudit("SNAPSHOT_EXPORTED", actor == null ? "SYSTEM" : actor, null, "SQLite snapshot exported to " + destination.getName());
        return destination;
    }

    public static String cleanName(String raw) {
        String cleaned = raw == null ? "" : raw.trim().replaceAll("[^a-zA-Z0-9 _\\-]", "");
        if (cleaned.length() > 40) cleaned = cleaned.substring(0, 40);
        return cleaned;
    }

    private void finishApply(String source, String actor) {
        plugin.afterConfigReload(source);
        plugin.database().addAudit("PRESET_APPLIED", actor == null ? "SYSTEM" : actor, null, "Applied " + source);
    }
}
