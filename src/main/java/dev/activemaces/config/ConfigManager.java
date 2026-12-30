package dev.activemaces.config;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig.Acquisition;
import dev.activemaces.config.ActiveMacesConfig.Ascension;
import dev.activemaces.config.ActiveMacesConfig.AutoUpdate;
import dev.activemaces.config.ActiveMacesConfig.Balance;
import dev.activemaces.config.ActiveMacesConfig.Codex;
import dev.activemaces.config.ActiveMacesConfig.Combat;
import dev.activemaces.config.ActiveMacesConfig.Death;
import dev.activemaces.config.ActiveMacesConfig.Effects;
import dev.activemaces.config.ActiveMacesConfig.Enchanting;
import dev.activemaces.config.ActiveMacesConfig.EventSettings;
import dev.activemaces.config.ActiveMacesConfig.ForgingRitual;
import dev.activemaces.config.ActiveMacesConfig.Notifications;
import dev.activemaces.config.ActiveMacesConfig.Scarcity;
import dev.activemaces.config.ActiveMacesConfig.Storage;
import dev.activemaces.config.ConfigEnums.BossBarMode;
import dev.activemaces.config.ConfigEnums.BountyType;
import dev.activemaces.config.ConfigEnums.CooldownScope;
import dev.activemaces.config.ConfigEnums.EffectScope;
import dev.activemaces.config.ConfigEnums.GrindstonePolicy;
import dev.activemaces.config.ConfigEnums.InactivityAction;
import dev.activemaces.config.ConfigEnums.OnDeathPolicy;
import dev.activemaces.config.ConfigEnums.RestartMode;
import dev.activemaces.config.ConfigEnums.StoragePolicy;
import dev.activemaces.config.ConfigEnums.TrackMode;
import dev.activemaces.config.ConfigEnums.UntrackedPolicy;
import dev.activemaces.config.ConfigEnums.VoidSpiteMode;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Single source of truth for every configurable rule. All mutations go through this manager;
 * disk writes are debounced and performed asynchronously.
 */
public final class ConfigManager {

    private final ActiveMacesPlugin plugin;
    private final File configFile;
    private final ScheduledExecutorService saveExecutor;
    private volatile ActiveMacesConfig config;
    private ScheduledFuture<?> pendingSave;

    public ConfigManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.configFile = new File(plugin.getDataFolder(), "config.yml");
        this.saveExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ActiveMaces-ConfigWriter");
            thread.setDaemon(true);
            return thread;
        });
        this.config = ActiveMacesConfig.defaults();
    }

    public void loadInitial() {
        plugin.saveDefaultConfig();
        synchronized (this) {
            this.config = readFromDisk();
        }
    }

    public ActiveMacesConfig get() {
        return config;
    }

    /** Thread-safe in-place mutation. The GUI calls this for every click and keystroke. */
    public synchronized void update(Consumer<ActiveMacesConfig> mutator) {
        mutator.accept(config);
        sanitize(config);
        scheduleSave();
    }

    public synchronized void updateAndSave(Consumer<ActiveMacesConfig> mutator) {
        mutator.accept(config);
        sanitize(config);
        if (pendingSave != null) {
            pendingSave.cancel(false);
            pendingSave = null;
        }
        saveToDisk(config);
    }

    public synchronized void reloadFromDisk() {
        if (pendingSave != null) {
            pendingSave.cancel(false);
            pendingSave = null;
        }
        this.config = readFromDisk();
    }

    public synchronized void resetSection(String sectionId) {
        ActiveMacesConfig defaults = ActiveMacesConfig.defaults();
        switch (sectionId) {
            case "scarcity" -> config.scarcity = defaults.scarcity;
            case "enchanting" -> config.enchanting = defaults.enchanting;
            case "storage" -> config.storage = defaults.storage;
            case "death" -> config.death = defaults.death;
            case "combat" -> config.combat = defaults.combat;
            case "balance" -> config.balance = defaults.balance;
            case "acquisition" -> config.acquisition = defaults.acquisition;
            case "effects" -> config.effects = defaults.effects;
            case "notifications" -> config.notifications = defaults.notifications;
            case "codex" -> config.codex = defaults.codex;
            case "update", "auto-update" -> config.autoUpdate = defaults.autoUpdate;
            default -> {
            }
        }
        scheduleSave();
    }

    /** Applies a storage policy preset to all granular toggles. Workstations and mob pickup toggles are untouched. */
    public synchronized void applyStoragePolicy(StoragePolicy policy) {
        applyStoragePolicyToggles(config.storage, policy);
        scheduleSave();
    }

    /** Pure toggle mapping shared by the GUI and built-in presets. */
    public static void applyStoragePolicyToggles(Storage s, StoragePolicy policy) {
        s.policy = policy;
        if (policy == StoragePolicy.CUSTOM) return;
        boolean ender = policy == StoragePolicy.ENDER_CHEST_ONLY || policy == StoragePolicy.UNRESTRICTED;
        boolean world = policy == StoragePolicy.WORLD_CHESTS_ONLY || policy == StoragePolicy.UNRESTRICTED;
        boolean all = policy == StoragePolicy.UNRESTRICTED;
        s.allowEnderChests = ender;
        s.allowChests = world;
        s.allowTrappedChests = world;
        s.allowBarrels = world;
        s.allowCopperChests = world;
        s.allowShulkerBoxes = all;
        s.allowBundles = all;
        s.allowHoppers = all;
        s.allowDroppersDispensers = all;
        s.allowAutoCrafters = all;
        s.allowItemFrames = all;
        s.allowArmorStands = all;
        s.allowDecoratedPots = all;
        s.allowWoodenShelves = all;
        s.allowMinecarts = all;
        s.allowChestBoats = all;
        s.allowDonkeyMuleLlama = all;
    }

    /** Switches to CUSTOM when a granular toggle is edited by the admin. */
    public synchronized void markStorageCustom() {
        config.storage.policy = StoragePolicy.CUSTOM;
        scheduleSave();
    }

    public void scheduleSave() {
        synchronized (this) {
            if (pendingSave != null) {
                pendingSave.cancel(false);
            }
            pendingSave = saveExecutor.schedule(this::flushNow, 750, TimeUnit.MILLISECONDS);
        }
    }

    public synchronized void flushNow() {
        if (pendingSave != null) {
            pendingSave.cancel(false);
            pendingSave = null;
        }
        saveToDisk(config);
    }

    public synchronized String snapshot() {
        YamlConfiguration yaml = new YamlConfiguration();
        writeTo(yaml, config);
        return yaml.saveToString();
    }

    public synchronized void applySnapshot(String yamlText) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(yamlText);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid preset snapshot: " + exception.getMessage(), exception);
        }
        this.config = readFrom(yaml);
        sanitize(this.config);
        saveToDisk(this.config);
    }

    public void shutdown() {
        flushNow();
        saveExecutor.shutdownNow();
    }

    private ActiveMacesConfig readFromDisk() {
        if (!configFile.exists()) {
            ActiveMacesConfig defaults = ActiveMacesConfig.defaults();
            saveToDisk(defaults);
            return defaults;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(configFile);
        } catch (Exception exception) {
            plugin.getLogger().severe("Could not parse config.yml: " + exception.getMessage() + " — using defaults.");
            return ActiveMacesConfig.defaults();
        }
        ActiveMacesConfig loaded = readFrom(yaml);
        sanitize(loaded);
        return loaded;
    }

    private void saveToDisk(ActiveMacesConfig cfg) {
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Could not create plugin data folder.");
            }
            YamlConfiguration yaml = new YamlConfiguration();
            writeTo(yaml, cfg);
            String header = """
                    # ActiveMaces — generated configuration.
                    # Every option in this file is also editable live in the 6x9 Double-Chest GUI (/am).
                    # The original, fully commented reference lives in the plugin jar (config.yml).
                    """;
            java.nio.file.Path target = configFile.toPath();
            java.nio.file.Path temp = target.resolveSibling("config.yml.tmp");
            Files.writeString(temp, header + yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            plugin.getLogger().severe("Failed to save config.yml: " + exception.getMessage());
        }
    }

    // ---------------------------------------------------------------------
    // YAML -> model
    // ---------------------------------------------------------------------

    private ActiveMacesConfig readFrom(YamlConfiguration y) {
        ActiveMacesConfig cfg = ActiveMacesConfig.defaults();
        cfg.prefix = y.getString("prefix", cfg.prefix);

        Scarcity sc = cfg.scarcity;
        sc.maxTotalMaces = y.getInt("scarcity.max-total-maces", sc.maxTotalMaces);
        sc.maxUnenchantedMaces = y.getInt("scarcity.max-unenchanted-maces", sc.maxUnenchantedMaces);
        sc.maxPerPlayer = y.getInt("scarcity.max-per-player", sc.maxPerPlayer);
        sc.enforceOneByOneCrafting = y.getBoolean("scarcity.enforce-one-by-one-crafting", sc.enforceOneByOneCrafting);
        sc.globalCraftCooldownSeconds = y.getInt("scarcity.global-craft-cooldown-seconds", sc.globalCraftCooldownSeconds);
        sc.untrackedMacePolicy = enumValue(y, "scarcity.untracked-mace-policy", sc.untrackedMacePolicy, UntrackedPolicy.class);
        sc.trackCreativeAndCommandMaces = y.getBoolean("scarcity.track-creative-and-command-maces", sc.trackCreativeAndCommandMaces);
        sc.allowBypassPermission = y.getBoolean("scarcity.allow-bypass-permission", sc.allowBypassPermission);
        sc.ascension.enabled = y.getBoolean("scarcity.ascension-purge.enabled", sc.ascension.enabled);
        if (y.contains("scarcity.ascension-purge.trigger-enchants")) {
            sc.ascension.triggerEnchants = readEnchantList(y.getStringList("scarcity.ascension-purge.trigger-enchants"));
        }
        sc.ascension.refundHeavyCoreOnPurge = y.getBoolean("scarcity.ascension-purge.refund-heavy-core-on-purge", sc.ascension.refundHeavyCoreOnPurge);

        Enchanting en = cfg.enchanting;
        en.allowEnchanting = y.getBoolean("enchanting.allow-enchanting", en.allowEnchanting);
        en.allowWindBurstWithDamageEnchants = y.getBoolean("enchanting.allow-wind-burst-with-damage-enchants", en.allowWindBurstWithDamageEnchants);
        en.blockCurseOfVanishing = y.getBoolean("enchanting.block-curse-of-vanishing", en.blockCurseOfVanishing);
        en.allowMendingRepair = y.getBoolean("enchanting.allow-mending-repair", en.allowMendingRepair);
        en.allowBreezeRodAnvilRepair = y.getBoolean("enchanting.allow-breeze-rod-anvil-repair", en.allowBreezeRodAnvilRepair);
        en.allowMaceCombining = y.getBoolean("enchanting.allow-mace-combining", en.allowMaceCombining);
        en.grindstonePolicy = enumValue(y, "enchanting.grindstone-policy", en.grindstonePolicy, GrindstonePolicy.class);
        en.stripLockedEnchantsFromLoot = y.getBoolean("enchanting.strip-locked-enchants-from-loot", en.stripLockedEnchantsFromLoot);
        en.enforceVillagerTrades = y.getBoolean("enchanting.enforce-villager-trades", en.enforceVillagerTrades);
        for (MaceEnchant enchant : MaceEnchant.values()) {
            en.quotas.put(enchant, y.getInt("enchanting.quotas." + enchant.key(), enchant.defaultQuota()));
            en.maxLevels.put(enchant, y.getInt("enchanting.max-levels." + enchant.key(), enchant.defaultMaxLevel()));
        }

        Storage st = cfg.storage;
        st.policy = enumValue(y, "storage.policy", st.policy, StoragePolicy.class);
        st.allowEnderChests = y.getBoolean("storage.containers.ender-chests", st.allowEnderChests);
        st.allowShulkerBoxes = y.getBoolean("storage.containers.shulker-boxes", st.allowShulkerBoxes);
        st.allowBundles = y.getBoolean("storage.containers.bundles", st.allowBundles);
        st.allowChests = y.getBoolean("storage.containers.chests", st.allowChests);
        st.allowTrappedChests = y.getBoolean("storage.containers.trapped-chests", st.allowTrappedChests);
        st.allowBarrels = y.getBoolean("storage.containers.barrels", st.allowBarrels);
        st.allowHoppers = y.getBoolean("storage.containers.hoppers", st.allowHoppers);
        st.allowDroppersDispensers = y.getBoolean("storage.containers.droppers-dispensers", st.allowDroppersDispensers);
        st.allowAutoCrafters = y.getBoolean("storage.containers.auto-crafters", st.allowAutoCrafters);
        st.allowItemFrames = y.getBoolean("storage.containers.item-frames", st.allowItemFrames);
        st.allowArmorStands = y.getBoolean("storage.containers.armor-stands", st.allowArmorStands);
        st.allowDecoratedPots = y.getBoolean("storage.containers.decorated-pots", st.allowDecoratedPots);
        st.allowWoodenShelves = y.getBoolean("storage.containers.wooden-shelves", st.allowWoodenShelves);
        st.allowCopperChests = y.getBoolean("storage.containers.copper-chests", st.allowCopperChests);
        st.allowMinecarts = y.getBoolean("storage.containers.minecarts", st.allowMinecarts);
        st.allowChestBoats = y.getBoolean("storage.containers.chest-boats", st.allowChestBoats);
        st.allowDonkeyMuleLlama = y.getBoolean("storage.containers.donkey-mule-llama", st.allowDonkeyMuleLlama);
        st.allowAnvilWorkstation = y.getBoolean("storage.workstations.anvil", st.allowAnvilWorkstation);
        st.allowEnchantingTableWorkstation = y.getBoolean("storage.workstations.enchanting-table", st.allowEnchantingTableWorkstation);
        st.allowGrindstoneWorkstation = y.getBoolean("storage.workstations.grindstone", st.allowGrindstoneWorkstation);
        st.allowSmithingTableWorkstation = y.getBoolean("storage.workstations.smithing-table", st.allowSmithingTableWorkstation);
        st.allowZombiePickup = y.getBoolean("storage.mob-pickup.zombies", st.allowZombiePickup);
        st.allowPiglinPickup = y.getBoolean("storage.mob-pickup.piglins", st.allowPiglinPickup);
        st.allowFoxPickup = y.getBoolean("storage.mob-pickup.foxes", st.allowFoxPickup);
        st.allowAllayPickup = y.getBoolean("storage.mob-pickup.allays", st.allowAllayPickup);
        st.allowCopperGolemPickup = y.getBoolean("storage.mob-pickup.copper-golems", st.allowCopperGolemPickup);
        if (y.contains("storage.blocked-commands-while-carrying")) {
            st.blockedCommandsWhileCarrying = new ArrayList<>(y.getStringList("storage.blocked-commands-while-carrying"));
        }

        Death de = cfg.death;
        de.onDeathPolicy = enumValue(y, "death.on-death-policy", de.onDeathPolicy, OnDeathPolicy.class);
        de.overrideKeepInventory = y.getBoolean("death.override-keep-inventory", de.overrideKeepInventory);
        de.preventVoidSpiteDrop = y.getBoolean("death.prevent-void-spite-drop", de.preventVoidSpiteDrop);
        de.voidSpiteMode = enumValue(y, "death.void-spite-mode", de.voidSpiteMode, VoidSpiteMode.class);
        de.droppedMaceGlowEnabled = y.getBoolean("death.dropped-mace-glow-enabled", de.droppedMaceGlowEnabled);
        de.droppedMaceGlowColor = color(y.getString("death.dropped-mace-glow-color", de.droppedMaceGlowColor.name()), de.droppedMaceGlowColor);
        de.droppedMacePickupCooldownSeconds = y.getInt("death.dropped-mace-pickup-cooldown-seconds", de.droppedMacePickupCooldownSeconds);
        de.droppedMaceFireLavaImmune = y.getBoolean("death.dropped-mace-fire-lava-immune", de.droppedMaceFireLavaImmune);
        de.droppedMaceDespawnSeconds = y.getInt("death.dropped-mace-despawn-seconds", de.droppedMaceDespawnSeconds);
        de.combatLogDropEnabled = y.getBoolean("death.combat-log-drop-enabled", de.combatLogDropEnabled);
        de.combatTagSeconds = y.getInt("death.combat-tag-seconds", de.combatTagSeconds);
        de.inactivityExpiryHours = y.getInt("death.inactivity-expiry-hours", de.inactivityExpiryHours);
        de.inactivityAction = enumValue(y, "death.inactivity-action", de.inactivityAction, InactivityAction.class);
        de.duplicateDetection = y.getBoolean("death.anti-dupe-enabled", de.duplicateDetection);

        Combat co = cfg.combat;
        co.disablePvpDamage = y.getBoolean("combat.disable-pvp-damage", co.disablePvpDamage);
        co.baseDamageMultiplier = y.getDouble("combat.base-damage-multiplier", co.baseDamageMultiplier);
        co.pvpDamageMultiplier = y.getDouble("combat.pvp-damage-multiplier", co.pvpDamageMultiplier);
        co.pveDamageMultiplier = y.getDouble("combat.pve-damage-multiplier", co.pveDamageMultiplier);
        co.hardMaxDamageCap = y.getDouble("combat.hard-max-damage-cap", co.hardMaxDamageCap);
        co.leaveTargetMinHearts = y.getDouble("combat.leave-target-min-hearts", co.leaveTargetMinHearts);
        co.breachArmorBypassCapPercent = y.getDouble("combat.breach-armor-bypass-cap-percent", co.breachArmorBypassCapPercent);
        co.preventTotemBypassOverflow = y.getBoolean("combat.prevent-totem-bypass-overflow", co.preventTotemBypassOverflow);
        co.totemOverflowCap = y.getDouble("combat.totem-overflow-damage-cap", co.totemOverflowCap);
        co.minFallDistanceForSmash = y.getDouble("combat.min-fall-distance-for-smash", co.minFallDistanceForSmash);
        co.maxFallDistanceCounted = y.getDouble("combat.max-fall-distance-counted", co.maxFallDistanceCounted);
        co.fallDamageReductionOnSmashPercent = y.getDouble("combat.fall-damage-reduction-on-smash-percent", co.fallDamageReductionOnSmashPercent);
        co.aoeKnockbackMultiplier = y.getDouble("combat.aoe-knockback-multiplier", co.aoeKnockbackMultiplier);
        co.aoeKnockbackRadius = y.getDouble("combat.aoe-knockback-radius", co.aoeKnockbackRadius);
        co.shieldDisableEnabled = y.getBoolean("combat.shield-disable-enabled", co.shieldDisableEnabled);
        co.shieldDisableSeconds = y.getDouble("combat.shield-disable-seconds", co.shieldDisableSeconds);
        co.maceCooldownSeconds = y.getDouble("combat.mace-cooldown-seconds", co.maceCooldownSeconds);
        co.maceCooldownScope = enumValue(y, "combat.mace-cooldown-scope", co.maceCooldownScope, CooldownScope.class);
        co.maceCooldownActionbar = y.getBoolean("combat.mace-cooldown-actionbar", co.maceCooldownActionbar);
        co.windChargeCooldownSeconds = y.getDouble("combat.wind-charge-cooldown-seconds", co.windChargeCooldownSeconds);
        co.windChargeCooldownOnlyWithMace = y.getBoolean("combat.wind-charge-cooldown-only-with-mace", co.windChargeCooldownOnlyWithMace);
        co.enderPearlCooldownPenaltySeconds = y.getDouble("combat.ender-pearl-cooldown-penalty-seconds", co.enderPearlCooldownPenaltySeconds);
        co.disabledCraftingWorlds = new ArrayList<>(y.getStringList("combat.disabled-crafting-worlds"));
        co.disabledCombatWorlds = new ArrayList<>(y.getStringList("combat.disabled-combat-worlds"));
        co.worldGuardFlagEnabled = y.getBoolean("combat.worldguard.flag-enabled", co.worldGuardFlagEnabled);
        co.worldGuardFlagName = y.getString("combat.worldguard.flag-name", co.worldGuardFlagName);
        co.worldGuardBlacklistedRegions = new ArrayList<>(y.getStringList("combat.worldguard.blacklisted-regions"));

        Balance ba = cfg.balance;
        ba.indestructibleMaces = y.getBoolean("balance.indestructible-maces", ba.indestructibleMaces);
        ba.smashDurabilityCost = y.getInt("balance.smash-durability-cost", ba.smashDurabilityCost);
        ba.disableMaceBlockBreaking = y.getBoolean("balance.disable-mace-block-breaking", ba.disableMaceBlockBreaking);
        ba.antiElytraSwap = y.getBoolean("balance.anti-elytra-swap", ba.antiElytraSwap);
        ba.antiElytraWindowSeconds = y.getDouble("balance.anti-elytra-window-seconds", ba.antiElytraWindowSeconds);
        ba.antiRiptideSwap = y.getBoolean("balance.anti-riptide-swap", ba.antiRiptideSwap);
        ba.antiRiptideWindowSeconds = y.getDouble("balance.anti-riptide-window-seconds", ba.antiRiptideWindowSeconds);
        ba.antiWindBurstLoop = y.getBoolean("balance.anti-wind-burst-loop", ba.antiWindBurstLoop);
        ba.antiWindBurstLoopMaxBounces = y.getInt("balance.anti-wind-burst-loop-max-bounces", ba.antiWindBurstLoopMaxBounces);
        ba.antiWindBurstCooldownSeconds = y.getDouble("balance.anti-wind-burst-cooldown-seconds", ba.antiWindBurstCooldownSeconds);
        ba.blockOffhandMace = y.getBoolean("balance.block-offhand-mace", ba.blockOffhandMace);
        ba.blockTotemOrShieldInOffhandWhileWielding = y.getBoolean("balance.block-totem-or-shield-in-offhand-while-wielding", ba.blockTotemOrShieldInOffhandWhileWielding);

        Acquisition ac = cfg.acquisition;
        ac.heavyCoreMaxCap = y.getInt("acquisition.heavy-core-max-cap", ac.heavyCoreMaxCap);
        ac.blockHeavyCoreVaultDropWhenCapped = y.getBoolean("acquisition.block-heavy-core-vault-drop-when-capped", ac.blockHeavyCoreVaultDropWhenCapped);
        ac.vaultFallbackReward = y.getString("acquisition.vault-fallback-reward", ac.vaultFallbackReward);
        ac.ominousVaultHeavyCoreChanceOverride = y.getDouble("acquisition.ominous-vault-heavy-core-chance-override", ac.ominousVaultHeavyCoreChanceOverride);
        ac.disableVanillaRecipe = y.getBoolean("acquisition.disable-vanilla-recipe", ac.disableVanillaRecipe);
        ac.customRecipeEnabled = y.getBoolean("acquisition.custom-recipe-enabled", ac.customRecipeEnabled);
        if (y.contains("acquisition.custom-recipe-grid")) {
            ac.customRecipeGrid = new ArrayList<>(y.getStringList("acquisition.custom-recipe-grid"));
        }
        ac.forgingRitual.enabled = y.getBoolean("acquisition.forging-ritual.enabled", ac.forgingRitual.enabled);
        ac.forgingRitual.durationSeconds = y.getInt("acquisition.forging-ritual.duration-seconds", ac.forgingRitual.durationSeconds);
        ac.forgingRitual.broadcastApproxCoords = y.getBoolean("acquisition.forging-ritual.broadcast-approx-coords", ac.forgingRitual.broadcastApproxCoords);
        ac.forgingRitual.cosmeticLightning = y.getBoolean("acquisition.forging-ritual.cosmetic-lightning", ac.forgingRitual.cosmeticLightning);
        ac.forgingRitual.cancelOnDeathOrDamage = y.getBoolean("acquisition.forging-ritual.cancel-on-death-or-damage", ac.forgingRitual.cancelOnDeathOrDamage);

        Effects ef = cfg.effects;
        ef.effectScope = enumValue(y, "effects.effect-scope", ef.effectScope, EffectScope.class);
        ef.glowingEnabled = y.getBoolean("effects.passive.glowing.enabled", ef.glowingEnabled);
        ef.glowingAmplifier = y.getInt("effects.passive.glowing.amplifier", ef.glowingAmplifier);
        ef.speedEnabled = y.getBoolean("effects.passive.speed.enabled", ef.speedEnabled);
        ef.speedAmplifier = y.getInt("effects.passive.speed.amplifier", ef.speedAmplifier);
        ef.slownessEnabled = y.getBoolean("effects.passive.slowness.enabled", ef.slownessEnabled);
        ef.slownessAmplifier = y.getInt("effects.passive.slowness.amplifier", ef.slownessAmplifier);
        ef.strengthEnabled = y.getBoolean("effects.passive.strength.enabled", ef.strengthEnabled);
        ef.strengthAmplifier = y.getInt("effects.passive.strength.amplifier", ef.strengthAmplifier);
        ef.weaknessEnabled = y.getBoolean("effects.passive.weakness.enabled", ef.weaknessEnabled);
        ef.weaknessAmplifier = y.getInt("effects.passive.weakness.amplifier", ef.weaknessAmplifier);
        ef.resistanceEnabled = y.getBoolean("effects.passive.resistance.enabled", ef.resistanceEnabled);
        ef.resistanceAmplifier = y.getInt("effects.passive.resistance.amplifier", ef.resistanceAmplifier);
        ef.healthBoostEnabled = y.getBoolean("effects.passive.health-boost.enabled", ef.healthBoostEnabled);
        ef.healthBoostAmplifier = y.getInt("effects.passive.health-boost.amplifier", ef.healthBoostAmplifier);
        ef.maxHealthEnabled = y.getBoolean("effects.passive.max-health.enabled", ef.maxHealthEnabled);
        ef.maxHealthHearts = y.getDouble("effects.passive.max-health.hearts", ef.maxHealthHearts);
        ef.coloredHolderNametag = y.getBoolean("effects.holder.colored-nametag", ef.coloredHolderNametag);
        ef.plainColor = color(y.getString("effects.holder.tier-colors.plain", ef.plainColor.name()), ef.plainColor);
        ef.densityColor = color(y.getString("effects.holder.tier-colors.density", ef.densityColor.name()), ef.densityColor);
        ef.breachColor = color(y.getString("effects.holder.tier-colors.breach", ef.breachColor.name()), ef.breachColor);
        ef.windBurstColor = color(y.getString("effects.holder.tier-colors.wind-burst", ef.windBurstColor.name()), ef.windBurstColor);
        ef.announceHolderJoinLeave = y.getBoolean("effects.holder.announce-holder-join-leave", ef.announceHolderJoinLeave);
        ef.announceOwnershipTransfer = y.getBoolean("effects.holder.announce-ownership-transfer", ef.announceOwnershipTransfer);
        ef.ownershipTransferTemplate = y.getString("effects.holder.ownership-transfer-template", ef.ownershipTransferTemplate);
        ef.trackMode = enumValue(y, "effects.tracking.mode", ef.trackMode, TrackMode.class);
        ef.trackUpdateIntervalTicks = y.getInt("effects.tracking.update-interval-ticks", ef.trackUpdateIntervalTicks);
        ef.trackCoordinateFuzzRadius = y.getInt("effects.tracking.coordinate-fuzz-radius", ef.trackCoordinateFuzzRadius);
        ef.trackCrossDimension = y.getBoolean("effects.tracking.cross-dimension", ef.trackCrossDimension);
        ef.trackNoSignalMessage = y.getString("effects.tracking.no-signal-message", ef.trackNoSignalMessage);
        ef.periodicCoordinateBroadcastMinutes = y.getInt("effects.tracking.periodic-coordinate-broadcast-minutes", ef.periodicCoordinateBroadcastMinutes);
        ef.coordinateBroadcastTemplate = y.getString("effects.tracking.coordinate-broadcast-template", ef.coordinateBroadcastTemplate);
        ef.bossBarEnabled = y.getBoolean("effects.bossbar.enabled", ef.bossBarEnabled);
        ef.bossBarMode = enumValue(y, "effects.bossbar.mode", ef.bossBarMode, BossBarMode.class);
        ef.bossBarRange = y.getDouble("effects.bossbar.range", ef.bossBarRange);
        ef.bossBarColor = color(y.getString("effects.bossbar.color", ef.bossBarColor.name()), ef.bossBarColor);
        ef.bossBarTitle = y.getString("effects.bossbar.title", ef.bossBarTitle);
        ef.bossBarProgress = y.getDouble("effects.bossbar.progress", ef.bossBarProgress);
        ef.bountyEnabled = y.getBoolean("effects.bounty.enabled", ef.bountyEnabled);
        ef.bountyType = enumValue(y, "effects.bounty.type", ef.bountyType, BountyType.class);
        ef.bountyVaultBaseAmount = y.getDouble("effects.bounty.vault-base-amount", ef.bountyVaultBaseAmount);
        ef.bountyVaultPerStreak = y.getDouble("effects.bounty.vault-per-streak", ef.bountyVaultPerStreak);
        ef.bountyItem = y.getString("effects.bounty.item", ef.bountyItem);
        ef.bountyItemBaseAmount = y.getInt("effects.bounty.item-base-amount", ef.bountyItemBaseAmount);
        ef.bountyItemPerStreak = y.getInt("effects.bounty.item-per-streak", ef.bountyItemPerStreak);
        ef.bountyMaxItemAmount = y.getInt("effects.bounty.max-item-amount", ef.bountyMaxItemAmount);

        Notifications no = cfg.notifications;
        readEvent(y, no.forged, "notifications.events.forged", NotificationEvent.FORGED);
        readEvent(y, no.enchantClaimed, "notifications.events.enchant-claimed", NotificationEvent.ENCHANT_CLAIMED);
        readEvent(y, no.ascensionPurge, "notifications.events.ascension-purge", NotificationEvent.ASCENSION_PURGE);
        readEvent(y, no.destroyed, "notifications.events.destroyed", NotificationEvent.DESTROYED);
        readEvent(y, no.stolenOnKill, "notifications.events.stolen-on-kill", NotificationEvent.STOLEN_ON_KILL);
        readEvent(y, no.holderJoinLeave, "notifications.events.holder-join-leave", NotificationEvent.HOLDER_JOIN_LEAVE);
        readEvent(y, no.expired, "notifications.events.expired", NotificationEvent.EXPIRED);
        readEvent(y, no.dupeAlert, "notifications.events.dupe-alert", NotificationEvent.DUPE_ALERT);
        readEvent(y, no.bountyClaimed, "notifications.events.bounty-claimed", NotificationEvent.BOUNTY_CLAIMED);
        no.itemNameTemplate = y.getString("notifications.item.name-template", no.itemNameTemplate);
        no.showStatLore = y.getBoolean("notifications.item.show-stat-lore", no.showStatLore);
        if (y.contains("notifications.item.stat-lore")) {
            no.statLore = new ArrayList<>(y.getStringList("notifications.item.stat-lore"));
        }
        no.plainBadge = y.getString("notifications.item.badges.plain", no.plainBadge);
        no.densityBadge = y.getString("notifications.item.badges.density", no.densityBadge);
        no.breachBadge = y.getString("notifications.item.badges.breach", no.breachBadge);
        no.windBurstBadge = y.getString("notifications.item.badges.wind-burst", no.windBurstBadge);
        no.plainCustomModelData = y.getInt("notifications.item.custom-model-data.plain", no.plainCustomModelData);
        no.densityCustomModelData = y.getInt("notifications.item.custom-model-data.density", no.densityCustomModelData);
        no.breachCustomModelData = y.getInt("notifications.item.custom-model-data.breach", no.breachCustomModelData);
        no.windBurstCustomModelData = y.getInt("notifications.item.custom-model-data.wind-burst", no.windBurstCustomModelData);
        no.smashParticleEnabled = y.getBoolean("notifications.smash-fx.particle-enabled", no.smashParticleEnabled);
        no.smashParticle = y.getString("notifications.smash-fx.particle", no.smashParticle);
        no.smashParticleCount = y.getInt("notifications.smash-fx.particle-count", no.smashParticleCount);
        no.smashSoundEnabled = y.getBoolean("notifications.smash-fx.sound-enabled", no.smashSoundEnabled);
        no.smashSound = y.getString("notifications.smash-fx.sound", no.smashSound);
        no.smashSoundPitch = y.getDouble("notifications.smash-fx.sound-pitch", no.smashSoundPitch);
        no.lethalSmashLightning = y.getBoolean("notifications.smash-fx.lethal-smash-lightning", no.lethalSmashLightning);
        no.discordWebhookUrl = y.getString("notifications.discord.webhook-url", no.discordWebhookUrl);
        no.discordUsername = y.getString("notifications.discord.username", no.discordUsername);
        no.discordAvatarUrl = y.getString("notifications.discord.avatar-url", no.discordAvatarUrl);

        cfg.codex.playerCodexEnabled = y.getBoolean("codex.player-codex-enabled", cfg.codex.playerCodexEnabled);

        AutoUpdate au = cfg.autoUpdate;
        au.enabled = y.getBoolean("auto-update.enabled", au.enabled);
        au.repository = y.getString("auto-update.repository", au.repository);
        au.feedUrl = y.getString("auto-update.feed-url", au.feedUrl);
        au.checkIntervalMinutes = y.getInt("auto-update.check-interval-minutes", au.checkIntervalMinutes);
        au.initialDelaySeconds = y.getInt("auto-update.initial-delay-seconds", au.initialDelaySeconds);
        au.autoInstall = y.getBoolean("auto-update.auto-install", au.autoInstall);
        au.restartMode = enumValue(y, "auto-update.restart-mode", au.restartMode, RestartMode.class);
        au.emptyConfirmSeconds = y.getInt("auto-update.empty-confirm-seconds", au.emptyConfirmSeconds);
        au.emptyPollSeconds = y.getInt("auto-update.empty-poll-seconds", au.emptyPollSeconds);
        au.restartDelaySeconds = y.getInt("auto-update.restart-delay-seconds", au.restartDelaySeconds);
        au.restartCommand = y.getString("auto-update.restart-command", au.restartCommand);
        au.maintenanceWindowEnabled = y.getBoolean("auto-update.maintenance-window.enabled", au.maintenanceWindowEnabled);
        au.maintenanceWindowStart = y.getString("auto-update.maintenance-window.start", au.maintenanceWindowStart);
        au.maintenanceWindowEnd = y.getString("auto-update.maintenance-window.end", au.maintenanceWindowEnd);
        au.keepOldJarBackup = y.getBoolean("auto-update.keep-old-jar-backup", au.keepOldJarBackup);
        return cfg;
    }

    private void readEvent(YamlConfiguration y, EventSettings settings, String base, NotificationEvent event) {
        EventSettings defaults = ActiveMacesConfig.Notifications.defaults(event);
        settings.chat = y.getBoolean(base + ".chat", defaults.chat);
        settings.title = y.getBoolean(base + ".title", defaults.title);
        settings.sound = y.getBoolean(base + ".sound", defaults.sound);
        settings.lightning = y.getBoolean(base + ".lightning", defaults.lightning);
        settings.discord = y.getBoolean(base + ".discord", defaults.discord);
        settings.chatTemplate = y.getString(base + ".chat-template", defaults.chatTemplate);
        settings.titleTemplate = y.getString(base + ".title-template", defaults.titleTemplate);
        settings.discordTemplate = y.getString(base + ".discord-template", defaults.discordTemplate);
    }

    // ---------------------------------------------------------------------
    // model -> YAML
    // ---------------------------------------------------------------------

    private void writeTo(YamlConfiguration y, ActiveMacesConfig cfg) {
        y.set("prefix", cfg.prefix);

        Scarcity sc = cfg.scarcity;
        y.set("scarcity.max-total-maces", sc.maxTotalMaces);
        y.set("scarcity.max-unenchanted-maces", sc.maxUnenchantedMaces);
        y.set("scarcity.max-per-player", sc.maxPerPlayer);
        y.set("scarcity.enforce-one-by-one-crafting", sc.enforceOneByOneCrafting);
        y.set("scarcity.global-craft-cooldown-seconds", sc.globalCraftCooldownSeconds);
        y.set("scarcity.untracked-mace-policy", sc.untrackedMacePolicy.name());
        y.set("scarcity.track-creative-and-command-maces", sc.trackCreativeAndCommandMaces);
        y.set("scarcity.allow-bypass-permission", sc.allowBypassPermission);
        y.set("scarcity.ascension-purge.enabled", sc.ascension.enabled);
        List<String> triggers = new ArrayList<>();
        for (MaceEnchant enchant : sc.ascension.triggerEnchants) triggers.add(enchant.name());
        y.set("scarcity.ascension-purge.trigger-enchants", triggers);
        y.set("scarcity.ascension-purge.refund-heavy-core-on-purge", sc.ascension.refundHeavyCoreOnPurge);

        Enchanting en = cfg.enchanting;
        y.set("enchanting.allow-enchanting", en.allowEnchanting);
        y.set("enchanting.allow-wind-burst-with-damage-enchants", en.allowWindBurstWithDamageEnchants);
        y.set("enchanting.block-curse-of-vanishing", en.blockCurseOfVanishing);
        y.set("enchanting.allow-mending-repair", en.allowMendingRepair);
        y.set("enchanting.allow-breeze-rod-anvil-repair", en.allowBreezeRodAnvilRepair);
        y.set("enchanting.allow-mace-combining", en.allowMaceCombining);
        y.set("enchanting.grindstone-policy", en.grindstonePolicy.name());
        y.set("enchanting.strip-locked-enchants-from-loot", en.stripLockedEnchantsFromLoot);
        y.set("enchanting.enforce-villager-trades", en.enforceVillagerTrades);
        for (MaceEnchant enchant : MaceEnchant.values()) {
            y.set("enchanting.quotas." + enchant.key(), en.quotas.getOrDefault(enchant, enchant.defaultQuota()));
            y.set("enchanting.max-levels." + enchant.key(), en.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel()));
        }

        Storage st = cfg.storage;
        y.set("storage.policy", st.policy.name());
        y.set("storage.containers.ender-chests", st.allowEnderChests);
        y.set("storage.containers.shulker-boxes", st.allowShulkerBoxes);
        y.set("storage.containers.bundles", st.allowBundles);
        y.set("storage.containers.chests", st.allowChests);
        y.set("storage.containers.trapped-chests", st.allowTrappedChests);
        y.set("storage.containers.barrels", st.allowBarrels);
        y.set("storage.containers.hoppers", st.allowHoppers);
        y.set("storage.containers.droppers-dispensers", st.allowDroppersDispensers);
        y.set("storage.containers.auto-crafters", st.allowAutoCrafters);
        y.set("storage.containers.item-frames", st.allowItemFrames);
        y.set("storage.containers.armor-stands", st.allowArmorStands);
        y.set("storage.containers.decorated-pots", st.allowDecoratedPots);
        y.set("storage.containers.wooden-shelves", st.allowWoodenShelves);
        y.set("storage.containers.copper-chests", st.allowCopperChests);
        y.set("storage.containers.minecarts", st.allowMinecarts);
        y.set("storage.containers.chest-boats", st.allowChestBoats);
        y.set("storage.containers.donkey-mule-llama", st.allowDonkeyMuleLlama);
        y.set("storage.workstations.anvil", st.allowAnvilWorkstation);
        y.set("storage.workstations.enchanting-table", st.allowEnchantingTableWorkstation);
        y.set("storage.workstations.grindstone", st.allowGrindstoneWorkstation);
        y.set("storage.workstations.smithing-table", st.allowSmithingTableWorkstation);
        y.set("storage.mob-pickup.zombies", st.allowZombiePickup);
        y.set("storage.mob-pickup.piglins", st.allowPiglinPickup);
        y.set("storage.mob-pickup.foxes", st.allowFoxPickup);
        y.set("storage.mob-pickup.allays", st.allowAllayPickup);
        y.set("storage.mob-pickup.copper-golems", st.allowCopperGolemPickup);
        y.set("storage.blocked-commands-while-carrying", new ArrayList<>(st.blockedCommandsWhileCarrying));

        Death de = cfg.death;
        y.set("death.on-death-policy", de.onDeathPolicy.name());
        y.set("death.override-keep-inventory", de.overrideKeepInventory);
        y.set("death.prevent-void-spite-drop", de.preventVoidSpiteDrop);
        y.set("death.void-spite-mode", de.voidSpiteMode.name());
        y.set("death.dropped-mace-glow-enabled", de.droppedMaceGlowEnabled);
        y.set("death.dropped-mace-glow-color", de.droppedMaceGlowColor.name());
        y.set("death.dropped-mace-pickup-cooldown-seconds", de.droppedMacePickupCooldownSeconds);
        y.set("death.dropped-mace-fire-lava-immune", de.droppedMaceFireLavaImmune);
        y.set("death.dropped-mace-despawn-seconds", de.droppedMaceDespawnSeconds);
        y.set("death.combat-log-drop-enabled", de.combatLogDropEnabled);
        y.set("death.combat-tag-seconds", de.combatTagSeconds);
        y.set("death.inactivity-expiry-hours", de.inactivityExpiryHours);
        y.set("death.inactivity-action", de.inactivityAction.name());
        y.set("death.anti-dupe-enabled", de.duplicateDetection);

        Combat co = cfg.combat;
        y.set("combat.disable-pvp-damage", co.disablePvpDamage);
        y.set("combat.base-damage-multiplier", co.baseDamageMultiplier);
        y.set("combat.pvp-damage-multiplier", co.pvpDamageMultiplier);
        y.set("combat.pve-damage-multiplier", co.pveDamageMultiplier);
        y.set("combat.hard-max-damage-cap", co.hardMaxDamageCap);
        y.set("combat.leave-target-min-hearts", co.leaveTargetMinHearts);
        y.set("combat.breach-armor-bypass-cap-percent", co.breachArmorBypassCapPercent);
        y.set("combat.prevent-totem-bypass-overflow", co.preventTotemBypassOverflow);
        y.set("combat.totem-overflow-damage-cap", co.totemOverflowCap);
        y.set("combat.min-fall-distance-for-smash", co.minFallDistanceForSmash);
        y.set("combat.max-fall-distance-counted", co.maxFallDistanceCounted);
        y.set("combat.fall-damage-reduction-on-smash-percent", co.fallDamageReductionOnSmashPercent);
        y.set("combat.aoe-knockback-multiplier", co.aoeKnockbackMultiplier);
        y.set("combat.aoe-knockback-radius", co.aoeKnockbackRadius);
        y.set("combat.shield-disable-enabled", co.shieldDisableEnabled);
        y.set("combat.shield-disable-seconds", co.shieldDisableSeconds);
        y.set("combat.mace-cooldown-seconds", co.maceCooldownSeconds);
        y.set("combat.mace-cooldown-scope", co.maceCooldownScope.name());
        y.set("combat.mace-cooldown-actionbar", co.maceCooldownActionbar);
        y.set("combat.wind-charge-cooldown-seconds", co.windChargeCooldownSeconds);
        y.set("combat.wind-charge-cooldown-only-with-mace", co.windChargeCooldownOnlyWithMace);
        y.set("combat.ender-pearl-cooldown-penalty-seconds", co.enderPearlCooldownPenaltySeconds);
        y.set("combat.disabled-crafting-worlds", new ArrayList<>(co.disabledCraftingWorlds));
        y.set("combat.disabled-combat-worlds", new ArrayList<>(co.disabledCombatWorlds));
        y.set("combat.worldguard.flag-enabled", co.worldGuardFlagEnabled);
        y.set("combat.worldguard.flag-name", co.worldGuardFlagName);
        y.set("combat.worldguard.blacklisted-regions", new ArrayList<>(co.worldGuardBlacklistedRegions));

        Balance ba = cfg.balance;
        y.set("balance.indestructible-maces", ba.indestructibleMaces);
        y.set("balance.smash-durability-cost", ba.smashDurabilityCost);
        y.set("balance.disable-mace-block-breaking", ba.disableMaceBlockBreaking);
        y.set("balance.anti-elytra-swap", ba.antiElytraSwap);
        y.set("balance.anti-elytra-window-seconds", ba.antiElytraWindowSeconds);
        y.set("balance.anti-riptide-swap", ba.antiRiptideSwap);
        y.set("balance.anti-riptide-window-seconds", ba.antiRiptideWindowSeconds);
        y.set("balance.anti-wind-burst-loop", ba.antiWindBurstLoop);
        y.set("balance.anti-wind-burst-loop-max-bounces", ba.antiWindBurstLoopMaxBounces);
        y.set("balance.anti-wind-burst-cooldown-seconds", ba.antiWindBurstCooldownSeconds);
        y.set("balance.block-offhand-mace", ba.blockOffhandMace);
        y.set("balance.block-totem-or-shield-in-offhand-while-wielding", ba.blockTotemOrShieldInOffhandWhileWielding);

        Acquisition ac = cfg.acquisition;
        y.set("acquisition.heavy-core-max-cap", ac.heavyCoreMaxCap);
        y.set("acquisition.block-heavy-core-vault-drop-when-capped", ac.blockHeavyCoreVaultDropWhenCapped);
        y.set("acquisition.vault-fallback-reward", ac.vaultFallbackReward);
        y.set("acquisition.ominous-vault-heavy-core-chance-override", ac.ominousVaultHeavyCoreChanceOverride);
        y.set("acquisition.disable-vanilla-recipe", ac.disableVanillaRecipe);
        y.set("acquisition.custom-recipe-enabled", ac.customRecipeEnabled);
        y.set("acquisition.custom-recipe-grid", new ArrayList<>(ac.customRecipeGrid));
        y.set("acquisition.forging-ritual.enabled", ac.forgingRitual.enabled);
        y.set("acquisition.forging-ritual.duration-seconds", ac.forgingRitual.durationSeconds);
        y.set("acquisition.forging-ritual.broadcast-approx-coords", ac.forgingRitual.broadcastApproxCoords);
        y.set("acquisition.forging-ritual.cosmetic-lightning", ac.forgingRitual.cosmeticLightning);
        y.set("acquisition.forging-ritual.cancel-on-death-or-damage", ac.forgingRitual.cancelOnDeathOrDamage);

        Effects ef = cfg.effects;
        y.set("effects.effect-scope", ef.effectScope.name());
        y.set("effects.passive.glowing.enabled", ef.glowingEnabled);
        y.set("effects.passive.glowing.amplifier", ef.glowingAmplifier);
        y.set("effects.passive.speed.enabled", ef.speedEnabled);
        y.set("effects.passive.speed.amplifier", ef.speedAmplifier);
        y.set("effects.passive.slowness.enabled", ef.slownessEnabled);
        y.set("effects.passive.slowness.amplifier", ef.slownessAmplifier);
        y.set("effects.passive.strength.enabled", ef.strengthEnabled);
        y.set("effects.passive.strength.amplifier", ef.strengthAmplifier);
        y.set("effects.passive.weakness.enabled", ef.weaknessEnabled);
        y.set("effects.passive.weakness.amplifier", ef.weaknessAmplifier);
        y.set("effects.passive.resistance.enabled", ef.resistanceEnabled);
        y.set("effects.passive.resistance.amplifier", ef.resistanceAmplifier);
        y.set("effects.passive.health-boost.enabled", ef.healthBoostEnabled);
        y.set("effects.passive.health-boost.amplifier", ef.healthBoostAmplifier);
        y.set("effects.passive.max-health.enabled", ef.maxHealthEnabled);
        y.set("effects.passive.max-health.hearts", ef.maxHealthHearts);
        y.set("effects.holder.colored-nametag", ef.coloredHolderNametag);
        y.set("effects.holder.tier-colors.plain", ef.plainColor.name());
        y.set("effects.holder.tier-colors.density", ef.densityColor.name());
        y.set("effects.holder.tier-colors.breach", ef.breachColor.name());
        y.set("effects.holder.tier-colors.wind-burst", ef.windBurstColor.name());
        y.set("effects.holder.announce-holder-join-leave", ef.announceHolderJoinLeave);
        y.set("effects.holder.announce-ownership-transfer", ef.announceOwnershipTransfer);
        y.set("effects.holder.ownership-transfer-template", ef.ownershipTransferTemplate);
        y.set("effects.tracking.mode", ef.trackMode.name());
        y.set("effects.tracking.update-interval-ticks", ef.trackUpdateIntervalTicks);
        y.set("effects.tracking.coordinate-fuzz-radius", ef.trackCoordinateFuzzRadius);
        y.set("effects.tracking.cross-dimension", ef.trackCrossDimension);
        y.set("effects.tracking.no-signal-message", ef.trackNoSignalMessage);
        y.set("effects.tracking.periodic-coordinate-broadcast-minutes", ef.periodicCoordinateBroadcastMinutes);
        y.set("effects.tracking.coordinate-broadcast-template", ef.coordinateBroadcastTemplate);
        y.set("effects.bossbar.enabled", ef.bossBarEnabled);
        y.set("effects.bossbar.mode", ef.bossBarMode.name());
        y.set("effects.bossbar.range", ef.bossBarRange);
        y.set("effects.bossbar.color", ef.bossBarColor.name());
        y.set("effects.bossbar.title", ef.bossBarTitle);
        y.set("effects.bossbar.progress", ef.bossBarProgress);
        y.set("effects.bounty.enabled", ef.bountyEnabled);
        y.set("effects.bounty.type", ef.bountyType.name());
        y.set("effects.bounty.vault-base-amount", ef.bountyVaultBaseAmount);
        y.set("effects.bounty.vault-per-streak", ef.bountyVaultPerStreak);
        y.set("effects.bounty.item", ef.bountyItem);
        y.set("effects.bounty.item-base-amount", ef.bountyItemBaseAmount);
        y.set("effects.bounty.item-per-streak", ef.bountyItemPerStreak);
        y.set("effects.bounty.max-item-amount", ef.bountyMaxItemAmount);

        Notifications no = cfg.notifications;
        writeEvent(y, no.forged, "notifications.events.forged");
        writeEvent(y, no.enchantClaimed, "notifications.events.enchant-claimed");
        writeEvent(y, no.ascensionPurge, "notifications.events.ascension-purge");
        writeEvent(y, no.destroyed, "notifications.events.destroyed");
        writeEvent(y, no.stolenOnKill, "notifications.events.stolen-on-kill");
        writeEvent(y, no.holderJoinLeave, "notifications.events.holder-join-leave");
        writeEvent(y, no.expired, "notifications.events.expired");
        writeEvent(y, no.dupeAlert, "notifications.events.dupe-alert");
        writeEvent(y, no.bountyClaimed, "notifications.events.bounty-claimed");
        y.set("notifications.item.name-template", no.itemNameTemplate);
        y.set("notifications.item.show-stat-lore", no.showStatLore);
        y.set("notifications.item.stat-lore", new ArrayList<>(no.statLore));
        y.set("notifications.item.badges.plain", no.plainBadge);
        y.set("notifications.item.badges.density", no.densityBadge);
        y.set("notifications.item.badges.breach", no.breachBadge);
        y.set("notifications.item.badges.wind-burst", no.windBurstBadge);
        y.set("notifications.item.custom-model-data.plain", no.plainCustomModelData);
        y.set("notifications.item.custom-model-data.density", no.densityCustomModelData);
        y.set("notifications.item.custom-model-data.breach", no.breachCustomModelData);
        y.set("notifications.item.custom-model-data.wind-burst", no.windBurstCustomModelData);
        y.set("notifications.smash-fx.particle-enabled", no.smashParticleEnabled);
        y.set("notifications.smash-fx.particle", no.smashParticle);
        y.set("notifications.smash-fx.particle-count", no.smashParticleCount);
        y.set("notifications.smash-fx.sound-enabled", no.smashSoundEnabled);
        y.set("notifications.smash-fx.sound", no.smashSound);
        y.set("notifications.smash-fx.sound-pitch", no.smashSoundPitch);
        y.set("notifications.smash-fx.lethal-smash-lightning", no.lethalSmashLightning);
        y.set("notifications.discord.webhook-url", no.discordWebhookUrl);
        y.set("notifications.discord.username", no.discordUsername);
        y.set("notifications.discord.avatar-url", no.discordAvatarUrl);

        y.set("codex.player-codex-enabled", cfg.codex.playerCodexEnabled);

        AutoUpdate au = cfg.autoUpdate;
        y.set("auto-update.enabled", au.enabled);
        y.set("auto-update.repository", au.repository);
        y.set("auto-update.feed-url", au.feedUrl);
        y.set("auto-update.check-interval-minutes", au.checkIntervalMinutes);
        y.set("auto-update.initial-delay-seconds", au.initialDelaySeconds);
        y.set("auto-update.auto-install", au.autoInstall);
        y.set("auto-update.restart-mode", au.restartMode.name());
        y.set("auto-update.empty-confirm-seconds", au.emptyConfirmSeconds);
        y.set("auto-update.empty-poll-seconds", au.emptyPollSeconds);
        y.set("auto-update.restart-delay-seconds", au.restartDelaySeconds);
        y.set("auto-update.restart-command", au.restartCommand == null ? "" : au.restartCommand);
        y.set("auto-update.maintenance-window.enabled", au.maintenanceWindowEnabled);
        y.set("auto-update.maintenance-window.start", au.maintenanceWindowStart);
        y.set("auto-update.maintenance-window.end", au.maintenanceWindowEnd);
        y.set("auto-update.keep-old-jar-backup", au.keepOldJarBackup);
    }

    private void writeEvent(YamlConfiguration y, EventSettings settings, String base) {
        y.set(base + ".chat", settings.chat);
        y.set(base + ".title", settings.title);
        y.set(base + ".sound", settings.sound);
        y.set(base + ".lightning", settings.lightning);
        y.set(base + ".discord", settings.discord);
        y.set(base + ".chat-template", settings.chatTemplate);
        y.set(base + ".title-template", settings.titleTemplate);
        y.set(base + ".discord-template", settings.discordTemplate);
    }

    private void sanitize(ActiveMacesConfig cfg) {
        if (cfg.prefix == null) cfg.prefix = "";
        if (cfg.scarcity.ascension.triggerEnchants == null) cfg.scarcity.ascension.triggerEnchants = new ArrayList<>();
        if (cfg.storage.blockedCommandsWhileCarrying == null) cfg.storage.blockedCommandsWhileCarrying = new ArrayList<>();
        if (cfg.combat.disabledCraftingWorlds == null) cfg.combat.disabledCraftingWorlds = new ArrayList<>();
        if (cfg.combat.disabledCombatWorlds == null) cfg.combat.disabledCombatWorlds = new ArrayList<>();
        if (cfg.combat.worldGuardBlacklistedRegions == null) cfg.combat.worldGuardBlacklistedRegions = new ArrayList<>();
        if (cfg.notifications.statLore == null) cfg.notifications.statLore = new ArrayList<>();
        for (MaceEnchant enchant : MaceEnchant.values()) {
            cfg.enchanting.quotas.putIfAbsent(enchant, enchant.defaultQuota());
            cfg.enchanting.maxLevels.putIfAbsent(enchant, enchant.defaultMaxLevel());
            if (cfg.enchanting.quotas.get(enchant) < -1) cfg.enchanting.quotas.put(enchant, -1);
            int max = cfg.enchanting.maxLevels.get(enchant);
            if (max < 0) cfg.enchanting.maxLevels.put(enchant, 0);
            if (max > enchant.vanillaMaxLevel()) cfg.enchanting.maxLevels.put(enchant, enchant.vanillaMaxLevel());
        }
        List<String> grid = new ArrayList<>(cfg.acquisition.customRecipeGrid == null ? List.of() : cfg.acquisition.customRecipeGrid);
        while (grid.size() < 9) grid.add("EMPTY");
        if (grid.size() > 9) grid = new ArrayList<>(grid.subList(0, 9));
        cfg.acquisition.customRecipeGrid = grid;
        if (cfg.acquisition.forgingRitual.durationSeconds < 1) cfg.acquisition.forgingRitual.durationSeconds = 1;
        if (cfg.effects.trackUpdateIntervalTicks < 1) cfg.effects.trackUpdateIntervalTicks = 1;
        if (cfg.effects.trackCoordinateFuzzRadius < 0) cfg.effects.trackCoordinateFuzzRadius = 0;
        if (cfg.combat.worldGuardFlagName == null || cfg.combat.worldGuardFlagName.isBlank()) cfg.combat.worldGuardFlagName = "allow-active-mace";
        AutoUpdate au = cfg.autoUpdate;
        if (au.repository == null) au.repository = "chiragwastaken/ActiveMaces";
        if (au.feedUrl == null) au.feedUrl = "";
        if (au.restartCommand == null) au.restartCommand = "";
        if (au.checkIntervalMinutes < 1) au.checkIntervalMinutes = 1;
        if (au.initialDelaySeconds < 0) au.initialDelaySeconds = 0;
        if (au.emptyConfirmSeconds < 0) au.emptyConfirmSeconds = 0;
        if (au.emptyPollSeconds < 1) au.emptyPollSeconds = 1;
        if (au.restartDelaySeconds < 0) au.restartDelaySeconds = 0;
        if (au.maintenanceWindowStart == null || !au.maintenanceWindowStart.matches("\\d{1,2}:\\d{2}")) au.maintenanceWindowStart = "04:00";
        if (au.maintenanceWindowEnd == null || !au.maintenanceWindowEnd.matches("\\d{1,2}:\\d{2}")) au.maintenanceWindowEnd = "06:00";
        if (au.restartMode == null) au.restartMode = RestartMode.AUTO;
    }

    // ---------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------

    private static List<MaceEnchant> readEnchantList(List<String> raw) {
        List<MaceEnchant> result = new ArrayList<>();
        for (String entry : raw) {
            MaceEnchant enchant = MaceEnchant.fromKey(entry);
            if (enchant != null && !result.contains(enchant)) result.add(enchant);
        }
        return result;
    }

    private static ChatColor color(String raw, ChatColor fallback) {
        if (raw == null) return fallback;
        try {
            ChatColor value = ChatColor.valueOf(raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            return value.isColor() ? value : fallback;
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    private static <E extends Enum<E>> E enumValue(YamlConfiguration yaml, String path, E fallback, Class<E> type) {
        String raw = yaml.getString(path);
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    public static EventSettings eventSettings(Notifications notifications, NotificationEvent event) {
        return switch (event) {
            case FORGED -> notifications.forged;
            case ENCHANT_CLAIMED -> notifications.enchantClaimed;
            case ASCENSION_PURGE -> notifications.ascensionPurge;
            case DESTROYED -> notifications.destroyed;
            case STOLEN_ON_KILL -> notifications.stolenOnKill;
            case HOLDER_JOIN_LEAVE -> notifications.holderJoinLeave;
            case EXPIRED -> notifications.expired;
            case DUPE_ALERT -> notifications.dupeAlert;
            case BOUNTY_CLAIMED -> notifications.bountyClaimed;
        };
    }
}
