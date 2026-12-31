package dev.activemaces.scarcity;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.data.DatabaseManager;
import dev.activemaces.data.LocationType;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.data.MaceTier;
import dev.activemaces.effects.NotificationService;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.tracking.MaceTracker.MacePresence;
import dev.activemaces.tracking.MaceTracker.StackContext;
import dev.activemaces.tracking.MaceTracker.StackStatus;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Owns every scarcity rule: global/plain/per-player caps, crafting reservations, first-come
 * enchantment quotas, Ascension Purge and slot recovery.
 */
public final class ScarcityEngine {

    public record MintResult(MaceRecord record, String error) {
        public boolean success() {
            return record != null;
        }
    }

    public record CraftCheck(boolean allowed, String reason) {
    }

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;
    private final DatabaseManager database;
    private int pendingCraftReservations;
    private final Map<UUID, Integer> pendingByPlayer = new HashMap<>();
    private final AtomicBoolean ascensionCheckQueued = new AtomicBoolean(false);
    private long lastDestructionAt;

    public ScarcityEngine(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
        this.database = plugin.database();
        this.lastDestructionAt = database.latestAuditTimestamp("MACE_DESTROYED");
    }

    // ------------------------------------------------------------------
    // Quota/count queries
    // ------------------------------------------------------------------

    public int claimedCount(MaceEnchant enchant) {
        int count = 0;
        for (MaceRecord record : tracker.activeRecords()) {
            if (record.claims.contains(enchant)) count++;
        }
        return count;
    }

    public int plainCount() {
        int count = 0;
        for (MaceRecord record : tracker.activeRecords()) {
            if (record.claims.isEmpty()) count++;
        }
        return count;
    }

    public int remainingGlobal() {
        int max = plugin.config().get().scarcity.maxTotalMaces;
        if (max < 0) return -1;
        return Math.max(0, max - tracker.activeCount());
    }

    public int remainingPlain() {
        int max = plugin.config().get().scarcity.maxUnenchantedMaces;
        if (max < 0) return -1;
        return Math.max(0, max - plainCount());
    }

    public int remainingQuota(MaceEnchant enchant) {
        int max = plugin.config().get().enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
        if (max < 0) return -1;
        return Math.max(0, max - claimedCount(enchant));
    }

    public boolean isEnchantLocked(MaceEnchant enchant, ActiveMacesConfig cfg) {
        int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
        if (quota == 0) return true;
        if (quota < 0) return false;
        return claimedCount(enchant) >= quota;
    }

    public boolean allTriggerEnchantsFull() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<MaceEnchant> triggers = cfg.scarcity.ascension.triggerEnchants;
        if (!cfg.scarcity.ascension.enabled || triggers == null || triggers.isEmpty()) return false;
        for (MaceEnchant enchant : triggers) {
            int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
            if (quota <= 0) return false;
            if (claimedCount(enchant) < quota) return false;
        }
        return true;
    }

    /** True while all configured trigger enchants are full: only trigger-claiming legendary maces may exist. */
    public boolean isAscensionLocked() {
        return allTriggerEnchantsFull();
    }

    public boolean canBypass(Player player) {
        ActiveMacesConfig cfg = plugin.config().get();
        return player != null && cfg.scarcity.allowBypassPermission && player.hasPermission("activemaces.bypass");
    }

    public long globalCraftCooldownRemainingMillis() {
        ActiveMacesConfig cfg = plugin.config().get();
        if (cfg.scarcity.globalCraftCooldownSeconds <= 0) return 0;
        long elapsed = System.currentTimeMillis() - lastDestructionAt;
        long total = cfg.scarcity.globalCraftCooldownSeconds * 1000L;
        return Math.max(0, total - elapsed);
    }

    // ------------------------------------------------------------------
    // Crafting checks and reservations
    // ------------------------------------------------------------------

    public CraftCheck canCraftNewMace(Player player) {
        ActiveMacesConfig cfg = plugin.config().get();
        if (canBypass(player)) return new CraftCheck(true, "");
        if (allTriggerEnchantsFull()) {
            return new CraftCheck(false, "The legendary maces have ascended — crafting is locked until one is lost.");
        }
        long cooldown = globalCraftCooldownRemainingMillis();
        if (cooldown > 0) {
            return new CraftCheck(false, "A mace was recently destroyed. Global forge cooldown: " + Text.duration(cooldown) + ".");
        }
        int maxTotal = cfg.scarcity.maxTotalMaces;
        int active = tracker.activeCount();
        if (maxTotal == 0) return new CraftCheck(false, "Mace crafting is disabled (max-total-maces is 0).");
        if (maxTotal > 0 && active + pendingCraftReservations + 1 > maxTotal) {
            return new CraftCheck(false, "The server mace cap is full (" + active + "/" + maxTotal + ").");
        }
        int maxPlain = cfg.scarcity.maxUnenchantedMaces;
        if (maxPlain == 0) return new CraftCheck(false, "Plain mace crafting is disabled (max-unenchanted-maces is 0).");
        if (maxPlain > 0 && plainCount() + pendingCraftReservations + 1 > maxPlain) {
            return new CraftCheck(false, "The plain mace cap is full (" + plainCount() + "/" + maxPlain + ").");
        }
        int perPlayer = cfg.scarcity.maxPerPlayer;
        if (player != null && perPlayer >= 0) {
            int owned = tracker.countActiveOwnedBy(player.getUniqueId()) + pendingByPlayer.getOrDefault(player.getUniqueId(), 0);
            if (owned + 1 > perPlayer) {
                return new CraftCheck(false, "You can only hold " + perPlayer + " Active Mace" + (perPlayer == 1 ? "" : "s") + " at once.");
            }
        }
        return new CraftCheck(true, "");
    }

    public void reserveCraft(Player player) {
        pendingCraftReservations++;
        if (player != null) pendingByPlayer.merge(player.getUniqueId(), 1, Integer::sum);
    }

    public void releaseCraft(Player player) {
        pendingCraftReservations = Math.max(0, pendingCraftReservations - 1);
        if (player != null) {
            pendingByPlayer.computeIfPresent(player.getUniqueId(), (uuid, count) -> count <= 1 ? null : count - 1);
        }
    }

    public void releaseCraftLater(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> releaseCraft(player));
    }

    /**
     * Adopts any freshly crafted untracked maces in the player's inventory, respecting caps and bypass.
     * Called on the tick after CraftItemEvent.
     */
    public void adoptCraftedMaces(Player player) {
        if (player == null || !player.isOnline()) return;
        ActiveMacesConfig cfg = plugin.config().get();
        boolean bypass = canBypass(player);
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!tracker.isMace(stack) || tracker.trackedUuid(stack) != null) continue;
            StackContext context = StackContext.playerInventory(player, slot);
            MaceRecord record = tryRegisterNewMace(player, stack, context, bypass, "crafted", true);
            if (record == null) {
                player.getInventory().setItem(slot, null);
                player.sendMessage(Text.parse(cfg.prefix + "<red>Your crafted mace could not be registered because the server mace cap filled.</red>"));
            } else {
                dispatchForged(record, player, "forged");
            }
        }
    }

    // ------------------------------------------------------------------
    // Untracked / legacy / creative mace policy
    // ------------------------------------------------------------------

    public StackStatus handleUntrackedMace(ItemStack stack, StackContext context) {
        ActiveMacesConfig cfg = plugin.config().get();
        Player actor = context.player;
        if (actor != null && actor.getGameMode() == GameMode.CREATIVE && !cfg.scarcity.trackCreativeAndCommandMaces) {
            return StackStatus.IGNORED;
        }
        switch (cfg.scarcity.untrackedMacePolicy) {
            case IGNORE -> {
                return StackStatus.IGNORED;
            }
            case DELETE -> {
                auditUntracked(actor, "UNTRACKED_DELETED", "Untracked mace deleted by policy at " + context.locationType);
                notifyUntrackedRemoved(actor);
                return StackStatus.REMOVED_POLICY;
            }
            case STRIP_ENCHANTS -> {
                stack.removeEnchantments();
                MaceRecord record = tryRegisterNewMace(actor, stack, context, canBypass(actor), "stripped", false);
                if (record == null) {
                    auditUntracked(actor, "UNTRACKED_DELETED", "Stripped untracked mace could not be registered; deleted");
                    notifyUntrackedRemoved(actor);
                    return StackStatus.REMOVED_POLICY;
                }
                dispatchForged(record, actor, "adopted");
                return StackStatus.OK;
            }
            case REGISTER_IF_SPACE -> {
                boolean bypass = canBypass(actor);
                if (!bypass) {
                    EnumMap<MaceEnchant, Integer> actual = trackedLevels(stack);
                    String reason = validateNewMace(actor, actual.keySet(), false, true);
                    if (reason != null) {
                        auditUntracked(actor, "UNTRACKED_DELETED", "No room for untracked mace: " + reason);
                        notifyUntrackedRemoved(actor);
                        return StackStatus.REMOVED_POLICY;
                    }
                }
                MaceRecord record = tryRegisterNewMace(actor, stack, context, bypass, "adopted", false);
                if (record == null) {
                    notifyUntrackedRemoved(actor);
                    return StackStatus.REMOVED_POLICY;
                }
                dispatchForged(record, actor, "adopted");
                return StackStatus.OK;
            }
        }
        return StackStatus.IGNORED;
    }

    private void auditUntracked(Player actor, String type, String details) {
        database.addAudit(type, actor == null ? "SYSTEM" : actor.getName(), null, details);
    }

    private void notifyUntrackedRemoved(Player actor) {
        if (actor == null) return;
        actor.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>That mace is not registered and cannot be kept on this server.</red>"));
        actor.playSound(actor.getLocation(), "minecraft:block.glass.break", org.bukkit.SoundCategory.MASTER, 0.8f, 0.8f);
    }

    private MaceRecord tryRegisterNewMace(Player actor, ItemStack stack, StackContext context, boolean bypass, String source, boolean adoption) {
        ActiveMacesConfig cfg = plugin.config().get();
        EnumMap<MaceEnchant, Integer> actual = trackedLevels(stack);
        if (!bypass) {
            String reason = validateNewMace(actor, actual.keySet(), false, adoption);
            if (reason != null) return null;
        }
        MaceRecord record = MaceRecord.createNew(actor == null ? null : actor.getUniqueId().toString(),
                actor == null ? "Legacy" : actor.getName());
        record.serialNumber = database.nextSerial();
        record.claims = new java.util.LinkedHashSet<>();
        for (MaceEnchant enchant : actual.keySet()) {
            if (bypass || cfg.enchanting.allowEnchanting) record.claims.add(enchant);
            if (!bypass) {
                Enchantment bukkit = enchant.bukkit();
                int maxLevel = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
                int level = actual.getOrDefault(enchant, 0);
                if (bukkit != null && maxLevel > 0 && level > maxLevel) {
                    stack.addUnsafeEnchantment(bukkit, maxLevel);
                }
            }
        }
        record.lastSeenAt = System.currentTimeMillis();
        tracker.assignNewMace(record, stack, context);
        database.addAudit("MACE_REGISTERED", actor == null ? "SYSTEM" : actor.getName(), record.maceUuid,
                "Serial #" + record.serialNumber + " registered from " + source + "/" + context.locationType
                        + (bypass ? " (bypass)" : "") + " claims=" + DatabaseManager.claimsToCsv(record.claims));
        scheduleAscensionCheck();
        return record;
    }

    public EnumMap<MaceEnchant, Integer> trackedLevels(ItemStack stack) {
        EnumMap<MaceEnchant, Integer> levels = new EnumMap<>(MaceEnchant.class);
        if (stack == null) return levels;
        for (MaceEnchant enchant : MaceEnchant.values()) {
            Enchantment bukkit = enchant.bukkit();
            if (bukkit == null) continue;
            int level = stack.getEnchantmentLevel(bukkit);
            if (level > 0) levels.put(enchant, level);
        }
        return levels;
    }

    /**
     * Validates adding a brand-new mace with the given claims. Returns null if allowed, otherwise a
     * human-readable denial reason.
     */
    public String validateNewMace(Player actor, Set<MaceEnchant> claims, boolean bypass, boolean adoption) {
        if (bypass) return null;
        ActiveMacesConfig cfg = plugin.config().get();
        int queued = adoption ? Math.max(1, pendingCraftReservations) : pendingCraftReservations + 1;
        if (allTriggerEnchantsFull()) {
            return "the legendary maces have ascended; no further maces may be created";
        }
        int maxTotal = cfg.scarcity.maxTotalMaces;
        if (maxTotal == 0) return "mace creation is disabled (max-total-maces is 0)";
        if (maxTotal > 0 && tracker.activeCount() + queued > maxTotal) {
            return "the server mace cap is full (" + tracker.activeCount() + "/" + maxTotal + ")";
        }
        if (claims == null || claims.isEmpty()) {
            int maxPlain = cfg.scarcity.maxUnenchantedMaces;
            if (maxPlain == 0) return "plain maces are disabled";
            if (maxPlain > 0 && plainCount() + queued > maxPlain) {
                return "the plain mace cap is full (" + plainCount() + "/" + maxPlain + ")";
            }
        } else {
            if (!cfg.enchanting.allowEnchanting) return "enchanting is disabled on this server";
            for (MaceEnchant enchant : claims) {
                if (enchant == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing) {
                    return "Curse of Vanishing is blocked";
                }
                if (enchant == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair) {
                    return "Mending is disabled";
                }
                int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
                if (quota == 0) return enchant.display() + " is banned";
                if (quota > 0 && claimedCount(enchant) >= quota) return enchant.display() + " quota is already full";
                int maxLevel = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
                if (maxLevel <= 0) return enchant.display() + " level cap is zero";
            }
        }
        if (actor != null) {
            int perPlayer = cfg.scarcity.maxPerPlayer;
            if (perPlayer >= 0) {
                int owned = tracker.countActiveOwnedBy(actor.getUniqueId());
                int playerQueued = adoption ? Math.max(1, pendingByPlayer.getOrDefault(actor.getUniqueId(), 0))
                        : pendingByPlayer.getOrDefault(actor.getUniqueId(), 0) + 1;
                if (owned + playerQueued > perPlayer) {
                    return "you already hold the maximum of " + perPlayer + " mace" + (perPlayer == 1 ? "" : "s");
                }
            }
        }
        return null;
    }

    /**
     * Registers an automatically crafted mace (Crafter block) before it leaves the crafter.
     * Returns null when crafting is currently forbidden.
     */
    public ItemStack registerAutomatedCrafterMace(ItemStack result) {
        if (result == null || result.getType() != Material.MACE) return null;
        CraftCheck check = canCraftNewMace(null);
        if (!check.allowed()) return null;
        MaceRecord record = MaceRecord.createNew(null, "Auto Crafter");
        record.serialNumber = database.nextSerial();
        record.claims = new java.util.LinkedHashSet<>();
        record.locationType = LocationType.CONTAINER;
        tracker.putRecord(record);
        tracker.applyAesthetics(result, record);
        database.saveMace(record);
        database.addAudit("MACE_AUTOCRAFTED", "Auto Crafter", record.maceUuid,
                "Serial #" + record.serialNumber + " produced by a Crafter block");
        scheduleAscensionCheck();
        return result;
    }

    // ------------------------------------------------------------------
    // Minting
    // ------------------------------------------------------------------

    public MintResult mintMace(Player target, String spec, boolean bypass, String actorName) {
        if (target == null || !target.isOnline()) return new MintResult(null, "Target player must be online.");
        String normalized = spec == null ? "plain" : spec.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        EnumSet<MaceEnchant> claims;
        switch (normalized) {
            case "plain", "" -> claims = EnumSet.noneOf(MaceEnchant.class);
            case "density" -> claims = EnumSet.of(MaceEnchant.DENSITY);
            case "breach" -> claims = EnumSet.of(MaceEnchant.BREACH);
            case "wind_burst", "windburst" -> claims = EnumSet.of(MaceEnchant.WIND_BURST);
            default -> {
                return new MintResult(null, "Unknown mace type '" + spec + "'. Use plain, density, breach or wind_burst.");
            }
        }
        ActiveMacesConfig cfg = plugin.config().get();
        EnumMap<MaceEnchant, Integer> levels = new EnumMap<>(MaceEnchant.class);
        for (MaceEnchant enchant : claims) {
            int defaultLevel = switch (enchant) {
                case DENSITY -> 3;
                case BREACH -> 2;
                case WIND_BURST -> 1;
                default -> 1;
            };
            int cap = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
            levels.put(enchant, Math.max(1, cap <= 0 ? 1 : Math.min(defaultLevel, cap)));
        }
        // Only the explicit --bypass flag bypasses caps for /am give; the recipient's bypass permission
        // does not silently exempt admin-minted maces from the scarcity rules.
        MintResult result = mintCustom(target, claims, levels, actorName, bypass, "MACE_MINTED", "minted");
        return result;
    }

    public MintResult mintReplacement(Player target, MaceRecord source, String actorName) {
        if (target == null || !target.isOnline()) return new MintResult(null, "Target player must be online.");
        EnumSet<MaceEnchant> claims = EnumSet.noneOf(MaceEnchant.class);
        claims.addAll(source.claims);
        ActiveMacesConfig cfg = plugin.config().get();
        EnumMap<MaceEnchant, Integer> levels = new EnumMap<>(MaceEnchant.class);
        for (MaceEnchant enchant : claims) {
            int defaultLevel = switch (enchant) {
                case DENSITY -> 3;
                case BREACH -> 2;
                default -> 1;
            };
            int cap = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
            int level = Math.max(1, cap <= 0 ? 1 : Math.min(defaultLevel, cap));
            levels.put(enchant, level);
        }
        return mintCustom(target, claims, levels, actorName, true, "MACE_REPLACEMENT_MINTED", "minted as a replacement");
    }

    private MintResult mintCustom(Player target, Set<MaceEnchant> claims, Map<MaceEnchant, Integer> levels,
                                  String actorName, boolean bypass, String auditType, String verb) {
        ActiveMacesConfig cfg = plugin.config().get();
        if (!bypass) {
            String reason = validateNewMace(target, claims, false, false);
            if (reason != null) return new MintResult(null, reason);
        }
        MaceRecord record = MaceRecord.createNew(target.getUniqueId().toString(), actorName == null ? target.getName() : actorName);
        record.serialNumber = database.nextSerial();
        record.claims = new java.util.LinkedHashSet<>(claims);
        record.holderUuid = target.getUniqueId().toString();
        record.holderName = target.getName();
        record.locationType = LocationType.PLAYER_INV;
        record.lastWorld = target.getWorld().getName();
        record.lastX = target.getLocation().getX();
        record.lastY = target.getLocation().getY();
        record.lastZ = target.getLocation().getZ();
        record.lastSeenAt = System.currentTimeMillis();

        ItemStack stack = new ItemStack(Material.MACE);
        for (MaceEnchant enchant : claims) {
            Enchantment bukkit = enchant.bukkit();
            if (bukkit == null) continue;
            int level = Math.max(1, levels.getOrDefault(enchant, 1));
            stack.addUnsafeEnchantment(bukkit, level);
        }
        tracker.putRecord(record);
        tracker.applyAesthetics(stack, record);

        Map<Integer, ItemStack> leftover = target.getInventory().addItem(stack);
        if (!leftover.isEmpty()) {
            tracker.applyAesthetics(stack, record);
            for (ItemStack rest : leftover.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), rest);
            }
        } else {
            tracker.scanPlayer(target, false);
        }

        database.addAudit(auditType, actorName == null ? target.getName() : actorName, record.maceUuid,
                "Serial #" + record.serialNumber + " " + verb + " for " + target.getName()
                        + " claims=" + DatabaseManager.claimsToCsv(record.claims) + (bypass ? " (bypass)" : ""));
        dispatchForged(record, target, verb);
        scheduleAscensionCheck();
        return new MintResult(record, null);
    }

    public void dispatchStolenOnKill(MaceRecord record, Player newHolder, String previousName, String verb) {
        NotificationService notifications = plugin.notifications();
        if (notifications == null || record == null || newHolder == null) return;
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", newHolder.getName());
        placeholders.put("victim", previousName == null || previousName.isBlank() ? "the void" : previousName);
        placeholders.put("serial", Integer.toString(record.serialNumber));
        placeholders.put("tier", record.tier().label());
        placeholders.put("uuid", record.shortUuid());
        placeholders.put("verb", verb == null ? "took" : verb);
        placeholders.put("summary", newHolder.getName() + " took " + record.tier().label() + " Mace #" + record.serialNumber + " from " + placeholders.get("victim") + " (" + placeholders.get("verb") + ").");
        notifications.dispatch(NotificationEvent.STOLEN_ON_KILL, placeholders, newHolder.getLocation());
    }

    public void dispatchForged(MaceRecord record, Player player, String verb) {
        NotificationService notifications = plugin.notifications();
        if (notifications == null) return;
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", player == null ? "Server" : player.getName());
        placeholders.put("tier", record.tier().label());
        placeholders.put("tier_badge", record.tier().label());
        placeholders.put("serial", Integer.toString(record.serialNumber));
        placeholders.put("uuid", record.shortUuid());
        placeholders.put("verb", verb);
        placeholders.put("summary", (player == null ? "Server" : player.getName()) + " " + verb + " " + record.tier().label() + " Mace #" + record.serialNumber + ".");
        notifications.dispatch(NotificationEvent.FORGED, placeholders, player == null ? null : player.getLocation());
    }

    // ------------------------------------------------------------------
    // Enchantment claim hooks and Ascension Purge
    // ------------------------------------------------------------------

    public void onEnchantClaimed(MaceRecord record, Player actor, MaceEnchant enchant, int level) {
        ActiveMacesConfig cfg = plugin.config().get();
        int claimed = claimedCount(enchant);
        int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
        database.addAudit("ENCHANT_CLAIMED", actor == null ? "SYSTEM" : actor.getName(), record.maceUuid,
                "Mace #" + record.serialNumber + " claimed " + enchant.display() + " " + MaceTracker.roman(level)
                        + " (" + claimed + "/" + (quota < 0 ? "∞" : quota) + ")");
        NotificationService notifications = plugin.notifications();
        if (notifications != null) {
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("player", actor == null ? "Server" : actor.getName());
            placeholders.put("enchant", enchant.display());
            placeholders.put("level", MaceTracker.roman(level));
            placeholders.put("serial", Integer.toString(record.serialNumber));
            placeholders.put("tier", record.tier().label());
            placeholders.put("claimed", Integer.toString(claimed));
            placeholders.put("quota", quota < 0 ? "∞" : Integer.toString(quota));
            placeholders.put("summary", "Mace #" + record.serialNumber + " claimed " + enchant.display() + " " + MaceTracker.roman(level) + " (" + claimed + "/" + (quota < 0 ? "unlimited" : quota) + ").");
            notifications.dispatch(NotificationEvent.ENCHANT_CLAIMED, placeholders, actor == null ? null : actor.getLocation());
        }
        scheduleAscensionCheck();
    }

    public void scheduleAscensionCheck() {
        if (ascensionCheckQueued.compareAndSet(false, true)) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                ascensionCheckQueued.set(false);
                checkAscensionPurge();
            });
        }
    }

    /** Fires the purge exactly when all trigger-enchant quotas are full and any lesser mace still exists. */
    public void checkAscensionPurge() {
        if (!allTriggerEnchantsFull()) return;
        List<MaceRecord> purgeable = new ArrayList<>();
        for (MaceRecord record : tracker.activeRecords()) {
            if (!claimsAnyTrigger(record)) purgeable.add(record);
        }
        if (purgeable.isEmpty()) return;
        performAscensionPurge(false, "Ascension", null);
    }

    private boolean claimsAnyTrigger(MaceRecord record) {
        List<MaceEnchant> triggers = plugin.config().get().scarcity.ascension.triggerEnchants;
        if (triggers == null || triggers.isEmpty()) return false;
        for (MaceEnchant trigger : triggers) {
            if (record.claims.contains(trigger)) return true;
        }
        return false;
    }

    public int performAscensionPurge(boolean manual, String actor, Player actorPlayer) {
        ActiveMacesConfig cfg = plugin.config().get();
        List<MaceRecord> purgeable = new ArrayList<>();
        List<MaceRecord> survivors = new ArrayList<>();
        for (MaceRecord record : tracker.activeRecords()) {
            if (claimsAnyTrigger(record)) survivors.add(record);
            else purgeable.add(record);
        }
        if (purgeable.isEmpty()) return 0;
        boolean refund = cfg.scarcity.ascension.refundHeavyCoreOnPurge;
        int purged = 0;
        Location broadcastLocation = null;
        for (MaceRecord record : purgeable) {
            int removed = revokeMace(record, MaceState.REVOKED, manual ? "manual_ascension_purge" : "ascension_purge", actor, refund, false, false);
            purged++;
            if (broadcastLocation == null) broadcastLocation = MaceTracker.locationOf(record);
        }
        for (MaceRecord survivor : survivors) {
            if (survivor.holderUuid != null) {
                Player holder = Bukkit.getPlayer(UUID.fromString(survivor.holderUuid));
                if (holder != null) {
                    broadcastLocation = holder.getLocation();
                    break;
                }
            }
        }
        if (broadcastLocation == null && !Bukkit.getOnlinePlayers().isEmpty()) {
            broadcastLocation = Bukkit.getOnlinePlayers().iterator().next().getLocation();
        }

        database.addAudit("ASCENSION_PURGE", actor == null ? "SYSTEM" : actor, null,
                (manual ? "Manual" : "Automatic") + " Ascension Purge: " + purged + " lesser mace(s) shattered; "
                        + survivors.size() + " legendary survivor(s); refundHeavyCores=" + refund);
        NotificationService notifications = plugin.notifications();
        if (notifications != null) {
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("purged", Integer.toString(purged));
            placeholders.put("survivors", Integer.toString(survivors.size()));
            placeholders.put("trigger", triggerNames());
            placeholders.put("actor", actor == null ? "SYSTEM" : actor);
            placeholders.put("summary", "Ascension Purge shattered " + purged + " lesser mace(s); " + survivors.size() + " legendary mace(s) remain.");
            notifications.dispatch(NotificationEvent.ASCENSION_PURGE, placeholders, broadcastLocation);
        }
        tracker.refreshOnlineItemsLater();
        return purged;
    }

    private String triggerNames() {
        List<MaceEnchant> triggers = plugin.config().get().scarcity.ascension.triggerEnchants;
        StringBuilder builder = new StringBuilder();
        if (triggers != null) {
            for (MaceEnchant trigger : triggers) {
                if (builder.length() > 0) builder.append(" + ");
                builder.append(trigger.display());
            }
        }
        return builder.length() == 0 ? "none" : builder.toString();
    }

    // ------------------------------------------------------------------
    // Destruction, revocation and slot recovery
    // ------------------------------------------------------------------

    public int markDestroyed(MaceRecord record, String reason, String actor, boolean announce) {
        return revokeMace(record, MaceState.DESTROYED, reason, actor, false, announce, true);
    }

    public int revokeMace(MaceRecord record, MaceState newState, String reason, String actor, boolean refundHeavyCore, boolean announceDestroyed) {
        return revokeMace(record, newState, reason, actor, refundHeavyCore, announceDestroyed, newState == MaceState.DESTROYED);
    }

    private int revokeMace(MaceRecord record, MaceState newState, String reason, String actor, boolean refundHeavyCore,
                           boolean announceDestroyed, boolean destructionCooldown) {
        if (record == null || !record.isActive()) return 0;
        long now = System.currentTimeMillis();
        record.state = newState;
        record.expiryDropPending = false;
        record.killStreak = 0;
        record.lastSeenAt = now;
        String eventType = switch (newState) {
            case DESTROYED -> "MACE_DESTROYED";
            case EXPIRED -> "MACE_EXPIRED";
            case REVOKED -> "MACE_REVOKED";
            default -> "MACE_REVOKED";
        };
        int removed = tracker.purgeEverywhere(record, refundHeavyCore);
        database.saveMace(record);
        database.addAudit(eventType, actor == null ? "SYSTEM" : actor, record.maceUuid,
                "Serial #" + record.serialNumber + " -> " + newState + " (" + reason + "), copies removed=" + removed
                        + ", freedClaims=" + DatabaseManager.claimsToCsv(record.claims));
        if (destructionCooldown) lastDestructionAt = now;
        if (announceDestroyed && newState == MaceState.DESTROYED) {
            NotificationService notifications = plugin.notifications();
            if (notifications != null) {
                Map<String, String> placeholders = new LinkedHashMap<>();
                placeholders.put("serial", Integer.toString(record.serialNumber));
                placeholders.put("uuid", record.shortUuid());
                placeholders.put("reason", (reason == null ? "destroyed" : reason).replace('_', ' '));
                placeholders.put("actor", actor == null ? "SYSTEM" : actor);
                placeholders.put("tier", record.tier().label());
                placeholders.put("summary", "Mace #" + record.serialNumber + " was destroyed (" + reason + "). A slot has opened.");
                notifications.dispatch(NotificationEvent.DESTROYED, placeholders, MaceTracker.locationOf(record));
            }
        }
        scheduleAscensionCheck();
        return removed;
    }

    /** Marks a mace consumed as the sacrifice in an anvil/grindstone combination without deleting the result. */
    public void markConsumedInCombination(MaceRecord record, Player actor) {
        if (record == null || !record.isActive()) return;
        record.state = MaceState.DESTROYED;
        record.killStreak = 0;
        record.lastSeenAt = System.currentTimeMillis();
        tracker.removePresence(record.maceUuid);
        database.saveMace(record);
        database.addAudit("MACE_CONSUMED_IN_COMBINATION", actor == null ? "SYSTEM" : actor.getName(), record.maceUuid,
                "Serial #" + record.serialNumber + " consumed as a combination sacrifice; slot and claims freed");
        scheduleAscensionCheck();
    }

    public ScannerResult applyGrindstoneFreedom(Player player) {
        ActiveMacesConfig cfg = plugin.config().get();
        if (cfg.enchanting.grindstonePolicy != dev.activemaces.config.ConfigEnums.GrindstonePolicy.ALLOW_AND_FREE_SLOT) {
            return new ScannerResult(0, 0);
        }
        int maces = 0;
        int freed = 0;
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            MaceRecord record = tracker.recordForStack(stack);
            if (record == null || !record.isActive()) continue;
            maces++;
            EnumMap<MaceEnchant, Integer> actual = trackedLevels(stack);
            java.util.LinkedHashSet<MaceEnchant> actualClaims = new java.util.LinkedHashSet<>(actual.keySet());
            if (!actualClaims.equals(record.claims)) {
                int before = record.claims.size();
                record.claims.clear();
                record.claims.addAll(actualClaims);
                freed += Math.max(0, before - record.claims.size());
                record.lastSeenAt = System.currentTimeMillis();
                database.saveMace(record);
                database.addAudit("GRINDSTONE_CLAIMS_RELEASED", player.getName(), record.maceUuid,
                        "Mace #" + record.serialNumber + " claims now " + DatabaseManager.claimsToCsv(record.claims));
            }
        }
        if (maces > 0) {
            tracker.refreshOnlineItemsLater();
            scheduleAscensionCheck();
        }
        return new ScannerResult(maces, freed);
    }

    public record ScannerResult(int maces, int freedClaims) {
    }

    public boolean stripMaceEnchants(MaceRecord record, Player actor) {
        if (record == null || !record.isActive()) return false;
        int before = record.claims.size();
        record.claims.clear();
        record.pendingStrip = true;
        record.lastSeenAt = System.currentTimeMillis();
        database.saveMace(record);
        database.addAudit("ENCHANTS_STRIPPED", actor == null ? "SYSTEM" : actor.getName(), record.maceUuid,
                "Cleared " + before + " claim(s); physical strip " + (isHolderOnline(record) ? "applied immediately" : "will be applied lazily on next holder scan"));
        Player holder = onlineHolder(record);
        if (holder != null) {
            tracker.scanPlayer(holder, false);
        }
        scheduleAscensionCheck();
        tracker.refreshOnlineItemsLater();
        return true;
    }

    public boolean isHolderOnline(MaceRecord record) {
        return onlineHolder(record) != null;
    }

    public Player onlineHolder(MaceRecord record) {
        if (record == null || record.holderUuid == null) return null;
        try {
            return Bukkit.getPlayer(UUID.fromString(record.holderUuid));
        } catch (Exception exception) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Offline inactivity expiry
    // ------------------------------------------------------------------

    public void runInactivityExpiry() {
        ActiveMacesConfig cfg = plugin.config().get();
        int hours = cfg.death.inactivityExpiryHours;
        if (hours <= 0) return;
        long now = System.currentTimeMillis();
        long threshold = hours * 3600_000L;
        List<MaceRecord> expired = new ArrayList<>();
        for (MaceRecord record : tracker.activeRecords()) {
            if (record.holderUuid == null) continue;
            Player holder = onlineHolder(record);
            if (holder != null) {
                tracker.touchLastSeen(holder);
                continue;
            }
            if (record.expiryDropPending) continue;
            if (now - record.lastSeenAt >= threshold) expired.add(record);
        }
        for (MaceRecord record : expired) {
            String holderName = record.holderName;
            if (cfg.death.inactivityAction == dev.activemaces.config.ConfigEnums.InactivityAction.REVOKE_AND_FREE_SLOT) {
                revokeMace(record, MaceState.EXPIRED, "inactivity_" + hours + "h", "SYSTEM", false, false);
            } else {
                expireByDropping(record);
            }
            NotificationService notifications = plugin.notifications();
            if (notifications != null) {
                Map<String, String> placeholders = new LinkedHashMap<>();
                placeholders.put("serial", Integer.toString(record.serialNumber));
                placeholders.put("uuid", record.shortUuid());
                placeholders.put("player", holderName == null ? "unknown" : holderName);
                placeholders.put("action", cfg.death.inactivityAction.label);
                placeholders.put("hours", Integer.toString(hours));
                placeholders.put("summary", "Mace #" + record.serialNumber + " expired after " + hours + "h of inactivity (" + holderName + ").");
                notifications.dispatch(NotificationEvent.EXPIRED, placeholders, null);
            }
        }
    }

    /** Drops the expired mace at the holder's last location without ever touching offline .dat files. */
    private void expireByDropping(MaceRecord record) {
        Player holder = onlineHolder(record);
        if (holder != null) {
            // Online holder: pull the real item out and drop it.
            ItemStack extracted = tracker.extractMace(record);
            Location target = MaceTracker.locationOf(record);
            if (target == null || target.getWorld() == null) target = holder.getLocation();
            if (extracted != null) {
                target.getWorld().dropItemNaturally(target, extracted);
            } else {
                holder.getWorld().dropItemNaturally(holder.getLocation(), tracker.createMaceItem(record));
            }
            database.addAudit("INACTIVITY_EXPIRED", "SYSTEM", record.maceUuid,
                    "Serial #" + record.serialNumber + " dropped at last location (online holder " + holder.getName() + ")");
            return;
        }

        // Offline holder: drop a same-UUID copy at the last location. The stale copy inside the
        // offline inventory is lazily removed as a duplicate on the holder's next join — no .dat edits.
        Location last = MaceTracker.locationOf(record);
        if (last == null || last.getWorld() == null) {
            record.expiryDropPending = true;
            database.saveMace(record);
            database.addAudit("INACTIVITY_EXPIRY_PENDING", "SYSTEM", record.maceUuid,
                    "Last location world is unavailable; drop deferred until holder joins");
            return;
        }
        World world = last.getWorld();
        if (!world.isChunkLoaded(last.getBlockX() >> 4, last.getBlockZ() >> 4)) {
            world.getChunkAt(last);
        }
        ItemStack copy = tracker.createMaceItem(record);
        record.holderUuid = null;
        record.holderName = null;
        record.locationType = LocationType.DROPPED;
        record.expiryDropPending = false;
        record.lastSeenAt = System.currentTimeMillis();
        database.saveMace(record);
        world.dropItemNaturally(last, copy);
        database.addAudit("INACTIVITY_EXPIRED", "SYSTEM", record.maceUuid,
                "Serial #" + record.serialNumber + " dropped at last location (offline holder; stale copy will be lazily swept on join)");
    }

    /** Resolves a deferred drop (only set when the last world was unavailable) once the holder is online. */
    public void processPendingExpiries(Player player) {
        if (player == null) return;
        String uuid = player.getUniqueId().toString();
        for (MaceRecord record : new ArrayList<>(tracker.activeRecords())) {
            if (!record.expiryDropPending || !uuid.equals(record.holderUuid)) continue;
            record.expiryDropPending = false;
            ItemStack extracted = tracker.extractMace(record);
            Location target = MaceTracker.locationOf(record);
            if (target == null || target.getWorld() == null) target = player.getLocation();
            if (extracted != null) {
                target.getWorld().dropItemNaturally(target, extracted);
            }
            database.saveMace(record);
            database.addAudit("INACTIVITY_EXPIRED", "SYSTEM", record.maceUuid,
                    "Deferred expiry drop resolved for " + player.getName());
        }
    }

    // ------------------------------------------------------------------
    // Ownership transfer and anvil combination helpers
    // ------------------------------------------------------------------

    public String changeOwner(MaceRecord record, Player target, Player actor) {
        if (record == null || !record.isActive()) return "That mace is no longer active.";
        if (target == null) return "Target player must be online.";
        if (target.getUniqueId().toString().equals(record.holderUuid)) return "That player already owns this mace.";
        ItemStack extracted = tracker.extractMace(record);
        if (extracted == null) {
            return "The mace is not in any loaded location (offline holder or unloaded container), so it cannot be moved safely.";
        }
        String previousName = record.holderName;
        if (record.pendingStrip) {
            extracted.removeEnchantments();
            record.claims.clear();
            record.pendingStrip = false;
        }
        record.holderUuid = target.getUniqueId().toString();
        record.holderName = target.getName();
        record.locationType = LocationType.PLAYER_INV;
        record.lastWorld = target.getWorld().getName();
        record.lastX = target.getLocation().getX();
        record.lastY = target.getLocation().getY();
        record.lastZ = target.getLocation().getZ();
        record.lastSeenAt = System.currentTimeMillis();
        tracker.applyAesthetics(extracted, record);
        database.saveMace(record);
        Map<Integer, ItemStack> leftover = target.getInventory().addItem(extracted);
        for (ItemStack rest : leftover.values()) target.getWorld().dropItemNaturally(target.getLocation(), rest);
        if (leftover.isEmpty()) tracker.scanPlayer(target, false);
        database.addAudit("OWNERSHIP_CHANGED", actor == null ? "SYSTEM" : actor.getName(), record.maceUuid,
                "Serial #" + record.serialNumber + " transferred from " + (previousName == null ? "unheld" : previousName) + " to " + target.getName());
        if (plugin.effectsBounty() != null) plugin.effectsBounty().onOwnershipTransfer(record, previousName, target, "admin transfer");
        scheduleAscensionCheck();
        return null;
    }

    /**
     * Called from anvil/grindstone click handling when two tracked maces are combined and the second
     * is consumed as the sacrifice. Frees the sacrificed mace's slot and claims immediately.
     */
    public void handleCombinedInputs(Player player, Inventory topInventory) {
        if (player == null || topInventory == null || topInventory.getSize() < 2) return;
        ItemStack first = topInventory.getItem(0);
        ItemStack second = topInventory.getItem(1);
        MaceRecord firstRecord = tracker.recordForStack(first);
        MaceRecord secondRecord = tracker.recordForStack(second);
        if (firstRecord == null || secondRecord == null) return;
        if (!firstRecord.isActive() || !secondRecord.isActive()) return;
        if (firstRecord.maceUuid.equals(secondRecord.maceUuid)) return;
        markConsumedInCombination(secondRecord, player);
    }
}
