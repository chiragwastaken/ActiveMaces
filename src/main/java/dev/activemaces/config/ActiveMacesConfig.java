package dev.activemaces.config;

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

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/**
 * In-memory, strongly typed mirror of config.yml. Every field is bound to a GUI control.
 */
public final class ActiveMacesConfig {

    public String prefix = "<gradient:#ffcc33:#ff7b00><bold>ActiveMaces</bold></gradient> <dark_gray>»</dark_gray> ";

    public Scarcity scarcity = new Scarcity();
    public Enchanting enchanting = new Enchanting();
    public Storage storage = new Storage();
    public Death death = new Death();
    public Combat combat = new Combat();
    public Balance balance = new Balance();
    public Acquisition acquisition = new Acquisition();
    public Effects effects = new Effects();
    public Notifications notifications = new Notifications();
    public Codex codex = new Codex();
    public AutoUpdate autoUpdate = new AutoUpdate();

    public static ActiveMacesConfig defaults() {
        return new ActiveMacesConfig();
    }

    public static final class Scarcity {
        public int maxTotalMaces = 2;
        public int maxUnenchantedMaces = 4;
        public int maxPerPlayer = 1;
        public boolean enforceOneByOneCrafting = true;
        public int globalCraftCooldownSeconds = 0;
        public UntrackedPolicy untrackedMacePolicy = UntrackedPolicy.REGISTER_IF_SPACE;
        public boolean trackCreativeAndCommandMaces = true;
        public boolean allowBypassPermission = true;
        public Ascension ascension = new Ascension();
    }

    public static final class Ascension {
        public boolean enabled = true;
        public List<MaceEnchant> triggerEnchants = new ArrayList<>(List.of(MaceEnchant.DENSITY, MaceEnchant.BREACH));
        public boolean refundHeavyCoreOnPurge = false;
    }

    public static final class Enchanting {
        public boolean allowEnchanting = true;
        public boolean allowWindBurstWithDamageEnchants = true;
        public boolean blockCurseOfVanishing = true;
        public boolean allowMendingRepair = true;
        public boolean allowBreezeRodAnvilRepair = true;
        public boolean allowMaceCombining = true;
        public GrindstonePolicy grindstonePolicy = GrindstonePolicy.ALLOW_AND_FREE_SLOT;
        public boolean stripLockedEnchantsFromLoot = true;
        public boolean enforceVillagerTrades = true;
        public EnumMap<MaceEnchant, Integer> quotas = defaultQuotas();
        public EnumMap<MaceEnchant, Integer> maxLevels = defaultMaxLevels();

        public static EnumMap<MaceEnchant, Integer> defaultQuotas() {
            EnumMap<MaceEnchant, Integer> map = new EnumMap<>(MaceEnchant.class);
            for (MaceEnchant enchant : MaceEnchant.values()) {
                map.put(enchant, enchant.defaultQuota());
            }
            return map;
        }

        public static EnumMap<MaceEnchant, Integer> defaultMaxLevels() {
            EnumMap<MaceEnchant, Integer> map = new EnumMap<>(MaceEnchant.class);
            for (MaceEnchant enchant : MaceEnchant.values()) {
                map.put(enchant, enchant.defaultMaxLevel());
            }
            return map;
        }
    }

    public static final class Storage {
        public StoragePolicy policy = StoragePolicy.INVENTORY_ONLY;
        public boolean allowEnderChests = false;
        public boolean allowShulkerBoxes = false;
        public boolean allowBundles = false;
        public boolean allowChests = false;
        public boolean allowTrappedChests = false;
        public boolean allowBarrels = false;
        public boolean allowHoppers = false;
        public boolean allowDroppersDispensers = false;
        public boolean allowAutoCrafters = false;
        public boolean allowItemFrames = false;
        public boolean allowArmorStands = false;
        public boolean allowDecoratedPots = false;
        public boolean allowWoodenShelves = false;
        public boolean allowCopperChests = false;
        public boolean allowMinecarts = false;
        public boolean allowChestBoats = false;
        public boolean allowDonkeyMuleLlama = false;

        public boolean allowAnvilWorkstation = true;
        public boolean allowEnchantingTableWorkstation = true;
        public boolean allowGrindstoneWorkstation = true;
        public boolean allowSmithingTableWorkstation = true;

        public boolean allowZombiePickup = false;
        public boolean allowPiglinPickup = false;
        public boolean allowFoxPickup = false;
        public boolean allowAllayPickup = false;
        public boolean allowCopperGolemPickup = false;

        public List<String> blockedCommandsWhileCarrying = defaultBlockedCommands();

        public static List<String> defaultBlockedCommands() {
            return new ArrayList<>(List.of(
                    "/ec", "/enderchest", "/pv", "/playervault", "/vault", "/ah", "/auction",
                    "/trade", "/backpack", "/bp", "/tpa", "/home", "/spawn", "/warp"
            ));
        }
    }

    public static final class Death {
        public OnDeathPolicy onDeathPolicy = OnDeathPolicy.DROP;
        public boolean overrideKeepInventory = true;
        public boolean preventVoidSpiteDrop = true;
        public VoidSpiteMode voidSpiteMode = VoidSpiteMode.TRANSFER_OR_BOUNCE;
        public boolean droppedMaceGlowEnabled = true;
        public ChatColor droppedMaceGlowColor = ChatColor.LIGHT_PURPLE;
        public int droppedMacePickupCooldownSeconds = 3;
        public boolean droppedMaceFireLavaImmune = true;
        public int droppedMaceDespawnSeconds = 300;
        public boolean combatLogDropEnabled = true;
        public int combatTagSeconds = 15;
        public int inactivityExpiryHours = 0;
        public InactivityAction inactivityAction = InactivityAction.REVOKE_AND_FREE_SLOT;
        public boolean duplicateDetection = true;
    }

    public static final class Combat {
        public boolean disablePvpDamage = false;
        public double baseDamageMultiplier = 1.0;
        public double pvpDamageMultiplier = 1.0;
        public double pveDamageMultiplier = 1.0;
        public double hardMaxDamageCap = 20.0;
        public double leaveTargetMinHearts = 1.0;
        public double breachArmorBypassCapPercent = 40.0;
        public boolean preventTotemBypassOverflow = true;
        public double totemOverflowCap = 0.0;
        public double minFallDistanceForSmash = 1.5;
        public double maxFallDistanceCounted = 8.0;
        public double fallDamageReductionOnSmashPercent = 100.0;
        public double aoeKnockbackMultiplier = 1.0;
        public double aoeKnockbackRadius = 5.0;
        public boolean shieldDisableEnabled = true;
        public double shieldDisableSeconds = 5.0;
        public double maceCooldownSeconds = 6.0;
        public CooldownScope maceCooldownScope = CooldownScope.SMASH_ONLY;
        public boolean maceCooldownActionbar = true;
        public double windChargeCooldownSeconds = 3.0;
        public boolean windChargeCooldownOnlyWithMace = true;
        public double enderPearlCooldownPenaltySeconds = 5.0;
        public List<String> disabledCraftingWorlds = new ArrayList<>();
        public List<String> disabledCombatWorlds = new ArrayList<>();
        public boolean worldGuardFlagEnabled = true;
        public String worldGuardFlagName = "allow-active-mace";
        public List<String> worldGuardBlacklistedRegions = new ArrayList<>();
    }

    public static final class Balance {
        public boolean indestructibleMaces = true;
        public int smashDurabilityCost = 1;
        public boolean disableMaceBlockBreaking = true;
        public boolean antiElytraSwap = true;
        public double antiElytraWindowSeconds = 5.0;
        public boolean antiRiptideSwap = true;
        public double antiRiptideWindowSeconds = 5.0;
        public boolean antiWindBurstLoop = true;
        public int antiWindBurstLoopMaxBounces = 2;
        public double antiWindBurstCooldownSeconds = 4.0;
        public boolean blockOffhandMace = true;
        public boolean blockTotemOrShieldInOffhandWhileWielding = true;
    }

    public static final class Acquisition {
        public int heavyCoreMaxCap = -1;
        public boolean blockHeavyCoreVaultDropWhenCapped = true;
        public String vaultFallbackReward = "DIAMOND:2";
        public double ominousVaultHeavyCoreChanceOverride = -1.0;
        public boolean disableVanillaRecipe = true;
        public boolean customRecipeEnabled = true;
        public List<String> customRecipeGrid = defaultRecipeGrid();
        public ForgingRitual forgingRitual = new ForgingRitual();

        public static List<String> defaultRecipeGrid() {
            return new ArrayList<>(List.of(
                    "EMPTY", "EMPTY", "EMPTY",
                    "EMPTY", "HEAVY_CORE", "EMPTY",
                    "EMPTY", "BREEZE_ROD", "EMPTY"
            ));
        }
    }

    public static final class ForgingRitual {
        public boolean enabled = false;
        public int durationSeconds = 60;
        public boolean broadcastApproxCoords = true;
        public boolean cosmeticLightning = true;
        public boolean cancelOnDeathOrDamage = true;
    }

    public static final class Effects {
        public EffectScope effectScope = EffectScope.CARRIED;
        public boolean glowingEnabled = false;
        public int glowingAmplifier = 0;
        public boolean speedEnabled = false;
        public int speedAmplifier = 0;
        public boolean slownessEnabled = false;
        public int slownessAmplifier = 0;
        public boolean strengthEnabled = false;
        public int strengthAmplifier = 0;
        public boolean weaknessEnabled = false;
        public int weaknessAmplifier = 0;
        public boolean resistanceEnabled = false;
        public int resistanceAmplifier = 0;
        public boolean healthBoostEnabled = false;
        public int healthBoostAmplifier = 0;
        public boolean maxHealthEnabled = false;
        public double maxHealthHearts = 0.0;

        public boolean coloredHolderNametag = true;
        public ChatColor plainColor = ChatColor.GRAY;
        public ChatColor densityColor = ChatColor.AQUA;
        public ChatColor breachColor = ChatColor.RED;
        public ChatColor windBurstColor = ChatColor.LIGHT_PURPLE;
        public boolean announceHolderJoinLeave = true;
        public boolean announceOwnershipTransfer = true;
        public String ownershipTransferTemplate = "{prefix}<white>{player}</white> <gray>is now the holder of</gray> <gradient:#ffcc33:#ff7b00>{tier} Mace #{serial}</gradient> <dark_gray>(was: {previous})</dark_gray>";

        public TrackMode trackMode = TrackMode.BOTH;
        public int trackUpdateIntervalTicks = 20;
        public int trackCoordinateFuzzRadius = 150;
        public boolean trackCrossDimension = false;
        public String trackNoSignalMessage = "<gray>No Active Mace signal in this dimension.</gray>";
        public int periodicCoordinateBroadcastMinutes = 0;
        public String coordinateBroadcastTemplate = "<gradient:#ffcc33:#ff7b00><bold>MACE SIGNAL</bold></gradient> <gray>»</gray> <white>{holder}</white> <dark_gray>|</dark_gray> <aqua>{world}</aqua> <dark_gray>|</dark_gray> <yellow>{x}, {y}, {z}</yellow> <dark_gray>(±{fuzz})</dark_gray>";

        public boolean bossBarEnabled = true;
        public BossBarMode bossBarMode = BossBarMode.GLOBAL;
        public double bossBarRange = 64.0;
        public ChatColor bossBarColor = ChatColor.LIGHT_PURPLE;
        public String bossBarTitle = "<gradient:#ffcc33:#ff7b00><bold>ACTIVE MACES</bold></gradient> <dark_gray>»</dark_gray> <white>{holders} holder(s)</white> <gray>| nearest: {nearest}</gray>";
        public double bossBarProgress = -1.0; // -1 uses holder pressure, otherwise fixed 0..1

        public boolean bountyEnabled = false;
        public BountyType bountyType = BountyType.ITEM_REWARD;
        public double bountyVaultBaseAmount = 500.0;
        public double bountyVaultPerStreak = 250.0;
        public String bountyItem = "DIAMOND";
        public int bountyItemBaseAmount = 2;
        public int bountyItemPerStreak = 1;
        public int bountyMaxItemAmount = 64;
    }

    public static final class EventSettings {
        public boolean chat = true;
        public boolean title = true;
        public boolean sound = true;
        public boolean lightning = false;
        public boolean discord = false;
        public String chatTemplate = "";
        public String titleTemplate = "";
        public String discordTemplate = "";
    }

    public static final class Notifications {
        public EventSettings forged = defaults(NotificationEvent.FORGED);
        public EventSettings enchantClaimed = defaults(NotificationEvent.ENCHANT_CLAIMED);
        public EventSettings ascensionPurge = defaults(NotificationEvent.ASCENSION_PURGE);
        public EventSettings destroyed = defaults(NotificationEvent.DESTROYED);
        public EventSettings stolenOnKill = defaults(NotificationEvent.STOLEN_ON_KILL);
        public EventSettings holderJoinLeave = defaults(NotificationEvent.HOLDER_JOIN_LEAVE);
        public EventSettings expired = defaults(NotificationEvent.EXPIRED);
        public EventSettings dupeAlert = defaults(NotificationEvent.DUPE_ALERT);
        public EventSettings bountyClaimed = defaults(NotificationEvent.BOUNTY_CLAIMED);

        public String itemNameTemplate = "<gradient:#ffcc33:#ff7b00><bold>{tier_badge} MACE</bold></gradient> <dark_gray>#{serial}</dark_gray>";
        public List<String> statLore = defaultStatLore();
        public boolean showStatLore = true;
        public String plainBadge = "<gray>PLAIN</gray>";
        public String densityBadge = "<aqua>DENSITY</aqua>";
        public String breachBadge = "<red>BREACH</red>";
        public String windBurstBadge = "<light_purple>WIND BURST</light_purple>";
        public int plainCustomModelData = 0;
        public int densityCustomModelData = 0;
        public int breachCustomModelData = 0;
        public int windBurstCustomModelData = 0;

        public boolean smashParticleEnabled = true;
        public String smashParticle = "GUST_EMITTER_LARGE";
        public int smashParticleCount = 24;
        public boolean smashSoundEnabled = true;
        public String smashSound = "minecraft:item.mace.smash_ground_heavy";
        public double smashSoundPitch = 1.0;
        public boolean lethalSmashLightning = true;

        public String discordWebhookUrl = "";
        public String discordUsername = "Active Maces";
        public String discordAvatarUrl = "";

        public static List<String> defaultStatLore() {
            return new ArrayList<>(List.of(
                    "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━",
                    "<gray>Tier: {tier_badge}",
                    "<gray>Serial: <white>#{serial}</white>",
                    "<gray>Forged by: <white>{forger}</white>",
                    "<gray>Holder: <white>{holder}</white>",
                    "<gray>PvP Kills: <red>{kills}</red> <dark_gray>|</dark_gray> <gray>Streak: <gold>{kill_streak}</gold>",
                    "<gray>Best Smash: <yellow>{best_smash} HP</yellow>",
                    "<gray>Claims: <aqua>{enchants}</aqua>",
                    "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━"
            ));
        }

        public static EventSettings defaults(NotificationEvent event) {
            EventSettings settings = new EventSettings();
            switch (event) {
                case FORGED -> {
                    settings.chatTemplate = "{prefix}<white>{player}</white> <gray>forged</gray> <gradient:#ffcc33:#ff7b00><bold>{tier} Mace #{serial}</bold></gradient><gray>!</gray>";
                    settings.titleTemplate = "<gradient:#ffcc33:#ff7b00><bold>MACE FORGED</bold></gradient>";
                    settings.sound = true;
                }
                case ENCHANT_CLAIMED -> {
                    settings.chatTemplate = "{prefix}<white>{player}</white> <gray>claimed</gray> <aqua>{enchant} {level}</aqua> <gray>on Mace</gray> <gold>#{serial}</gold> <dark_gray>({claimed}/{quota})</dark_gray>";
                    settings.title = false;
                    settings.discord = true;
                }
                case ASCENSION_PURGE -> {
                    settings.chatTemplate = "{prefix}<gradient:#ffcc33:#ff0000><bold>ASCENSION PURGE!</bold></gradient> <gray>The legendary maces have ascended and</gray> <red>{purged}</red> <gray>lesser mace(s) shattered!</gray>";
                    settings.titleTemplate = "<gradient:#ffcc33:#ff0000><bold>LEGENDARY ASCENSION</bold></gradient>";
                    settings.lightning = true;
                    settings.discord = true;
                }
                case DESTROYED -> {
                    settings.chatTemplate = "{prefix}<red>Mace #{serial}</red> <gray>was destroyed</gray> <dark_gray>({reason})</dark_gray><gray>. A slot has opened.</gray>";
                    settings.title = false;
                }
                case STOLEN_ON_KILL -> {
                    settings.chatTemplate = "{prefix}<white>{player}</white> <gray>took</gray> <gradient:#ffcc33:#ff7b00>Mace #{serial}</gradient> <gray>from</gray> <white>{victim}</white><gray>!</gray>";
                    settings.title = false;
                    settings.discord = true;
                }
                case HOLDER_JOIN_LEAVE -> {
                    settings.chatTemplate = "{prefix}<white>{player}</white> <gray>{action} carrying</gray> <gradient:#ffcc33:#ff7b00>{tier} Mace #{serial}</gradient><gray>.</gray>";
                    settings.title = false;
                    settings.sound = false;
                }
                case EXPIRED -> {
                    settings.chatTemplate = "{prefix}<yellow>Mace #{serial}</yellow> <gray>expired after inactivity from</gray> <white>{player}</white><gray>.</gray>";
                    settings.title = false;
                    settings.discord = true;
                }
                case DUPE_ALERT -> {
                    settings.chatTemplate = "{prefix}<dark_red><bold>DUPE DETECTED!</bold></dark_red> <gray>Removed a duplicate of Mace</gray> <gold>#{serial}</gold> <gray>from</gray> <white>{player}</white><gray>.</gray>";
                    settings.titleTemplate = "<dark_red><bold>DUPE DETECTED</bold></dark_red>";
                    settings.lightning = false;
                    settings.discord = true;
                }
                case BOUNTY_CLAIMED -> {
                    settings.chatTemplate = "{prefix}<white>{player}</white> <gray>claimed the</gray> <gold>{reward}</gold> <gray>bounty on</gray> <white>{victim}</white><gray>!</gray>";
                    settings.titleTemplate = "<gold><bold>BOUNTY CLAIMED</bold></gold>";
                    settings.discord = true;
                }
            }
            settings.discordTemplate = "**" + event.label() + "** • {summary}";
            return settings;
        }
    }

    public static final class Codex {
        public boolean playerCodexEnabled = true;
    }

    /**
     * GitHub-release based self-update engine. A newer release jar is downloaded, verified,
     * staged, then swapped in for the currently loaded plugin jar. With zero players online the
     * server restarts automatically; otherwise it waits for the next empty-server window.
     */
    public static final class AutoUpdate {
        public boolean enabled = true;
        public String repository = "chiragwastaken/ActiveMaces";
        public String feedUrl = "";
        public int checkIntervalMinutes = 360;
        public int initialDelaySeconds = 30;
        public boolean autoInstall = true;
        public RestartMode restartMode = RestartMode.AUTO;
        public int emptyConfirmSeconds = 10;
        public int emptyPollSeconds = 2;
        public int restartDelaySeconds = 10;
        public String restartCommand = "";
        public boolean maintenanceWindowEnabled = false;
        public String maintenanceWindowStart = "04:00";
        public String maintenanceWindowEnd = "06:00";
        public boolean keepOldJarBackup = true;
    }

    public static final List<String> GLOW_COLORS = List.of(
            "LIGHT_PURPLE", "GOLD", "AQUA", "RED", "GREEN", "YELLOW", "BLUE", "WHITE", "DARK_PURPLE", "DARK_AQUA"
    );
}
