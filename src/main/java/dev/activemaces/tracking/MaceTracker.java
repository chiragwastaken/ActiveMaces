package dev.activemaces.tracking;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.data.DatabaseManager;
import dev.activemaces.data.LocationType;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.data.MaceTier;
import dev.activemaces.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.block.Container;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns mace identity (PDC), the live record cache, lazy revocation, duplicate detection and
 * dropped-mace bookkeeping. It never edits offline player .dat files.
 */
public final class MaceTracker {

    public enum StackStatus {
        NONE, OK, REMOVED_REVOKED, REMOVED_DUPLICATE, REMOVED_POLICY, IGNORED
    }

    private static final EquipmentSlot[] STAND_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND
    };

    private final ActiveMacesPlugin plugin;
    private final DatabaseManager database;
    private final NamespacedKey keyUuid;
    private final NamespacedKey keySerial;
    private final NamespacedKey keyKills;
    private final NamespacedKey keyBestSmash;
    private final NamespacedKey keyForger;
    private final NamespacedKey keyTracker;
    private final NamespacedKey keyDropTime;

    private final Map<String, MaceRecord> records = new ConcurrentHashMap<>();
    private final Map<String, MacePresence> presences = new ConcurrentHashMap<>();
    private final Map<UUID, Map<UUID, Long>> pickupBlockedUntil = new ConcurrentHashMap<>();
    private BukkitTask droppedScannerTask;

    public MaceTracker(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.database = plugin.database();
        this.keyUuid = new NamespacedKey(plugin, "mace_uuid");
        this.keySerial = new NamespacedKey(plugin, "serial");
        this.keyKills = new NamespacedKey(plugin, "kills");
        this.keyBestSmash = new NamespacedKey(plugin, "best_smash");
        this.keyForger = new NamespacedKey(plugin, "forger");
        this.keyTracker = new NamespacedKey(plugin, "tracker_compass");
        this.keyDropTime = new NamespacedKey(plugin, "dropped_at");
    }

    // ------------------------------------------------------------------
    // Keys and basic accessors
    // ------------------------------------------------------------------

    public NamespacedKey uuidKey() {
        return keyUuid;
    }

    public NamespacedKey serialKey() {
        return keySerial;
    }

    public NamespacedKey trackerCompassKey() {
        return keyTracker;
    }

    public NamespacedKey killsKey() {
        return keyKills;
    }

    public NamespacedKey bestSmashKey() {
        return keyBestSmash;
    }

    public NamespacedKey forgerKey() {
        return keyForger;
    }

    public NamespacedKey dropTimeKey() {
        return keyDropTime;
    }

    public boolean isMace(ItemStack stack) {
        return stack != null && stack.getType() == Material.MACE && stack.getAmount() > 0;
    }

    public String trackedUuid(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(keyUuid, PersistentDataType.STRING);
    }

    public boolean isTrackedMace(ItemStack stack) {
        return isMace(stack) && trackedUuid(stack) != null;
    }

    public MaceRecord record(String maceUuid) {
        return maceUuid == null ? null : records.get(maceUuid);
    }

    public MaceRecord recordForStack(ItemStack stack) {
        return record(trackedUuid(stack));
    }

    public boolean isActiveTrackedMace(ItemStack stack) {
        MaceRecord record = recordForStack(stack);
        return isMace(stack) && record != null && record.isActive();
    }

    public boolean isTrackerCompass(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        Byte value = meta.getPersistentDataContainer().get(keyTracker, PersistentDataType.BYTE);
        return value != null && value == 1;
    }

    public List<MaceRecord> allRecords() {
        List<MaceRecord> list = new ArrayList<>(records.values());
        list.sort(Comparator.comparingInt(record -> record.serialNumber));
        return list;
    }

    public List<MaceRecord> activeRecords() {
        List<MaceRecord> list = new ArrayList<>();
        for (MaceRecord record : records.values()) {
            if (record.isActive()) list.add(record);
        }
        list.sort(Comparator.comparingInt(record -> record.serialNumber));
        return list;
    }

    public int activeCount() {
        int count = 0;
        for (MaceRecord record : records.values()) if (record.isActive()) count++;
        return count;
    }

    public CollectionView presenceView() {
        return new CollectionView();
    }

    public MacePresence presenceOf(String maceUuid) {
        return presences.get(maceUuid);
    }

    public void putRecord(MaceRecord record) {
        records.put(record.maceUuid, record);
    }

    public void removePresence(String maceUuid) {
        if (maceUuid != null) presences.remove(maceUuid);
    }

    // ------------------------------------------------------------------
    // Initialization and persistence
    // ------------------------------------------------------------------

    public void initialize() {
        records.clear();
        for (MaceRecord record : database.loadAllMaces()) {
            records.put(record.maceUuid, record);
        }
        rebuildOfflinePresences();
        if (droppedScannerTask != null) droppedScannerTask.cancel();
        droppedScannerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::scanDroppedItems, 20L, 20L);
    }

    private void rebuildOfflinePresences() {
        presences.clear();
        for (MaceRecord record : records.values()) {
            if (!record.isActive()) continue;
            if (record.locationType == LocationType.OFFLINE || record.locationType == LocationType.PLAYER_INV
                    || record.locationType == LocationType.ENDER_CHEST) {
                presences.put(record.maceUuid, MacePresence.offline(record));
            } else if (record.locationType == LocationType.CONTAINER) {
                presences.put(record.maceUuid, MacePresence.persistedContainer(record));
            }
            // DROPPED records are re-bound to their Item entity by scanChunk / fullRescan.
        }
    }

    public void shutdown() {
        if (droppedScannerTask != null) {
            droppedScannerTask.cancel();
            droppedScannerTask = null;
        }
        cleanupGlowTeams();
    }

    /** Full rescan of online players, dropped items, item frames and armor stands. */
    public void fullRescan() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            scanPlayer(player, false);
        }
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                scanChunk(chunk);
            }
        }
    }

    // ------------------------------------------------------------------
    // Item creation, PDC and aesthetics
    // ------------------------------------------------------------------

    public ItemStack createMaceItem(MaceRecord record) {
        ItemStack stack = new ItemStack(Material.MACE);
        ActiveMacesConfig cfg = plugin.config().get();
        for (MaceEnchant enchant : record.claims) {
            Enchantment bukkit = enchant.bukkit();
            if (bukkit == null) continue;
            int defaultLevel = switch (enchant) {
                case DENSITY -> 3;
                case BREACH -> 2;
                default -> 1;
            };
            int cap = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
            int level = Math.max(1, cap <= 0 ? 1 : Math.min(defaultLevel, cap));
            stack.addUnsafeEnchantment(bukkit, level);
        }
        applyAesthetics(stack, record);
        return stack;
    }

    public void tagItem(ItemStack stack, MaceRecord record) {
        if (stack == null || stack.getType().isAir()) return;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keyUuid, PersistentDataType.STRING, record.maceUuid);
        pdc.set(keySerial, PersistentDataType.INTEGER, record.serialNumber);
        pdc.set(keyKills, PersistentDataType.INTEGER, record.kills);
        pdc.set(keyBestSmash, PersistentDataType.DOUBLE, record.maxSmashDamage);
        pdc.set(keyForger, PersistentDataType.STRING, record.forgerName == null ? "Unknown" : record.forgerName);
        meta.setUnbreakable(plugin.config().get().balance.indestructibleMaces);
        stack.setItemMeta(meta);
    }

    public void clearMaceIdentity(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(keyUuid);
        pdc.remove(keySerial);
        pdc.remove(keyKills);
        pdc.remove(keyBestSmash);
        pdc.remove(keyForger);
        stack.setItemMeta(meta);
    }

    private static final Map<Integer, String> ROMAN = Map.ofEntries(
            Map.entry(1, "I"), Map.entry(2, "II"), Map.entry(3, "III"), Map.entry(4, "IV"),
            Map.entry(5, "V"), Map.entry(6, "VI"), Map.entry(7, "VII"), Map.entry(8, "VIII"),
            Map.entry(9, "IX"), Map.entry(10, "X")
    );

    public static String roman(int level) {
        return ROMAN.getOrDefault(level, Integer.toString(level));
    }

    public Map<String, String> aestheticPlaceholders(MaceRecord record) {
        ActiveMacesConfig cfg = plugin.config().get();
        MaceTier tier = record.tier();
        String tierName = switch (tier) {
            case PLAIN -> "Plain";
            case DENSITY -> "Density";
            case BREACH -> "Breach";
            case WIND_BURST -> "Wind Burst";
        };
        String badge = switch (tier) {
            case PLAIN -> cfg.notifications.plainBadge;
            case DENSITY -> cfg.notifications.densityBadge;
            case BREACH -> cfg.notifications.breachBadge;
            case WIND_BURST -> cfg.notifications.windBurstBadge;
        };
        String holder = record.holderName;
        if (holder == null || holder.isBlank()) {
            holder = record.locationType == LocationType.DROPPED ? "Dropped" : "Unclaimed";
        }
        Map<String, String> map = new LinkedHashMap<>();
        map.put("serial", Integer.toString(record.serialNumber));
        map.put("serial_number", Integer.toString(record.serialNumber));
        map.put("uuid_short", record.shortUuid());
        map.put("tier", tierName);
        map.put("tier_badge", badge);
        map.put("tier_key", tier.key());
        map.put("forger", Text.safe(record.forgerName == null ? "Unknown" : record.forgerName));
        map.put("holder", Text.safe(holder));
        map.put("kills", Integer.toString(record.kills));
        map.put("kill_streak", Integer.toString(record.killStreak));
        map.put("best_smash", Text.number(record.maxSmashDamage));
        map.put("enchants", Text.safe(formatClaims(record)));
        map.put("state", record.state.name());
        return map;
    }

    public static String formatClaims(MaceRecord record) {
        if (record.claims.isEmpty()) return "None";
        StringBuilder builder = new StringBuilder();
        for (MaceEnchant enchant : record.claims) {
            if (builder.length() > 0) builder.append(", ");
            builder.append(enchant.display());
        }
        return builder.toString();
    }

    /** Applies display name, live stat lore, custom model data, unbreakable flag and PDC stats. */
    public void applyAesthetics(ItemStack stack, MaceRecord record) {
        if (stack == null || stack.getType().isAir()) return;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return;
        ActiveMacesConfig cfg = plugin.config().get();
        Map<String, String> placeholders = aestheticPlaceholders(record);

        String nameTemplate = cfg.notifications.itemNameTemplate;
        if (nameTemplate != null && !nameTemplate.isBlank()) {
            Component name = Text.parse(Text.apply(nameTemplate, placeholders));
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        } else {
            meta.displayName(null);
        }

        if (cfg.notifications.showStatLore && !cfg.notifications.statLore.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String line : cfg.notifications.statLore) {
                lore.add(Text.parse(Text.apply(line, placeholders)).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lore);
        } else {
            meta.lore(null);
        }

        int modelData = switch (record.tier()) {
            case PLAIN -> cfg.notifications.plainCustomModelData;
            case DENSITY -> cfg.notifications.densityCustomModelData;
            case BREACH -> cfg.notifications.breachCustomModelData;
            case WIND_BURST -> cfg.notifications.windBurstCustomModelData;
        };
        meta.setCustomModelData(modelData > 0 ? modelData : null);
        meta.setUnbreakable(cfg.balance.indestructibleMaces);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(keyUuid, PersistentDataType.STRING, record.maceUuid);
        pdc.set(keySerial, PersistentDataType.INTEGER, record.serialNumber);
        pdc.set(keyKills, PersistentDataType.INTEGER, record.kills);
        pdc.set(keyBestSmash, PersistentDataType.DOUBLE, record.maxSmashDamage);
        pdc.set(keyForger, PersistentDataType.STRING, record.forgerName == null ? "Unknown" : record.forgerName);
        stack.setItemMeta(meta);
    }

    public void refreshOnlineItems() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshInventory(player.getInventory(), player);
            refreshInventory(player.getEnderChest(), null);
        }
    }

    public void refreshOnlineItemsLater() {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(plugin, this::refreshOnlineItems, 1L);
    }

    /** Re-scans every online player's inventory/ender chest after config or preset changes. */
    public void rescanOnlinePlayersLater() {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) scanPlayer(player, false);
        }, 1L);
    }

    private void refreshInventory(Inventory inventory, Player owner) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!isMace(stack)) continue;
            MaceRecord record = recordForStack(stack);
            if (record == null) continue;
            if (owner != null && record.holderUuid != null && !record.holderUuid.equals(owner.getUniqueId().toString())) {
                continue;
            }
            ItemStack updated = stack.clone();
            applyAesthetics(updated, record);
            if (!updated.equals(stack)) {
                inventory.setItem(slot, updated);
            }
        }
    }

    // ------------------------------------------------------------------
    // Stack context
    // ------------------------------------------------------------------

    public static final class StackContext {
        public final Player player;
        public final LocationType locationType;
        public final Inventory inventory;
        public final int slot;
        public final String fingerprint;
        public final Location location;
        public final UUID entityUuid;

        private StackContext(Player player, LocationType locationType, Inventory inventory, int slot,
                             String fingerprint, Location location, UUID entityUuid) {
            this.player = player;
            this.locationType = locationType;
            this.inventory = inventory;
            this.slot = slot;
            this.fingerprint = fingerprint;
            this.location = location;
            this.entityUuid = entityUuid;
        }

        public static StackContext playerInventory(Player player, int slot) {
            return new StackContext(player, LocationType.PLAYER_INV, player.getInventory(), slot,
                    "inv:" + player.getUniqueId() + ":" + slot, player.getLocation(), null);
        }

        public static StackContext playerCursor(Player player) {
            return new StackContext(player, LocationType.PLAYER_INV, player.getInventory(), -1,
                    "car:" + player.getUniqueId(), player.getLocation(), null);
        }

        public static StackContext enderChest(Player player, int slot) {
            return new StackContext(player, LocationType.ENDER_CHEST, player.getEnderChest(), slot,
                    "ec:" + player.getUniqueId() + ":" + slot, player.getLocation(), null);
        }

        public static StackContext container(Player actor, Inventory inventory, int slot, Location location) {
            String key = canonicalContainerKey(inventory);
            return new StackContext(actor, LocationType.CONTAINER, inventory, slot,
                    "cont:" + key + ":" + slot, location, null);
        }

        public static StackContext dropped(Item item) {
            return new StackContext(null, LocationType.DROPPED, null, -1,
                    "item:" + item.getUniqueId(), item.getLocation(), item.getUniqueId());
        }

        public static StackContext entitySlot(Entity entity, int slot, String prefix, String suffix) {
            return new StackContext(null, LocationType.CONTAINER, null, slot,
                    prefix + ":" + entity.getUniqueId() + (suffix == null ? "" : ":" + suffix),
                    entity.getLocation(), entity.getUniqueId());
        }

        private static String canonicalContainerKey(Inventory inventory) {
            if (inventory == null) return "null";
            InventoryHolder holder = inventory.getHolder();
            Location location = null;
            if (holder instanceof org.bukkit.block.DoubleChest doubleChest) {
                location = doubleChest.getLocation();
                if (location != null) return "double:" + location.getWorld().getName() + ":" + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
            } else if (holder instanceof BlockInventoryHolder blockHolder) {
                location = blockHolder.getBlock().getLocation();
                if (location != null) return "block:" + location.getWorld().getName() + ":" + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
            } else if (holder instanceof Entity entity) {
                return "entity:" + entity.getUniqueId();
            }
            location = inventory.getLocation();
            if (location != null && location.getWorld() != null) {
                return "loc:" + location.getWorld().getName() + ":" + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ();
            }
            return "id:" + System.identityHashCode(inventory);
        }
    }

    public static final class MacePresence {
        public final String maceUuid;
        public final String fingerprint;
        public final String holderUuid;
        public final LocationType type;
        public final Location location;
        public final WeakReference<Inventory> inventoryRef;
        public final int slot;
        public final UUID entityUuid;
        public final long updatedAt;

        public MacePresence(String maceUuid, String fingerprint, String holderUuid, LocationType type, Location location,
                            Inventory inventory, int slot, UUID entityUuid) {
            this.maceUuid = maceUuid;
            this.fingerprint = fingerprint;
            this.holderUuid = holderUuid;
            this.type = type;
            this.location = location == null ? null : location.clone();
            this.inventoryRef = inventory == null ? null : new WeakReference<>(inventory);
            this.slot = slot;
            this.entityUuid = entityUuid;
            this.updatedAt = System.currentTimeMillis();
        }

        public static MacePresence offline(MaceRecord record) {
            return new MacePresence(record.maceUuid, "db:" + record.maceUuid, record.holderUuid, LocationType.OFFLINE,
                    null, null, -1, null);
        }

        public static MacePresence persistedContainer(MaceRecord record) {
            return new MacePresence(record.maceUuid, "db:" + record.maceUuid, record.holderUuid, LocationType.CONTAINER,
                    locationOf(record), null, -1, null);
        }
    }

    public final class CollectionView {
        public List<MacePresence> snapshot() {
            List<MacePresence> list = new ArrayList<>(presences.values());
            list.sort(Comparator.comparing(presence -> presence.maceUuid));
            return list;
        }

        public Map<String, MacePresence> asMap() {
            return Collections.unmodifiableMap(new LinkedHashMap<>(presences));
        }
    }

    // ------------------------------------------------------------------
    // Core processing
    // ------------------------------------------------------------------

    /**
     * Validates, reconciles and registers a mace stack at a live context.
     * The caller must remove the stack from its slot/entity when the result is one of the REMOVED_* states.
     */
    public StackStatus handleStack(ItemStack stack, StackContext context) {
        if (!isMace(stack)) return StackStatus.NONE;
        ActiveMacesConfig cfg = plugin.config().get();
        String uuid = trackedUuid(stack);
        MaceRecord record = uuid == null ? null : records.get(uuid);

        if (record == null) {
            if (uuid != null) clearMaceIdentity(stack);
            if (plugin.scarcity() == null) return StackStatus.IGNORED;
            return plugin.scarcity().handleUntrackedMace(stack, context);
        }

        if (!record.isActive()) {
            onRevokedSweep(record, context);
            return StackStatus.REMOVED_REVOKED;
        }

        if (context.locationType == LocationType.DROPPED || context.locationType == LocationType.CONTAINER) {
            if (record.expiryDropPending) {
                // Pending expiry drops are resolved as soon as the original holder is scanned.
                if (context.player == null) {
                    // Leave the item where it is until the holder returns.
                }
            }
        }

        // Enchantment reconciliation (covers anvils, enchanting tables, loot, villagers and creative items).
        boolean changed = reconcileEnchants(stack, record, context.player);

        // Duplicate UUID detection against the live presence map.
        MacePresence existing = presences.get(record.maceUuid);
        if (existing != null && !existing.fingerprint.equals(context.fingerprint)) {
            boolean sameOfflineHolder = isSameOfflineHolder(existing, context);
            if (!sameOfflineHolder && isPresenceAlive(existing)) {
                if (cfg.death.duplicateDetection) {
                    onDuplicateDetected(record, existing, context);
                    return StackStatus.REMOVED_DUPLICATE;
                }
            }
        }

        String previousHolder = record.holderUuid;
        String previousHolderName = record.holderName;
        LocationType previousLocation = record.locationType;

        Location effectiveLocation = context.location;
        if ((effectiveLocation == null || effectiveLocation.getWorld() == null) && context.player != null) {
            effectiveLocation = context.player.getLocation();
        }
        if ((effectiveLocation == null || effectiveLocation.getWorld() == null) && context.inventory != null) {
            effectiveLocation = context.inventory.getLocation();
        }
        if (effectiveLocation != null && effectiveLocation.getWorld() != null) {
            record.lastWorld = effectiveLocation.getWorld().getName();
            record.lastX = effectiveLocation.getX();
            record.lastY = effectiveLocation.getY();
            record.lastZ = effectiveLocation.getZ();
        }

        String newHolderUuid = record.holderUuid;
        String newHolderName = record.holderName;
        boolean transfer = false;
        switch (context.locationType) {
            case PLAYER_INV -> {
                if (context.player != null) {
                    newHolderUuid = context.player.getUniqueId().toString();
                    newHolderName = context.player.getName();
                    boolean fromWorldOrOther = previousLocation == LocationType.DROPPED
                            || (previousLocation != LocationType.PLAYER_INV && previousLocation != LocationType.ENDER_CHEST
                            && !Objects.equals(previousHolder, newHolderUuid));
                    if (fromWorldOrOther) transfer = true;
                    record.holderUuid = newHolderUuid;
                    record.holderName = newHolderName;
                    record.locationType = LocationType.PLAYER_INV;
                    record.expiryDropPending = false;
                }
            }
            case ENDER_CHEST -> {
                if (context.player != null) {
                    newHolderUuid = context.player.getUniqueId().toString();
                    newHolderName = context.player.getName();
                    record.holderUuid = newHolderUuid;
                    record.holderName = newHolderName;
                    record.locationType = LocationType.ENDER_CHEST;
                }
            }
            case CONTAINER -> {
                record.locationType = LocationType.CONTAINER;
                if (previousLocation == LocationType.DROPPED && context.player == null) {
                    record.holderUuid = null;
                    record.holderName = null;
                }
            }
            case DROPPED -> {
                record.locationType = LocationType.DROPPED;
                record.holderUuid = null;
                record.holderName = null;
                record.killStreak = 0;
            }
            case OFFLINE -> {
                // Only placeholders use OFFLINE; never produced by a scan.
            }
        }
        record.lastSeenAt = System.currentTimeMillis();

        MacePresence presence = new MacePresence(record.maceUuid, context.fingerprint, record.holderUuid,
                context.locationType, effectiveLocation, context.inventory, context.slot, context.entityUuid);
        presences.put(record.maceUuid, presence);
        database.saveMace(record);

        if (transfer && plugin.effectsBounty() != null) {
            plugin.effectsBounty().onOwnershipTransfer(record, previousHolderName, context.player, "pickup");
        }

        if (changed || needsMetadataRefresh(stack, record)) {
            applyAesthetics(stack, record);
        }
        return StackStatus.OK;
    }

    /** Registers a freshly created record (from crafting, minting or an untracked mace policy). */
    public void assignNewMace(MaceRecord record, ItemStack stack, StackContext context) {
        records.put(record.maceUuid, record);
        Location effectiveLocation = context.location;
        if ((effectiveLocation == null || effectiveLocation.getWorld() == null) && context.player != null) {
            effectiveLocation = context.player.getLocation();
        }
        if ((effectiveLocation == null || effectiveLocation.getWorld() == null) && context.inventory != null) {
            effectiveLocation = context.inventory.getLocation();
        }
        if (effectiveLocation != null && effectiveLocation.getWorld() != null) {
            record.lastWorld = effectiveLocation.getWorld().getName();
            record.lastX = effectiveLocation.getX();
            record.lastY = effectiveLocation.getY();
            record.lastZ = effectiveLocation.getZ();
        }
        if (context.locationType == LocationType.PLAYER_INV && context.player != null) {
            record.holderUuid = context.player.getUniqueId().toString();
            record.holderName = context.player.getName();
            record.locationType = LocationType.PLAYER_INV;
        } else if (context.locationType == LocationType.ENDER_CHEST && context.player != null) {
            record.holderUuid = context.player.getUniqueId().toString();
            record.holderName = context.player.getName();
            record.locationType = LocationType.ENDER_CHEST;
        } else if (context.locationType == LocationType.DROPPED) {
            record.holderUuid = null;
            record.holderName = null;
            record.locationType = LocationType.DROPPED;
        } else if (context.locationType == LocationType.CONTAINER) {
            record.locationType = LocationType.CONTAINER;
        }
        record.lastSeenAt = System.currentTimeMillis();
        applyAesthetics(stack, record);
        presences.put(record.maceUuid, new MacePresence(record.maceUuid, context.fingerprint, record.holderUuid,
                context.locationType, effectiveLocation, context.inventory, context.slot, context.entityUuid));
        database.saveMace(record);
    }

    private boolean isSameOfflineHolder(MacePresence existing, StackContext context) {
        if (existing.type != LocationType.OFFLINE) return false;
        if (context.player == null) return false;
        return context.player.getUniqueId().toString().equals(existing.holderUuid);
    }

    private boolean needsMetadataRefresh(ItemStack stack, MaceRecord record) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Integer kills = pdc.get(keyKills, PersistentDataType.INTEGER);
        Double best = pdc.get(keyBestSmash, PersistentDataType.DOUBLE);
        String forger = pdc.get(keyForger, PersistentDataType.STRING);
        return kills == null || kills != record.kills
                || best == null || Math.abs(best - record.maxSmashDamage) > 0.0001
                || !Objects.equals(forger, record.forgerName == null ? "Unknown" : record.forgerName)
                || meta.isUnbreakable() != plugin.config().get().balance.indestructibleMaces;
    }

    public boolean isPresenceAlive(MacePresence presence) {
        if (presence == null) return false;
        try {
            switch (presence.type) {
                case PLAYER_INV -> {
                    Player player = presence.holderUuid == null ? null : Bukkit.getPlayer(UUID.fromString(presence.holderUuid));
                    if (player == null || !player.isOnline()) return true; // Offline inventory is assumed intact.
                    if (presence.slot < 0) {
                        return presence.maceUuid.equals(trackedUuid(player.getItemOnCursor()));
                    }
                    return presence.maceUuid.equals(trackedUuid(player.getInventory().getItem(presence.slot)));
                }
                case ENDER_CHEST -> {
                    Player player = presence.holderUuid == null ? null : Bukkit.getPlayer(UUID.fromString(presence.holderUuid));
                    if (player == null || !player.isOnline()) return true;
                    return presence.maceUuid.equals(trackedUuid(player.getEnderChest().getItem(presence.slot)));
                }
                case OFFLINE -> {
                    return true;
                }
                case DROPPED -> {
                    if (presence.entityUuid == null) return false;
                    Entity entity = Bukkit.getEntity(presence.entityUuid);
                    return entity instanceof Item item && !item.isDead()
                            && presence.maceUuid.equals(trackedUuid(item.getItemStack()));
                }
                case CONTAINER -> {
                    if (presence.entityUuid != null) {
                        Entity entity = Bukkit.getEntity(presence.entityUuid);
                        if (entity == null || entity.isDead()) return false;
                        return presence.maceUuid.equals(trackedUuid(entitySlotStack(entity, presence.slot)));
                    }
                    if (presence.inventoryRef == null) return false;
                    Inventory inventory = presence.inventoryRef.get();
                    if (inventory == null) return false;
                    return presence.maceUuid.equals(trackedUuid(inventory.getItem(presence.slot)));
                }
            }
        } catch (Exception exception) {
            return false;
        }
        return false;
    }

    private static ItemStack entitySlotStack(Entity entity, int slot) {
        if (entity instanceof ItemFrame frame) return frame.getItem();
        if (entity instanceof ArmorStand stand) {
            if (slot < 0 || slot >= STAND_SLOTS.length) return null;
            EntityEquipment equipment = stand.getEquipment();
            return equipment == null ? null : equipment.getItem(STAND_SLOTS[slot]);
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Enchantment claims and reconciliation
    // ------------------------------------------------------------------

    private boolean reconcileEnchants(ItemStack stack, MaceRecord record, Player actor) {
        ActiveMacesConfig cfg = plugin.config().get();
        boolean changed = false;

        if (record.pendingStrip) {
            if (actor == null) return false; // Applied lazily when the holder is online.
            stack.removeEnchantments();
            record.claims.clear();
            record.pendingStrip = false;
            record.lastSeenAt = System.currentTimeMillis();
            database.saveMace(record);
            applyAesthetics(stack, record);
            database.addAudit("ENCHANTS_STRIPPED", actor.getName(), record.maceUuid, "Lazy strip applied on holder join");
            actor.sendActionBar(Text.parse(cfg.prefix + "<yellow>Enchantments stripped from Mace #" + record.serialNumber + ".</yellow>"));
            if (plugin.scarcity() != null) plugin.scarcity().scheduleAscensionCheck();
            return true;
        }

        EnumMap<MaceEnchant, Integer> actual = new EnumMap<>(MaceEnchant.class);
        for (MaceEnchant enchant : MaceEnchant.values()) {
            var bukkit = enchant.bukkit();
            if (bukkit == null) continue;
            int level = stack.getEnchantmentLevel(bukkit);
            if (level > 0) actual.put(enchant, level);
        }

        boolean bypassActor = actor != null && plugin.scarcity() != null && plugin.scarcity().canBypass(actor);
        boolean claimsChanged = false;
        for (MaceEnchant enchant : MaceEnchant.values()) {
            if (!actual.containsKey(enchant)) continue;
            var bukkit = enchant.bukkit();
            if (bukkit == null) continue;
            int level = actual.get(enchant);
            int maxLevel = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());

            if (record.claims.contains(enchant)) {
                int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
                boolean banned = maxLevel <= 0 || quota == 0
                        || (enchant == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing)
                        || (enchant == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair);
                if (banned) {
                    stack.removeEnchantment(bukkit);
                    actual.remove(enchant);
                    record.claims.remove(enchant);
                    claimsChanged = true;
                    changed = true;
                    notifyBlocked(actor, "Mace #" + record.serialNumber + " is no longer allowed to carry " + enchant.display() + ".");
                } else if (level > maxLevel) {
                    stack.addUnsafeEnchantment(bukkit, maxLevel);
                    actual.put(enchant, maxLevel);
                    changed = true;
                    notifyBlocked(actor, enchant.display() + " was capped at level " + maxLevel + " on Mace #" + record.serialNumber + ".");
                }
                continue;
            }

            if (canClaim(enchant, level, record, actual, cfg, bypassActor)) {
                record.claims.add(enchant);
                claimsChanged = true;
                changed = true;
                if (plugin.scarcity() != null) {
                    plugin.scarcity().onEnchantClaimed(record, actor, enchant, level);
                }
            } else {
                stack.removeEnchantment(bukkit);
                actual.remove(enchant);
                changed = true;
                notifyBlocked(actor, enchant.display() + " is locked or not allowed on Mace #" + record.serialNumber + ".");
            }
        }

        if (claimsChanged) {
            record.lastSeenAt = System.currentTimeMillis();
            database.saveMace(record);
            if (plugin.scarcity() != null) plugin.scarcity().scheduleAscensionCheck();
        }
        if (changed) {
            applyAesthetics(stack, record);
        }
        return changed;
    }

    /** Shared quota / cap / exclusivity validation used by enchanting, anvils and lazy reconciliation. */
    public boolean canClaim(MaceEnchant enchant, int level, MaceRecord record, Map<MaceEnchant, Integer> actualLevels, ActiveMacesConfig cfg) {
        return canClaim(enchant, level, record, actualLevels, cfg, false);
    }

    public boolean canClaim(MaceEnchant enchant, int level, MaceRecord record, Map<MaceEnchant, Integer> actualLevels,
                            ActiveMacesConfig cfg, boolean bypassQuota) {
        if (!cfg.enchanting.allowEnchanting) return false;
        int maxLevel = cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel());
        if (maxLevel <= 0 || level <= 0 || level > maxLevel) return false;
        if (enchant == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing) return false;
        if (enchant == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair) return false;
        if (enchant == MaceEnchant.WIND_BURST && !cfg.enchanting.allowWindBurstWithDamageEnchants) {
            if (record.claims.contains(MaceEnchant.DENSITY) || record.claims.contains(MaceEnchant.BREACH)) return false;
            if (actualLevels != null && (actualLevels.containsKey(MaceEnchant.DENSITY) || actualLevels.containsKey(MaceEnchant.BREACH))) return false;
        }
        if (enchant.isDamageEnchant() && !cfg.enchanting.allowWindBurstWithDamageEnchants) {
            if (record.claims.contains(MaceEnchant.WIND_BURST)) return false;
            if (actualLevels != null && actualLevels.containsKey(MaceEnchant.WIND_BURST)) return false;
        }
        if (!bypassQuota) {
            int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
            if (quota == 0) return false;
            if (quota > 0) {
                int claimed = plugin.scarcity() == null ? 0 : plugin.scarcity().claimedCount(enchant);
                if (claimed >= quota) return false;
            }
        }
        return true;
    }

    private void notifyBlocked(Player actor, String message) {
        if (actor == null) return;
        actor.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>" + Text.safe(message) + "</red>"));
        actor.playSound(actor.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.7f, 0.6f);
    }

    // ------------------------------------------------------------------
    // Scanning players and containers
    // ------------------------------------------------------------------

    public void scanPlayer(Player player, boolean announce) {
        if (player == null || !player.isOnline()) return;
        Set<String> seen = new HashSet<>();
        Set<String> duplicateUuids = new HashSet<>();

        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!isMace(stack)) continue;
            StackContext context = StackContext.playerInventory(player, slot);
            StackStatus status = handleStack(stack, context);
            if (status == StackStatus.OK) {
                seen.add(trackedUuid(inventory.getItem(slot)));
                String uuid = trackedUuid(stack);
                if (uuid != null) seen.add(uuid);
            } else if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
                if (status == StackStatus.REMOVED_DUPLICATE) {
                    String duplicateUuid = trackedUuid(stack);
                    if (duplicateUuid != null) duplicateUuids.add(duplicateUuid);
                }
                inventory.setItem(slot, null);
            }
        }

        Inventory ender = player.getEnderChest();
        for (int slot = 0; slot < ender.getSize(); slot++) {
            ItemStack stack = ender.getItem(slot);
            if (!isMace(stack)) continue;
            StackContext context = StackContext.enderChest(player, slot);
            StackStatus status = handleStack(stack, context);
            if (status == StackStatus.OK) {
                String uuid = trackedUuid(stack);
                if (uuid != null) seen.add(uuid);
            } else if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
                if (status == StackStatus.REMOVED_DUPLICATE) {
                    String duplicateUuid = trackedUuid(stack);
                    if (duplicateUuid != null) duplicateUuids.add(duplicateUuid);
                }
                ender.setItem(slot, null);
            }
        }

        // Scan the carried cursor item too (clicking outside a chest drops cursor items and logs can carry them).
        ItemStack cursor = player.getItemOnCursor();
        if (isMace(cursor)) {
            StackContext context = StackContext.playerCursor(player);
            StackStatus status = handleStack(cursor, context);
            if (status == StackStatus.OK) {
                String uuid = trackedUuid(cursor);
                if (uuid != null) seen.add(uuid);
                player.setItemOnCursor(cursor);
            } else if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
                if (status == StackStatus.REMOVED_DUPLICATE) {
                    String duplicateUuid = trackedUuid(cursor);
                    if (duplicateUuid != null) duplicateUuids.add(duplicateUuid);
                }
                player.setItemOnCursor(null);
            }
        }

        // Drop stale live-slot presence entries for this player and unresolved offline placeholders.
        // Never remove the live presence of the primary copy when this scan removed a duplicate.
        String playerUuid = player.getUniqueId().toString();
        presences.entrySet().removeIf(entry -> {
            if (duplicateUuids.contains(entry.getKey())) return false;
            MacePresence presence = entry.getValue();
            if (!playerUuid.equals(presence.holderUuid)) return false;
            if (presence.type == LocationType.OFFLINE) {
                return !seen.contains(entry.getKey());
            }
            if (presence.type == LocationType.PLAYER_INV && presence.fingerprint.startsWith("inv:" + playerUuid + ":")) {
                return !seen.contains(entry.getKey());
            }
            if (presence.type == LocationType.PLAYER_INV && presence.fingerprint.equals("car:" + playerUuid)) {
                return !seen.contains(entry.getKey());
            }
            if (presence.type == LocationType.ENDER_CHEST && presence.fingerprint.startsWith("ec:" + playerUuid + ":")) {
                return !seen.contains(entry.getKey());
            }
            return false;
        });

        if (plugin.scarcity() != null) {
            plugin.scarcity().processPendingExpiries(player);
        }
    }

    public void scanOpenInventory(Player player, Inventory inventory) {
        if (player == null || inventory == null) return;
        InventoryHolder holder = inventory.getHolder();
        if (holder != null && holder.getClass().getName().startsWith("dev.activemaces.gui.")) return;

        if (inventory.getType() == org.bukkit.event.inventory.InventoryType.ENDER_CHEST) {
            scanPlayer(player, false);
            return;
        }
        if (holder instanceof Player target) {
            if (target.getUniqueId().equals(player.getUniqueId())) scanPlayer(player, false);
            return;
        }
        if (plugin.storage() == null || !plugin.storage().isStorageInventory(inventory)) {
            scanPlayer(player, false);
            return;
        }
        scanContainerInventory(player, inventory);
    }

    public void scanContainerInventory(Player actor, Inventory inventory) {
        if (inventory == null) return;
        Location location = inventory.getLocation();
        if (location == null && inventory.getHolder() instanceof Entity entity) location = entity.getLocation();
        if (location == null && actor != null) location = actor.getLocation();

        Set<String> seen = new HashSet<>();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!isMace(stack)) continue;
            StackContext context = StackContext.container(actor, inventory, slot, location);
            StackStatus status = handleStack(stack, context);
            if (status == StackStatus.OK) {
                String uuid = trackedUuid(stack);
                if (uuid != null) seen.add(uuid);
            } else if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
                inventory.setItem(slot, null);
            }
        }
        // Remove stale presences bound to this exact inventory if the mace was taken or moved.
        presences.entrySet().removeIf(entry -> {
            MacePresence presence = entry.getValue();
            if (presence.type != LocationType.CONTAINER || presence.inventoryRef == null || presence.entityUuid != null) return false;
            Inventory bound = presence.inventoryRef.get();
            return bound == inventory && !seen.contains(entry.getKey());
        });
    }

    public void scanChunk(Chunk chunk) {
        if (chunk == null) return;
        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Item item) {
                handleDroppedItemEntity(item);
            } else if (entity instanceof ItemFrame frame) {
                scanFrame(frame);
            } else if (entity instanceof ArmorStand stand) {
                scanArmorStand(stand);
            }
        }
    }

    public void scanAllEntities(World world) {
        if (world == null) return;
        for (Item item : world.getEntitiesByClass(Item.class)) handleDroppedItemEntity(item);
        for (ItemFrame frame : world.getEntitiesByClass(ItemFrame.class)) scanFrame(frame);
        for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) scanArmorStand(stand);
    }

    public void scanFrame(ItemFrame frame) {
        ItemStack stack = frame.getItem();
        if (!isMace(stack)) return;
        StackContext context = StackContext.entitySlot(frame, 0, "frame", null);
        StackStatus status = handleStack(stack, context);
        if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
            frame.setItem(null, false);
        } else if (status == StackStatus.OK) {
            frame.setItem(stack, false);
        }
    }

    public void scanArmorStand(ArmorStand stand) {
        EntityEquipment equipment = stand.getEquipment();
        if (equipment == null) return;
        for (int index = 0; index < STAND_SLOTS.length; index++) {
            EquipmentSlot slot = STAND_SLOTS[index];
            ItemStack stack = equipment.getItem(slot);
            if (!isMace(stack)) continue;
            StackContext context = StackContext.entitySlot(stand, index, "stand", Integer.toString(index));
            StackStatus status = handleStack(stack, context);
            if (status == StackStatus.REMOVED_REVOKED || status == StackStatus.REMOVED_DUPLICATE || status == StackStatus.REMOVED_POLICY) {
                equipment.setItem(slot, null, false);
            } else if (status == StackStatus.OK) {
                equipment.setItem(slot, stack, false);
            }
        }
    }

    // ------------------------------------------------------------------
    // Dropped maces
    // ------------------------------------------------------------------

    /** Returns true if the ItemSpawnEvent should be cancelled. */
    public boolean handleItemSpawn(ItemSpawnEvent event) {
        Item entity = event.getEntity();
        ItemStack stack = entity.getItemStack();
        if (!isMace(stack)) return false;
        String uuid = trackedUuid(stack);
        if (uuid == null) return false; // Untracked drops are evaluated on pickup or chunk load.
        MaceRecord record = records.get(uuid);
        if (record == null || !record.isActive()) {
            removeGlowTeams(entity);
            entity.remove();
            if (record != null) onRevokedSweep(record, StackContext.dropped(entity));
            return true;
        }
        StackContext context = StackContext.dropped(entity);
        StackStatus status = handleStack(stack, context);
        if (status != StackStatus.OK) {
            entity.remove();
            return true;
        }
        record = records.get(uuid);
        if (record != null && record.isActive()) {
            entity.setItemStack(stack);
            applyDroppedSettings(entity, record);
            database.saveMace(record);
        }
        return false;
    }

    public void handleDroppedItemEntity(Item entity) {
        if (entity == null || entity.isDead()) return;
        ItemStack stack = entity.getItemStack();
        if (!isMace(stack)) return;
        String uuid = trackedUuid(stack);
        if (uuid == null) return;
        MaceRecord record = records.get(uuid);
        if (record == null || !record.isActive()) {
            removeGlowTeams(entity);
            entity.remove();
            if (record != null) onRevokedSweep(record, StackContext.dropped(entity));
            return;
        }
        StackStatus status = handleStack(stack, StackContext.dropped(entity));
        if (status != StackStatus.OK) {
            entity.remove();
            return;
        }
        record = records.get(uuid);
        if (record != null && record.isActive()) {
            entity.setItemStack(stack);
            applyDroppedSettings(entity, record);
        }
    }

    public void applyDroppedSettings(Item item, MaceRecord record) {
        ActiveMacesConfig cfg = plugin.config().get();
        item.setUnlimitedLifetime(true);
        item.setWillAge(false);
        // Hazards are selectively cancelled in TrackingListener; do not mark the entity fully
        // invulnerable or VOID damage / void-spite bouncing would never fire.
        item.setInvulnerable(false);
        item.setGlowing(cfg.death.droppedMaceGlowEnabled);
        long now = System.currentTimeMillis();
        Long droppedAt = item.getPersistentDataContainer().get(keyDropTime, PersistentDataType.LONG);
        if (droppedAt == null) {
            item.getPersistentDataContainer().set(keyDropTime, PersistentDataType.LONG, now);
        }
        if (cfg.death.droppedMaceGlowEnabled) {
            addGlowTeam(item, cfg.death.droppedMaceGlowColor);
        } else {
            removeGlowTeams(item);
        }
    }

    private void addGlowTeam(Item item, ChatColor color) {
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = ("amg_" + color.name()).toLowerCase(Locale.ROOT);
            if (teamName.length() > 16) teamName = teamName.substring(0, 16);
            Team team = board.getTeam(teamName);
            if (team == null) team = board.registerNewTeam(teamName);
            team.setColor(color);
            String entry = item.getUniqueId().toString();
            removeGlowTeams(item);
            team.addEntry(entry);
        } catch (Exception ignored) {
        }
    }

    public void removeGlowTeams(Item item) {
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            String entry = item.getUniqueId().toString();
            for (Team team : board.getTeams()) {
                if (team.getName().startsWith("amg_") && team.hasEntry(entry)) {
                    team.removeEntry(entry);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public void cleanupGlowTeams() {
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            for (Team team : new ArrayList<>(board.getTeams())) {
                if (team.getName().startsWith("amg_")) team.unregister();
            }
        } catch (Exception ignored) {
        }
    }

    public void blockPickup(Item item, Player player, int seconds) {
        if (item == null || player == null || seconds <= 0) return;
        pickupBlockedUntil.computeIfAbsent(item.getUniqueId(), key -> new ConcurrentHashMap<>())
                .put(player.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
    }

    public boolean isPickupBlocked(Item item, Player player) {
        Map<UUID, Long> map = pickupBlockedUntil.get(item.getUniqueId());
        if (map == null) return false;
        Long until = map.get(player.getUniqueId());
        if (until == null) return false;
        if (until <= System.currentTimeMillis()) {
            map.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    public long pickupCooldownRemainingMillis(Item item, Player player) {
        Map<UUID, Long> map = pickupBlockedUntil.get(item.getUniqueId());
        if (map == null) return 0;
        Long until = map.get(player.getUniqueId());
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }

    public void clearPickupBlock(UUID itemUuid) {
        if (itemUuid != null) pickupBlockedUntil.remove(itemUuid);
    }

    public long droppedAt(Item item) {
        Long value = item.getPersistentDataContainer().get(keyDropTime, PersistentDataType.LONG);
        return value == null ? System.currentTimeMillis() : value;
    }

    private void scanDroppedItems() {
        ActiveMacesConfig cfg = plugin.config().get();
        long now = System.currentTimeMillis();
        scanOnlinePlayersForChanges();
        Set<UUID> seen = new HashSet<>();
        for (World world : Bukkit.getWorlds()) {
            for (Item item : world.getEntitiesByClass(Item.class)) {
                ItemStack stack = item.getItemStack();
                String uuid = trackedUuid(stack);
                if (!isMace(stack) || uuid == null) continue;
                MaceRecord record = records.get(uuid);
                if (record == null || !record.isActive()) {
                    removeGlowTeams(item);
                    item.remove();
                    if (record != null) onRevokedSweep(record, StackContext.dropped(item));
                    continue;
                }
                seen.add(item.getUniqueId());
                // Re-bind presence if missing (for example after a chunk unload/load race).
                MacePresence presence = presences.get(uuid);
                if (presence == null || presence.type != LocationType.DROPPED || !item.getUniqueId().equals(presence.entityUuid)) {
                    StackStatus status = handleStack(stack, StackContext.dropped(item));
                    if (status != StackStatus.OK) {
                        item.remove();
                        continue;
                    }
                    item.setItemStack(stack);
                    applyDroppedSettings(item, record);
                }
                // Keep the registry's dropped-mace coordinates in sync with the moving Item entity.
                Location itemLocation = item.getLocation();
                if (itemLocation.getWorld() != null) {
                    boolean moved = record.lastWorld == null || !record.lastWorld.equals(itemLocation.getWorld().getName())
                            || Math.abs(record.lastX - itemLocation.getX()) > 0.25
                            || Math.abs(record.lastY - itemLocation.getY()) > 0.25
                            || Math.abs(record.lastZ - itemLocation.getZ()) > 0.25;
                    if (moved) {
                        record.lastWorld = itemLocation.getWorld().getName();
                        record.lastX = itemLocation.getX();
                        record.lastY = itemLocation.getY();
                        record.lastZ = itemLocation.getZ();
                        record.lastSeenAt = now;
                        database.saveMace(record);
                    }
                }
                int despawn = cfg.death.droppedMaceDespawnSeconds;
                if (despawn >= 0 && now - droppedAt(item) >= despawn * 1000L) {
                    removeGlowTeams(item);
                    item.remove();
                    clearPickupBlock(item.getUniqueId());
                    if (plugin.scarcity() != null) plugin.scarcity().markDestroyed(record, "despawn", "SYSTEM", true);
                }
            }
        }
    }

    /** Periodically catches /give, creative and lazy-revoked maces without waiting for an inventory event. */
    private void scanOnlinePlayersForChanges() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean needsScan = false;
            for (ItemStack stack : player.getInventory().getContents()) {
                if (!isMace(stack)) continue;
                String uuid = trackedUuid(stack);
                MaceRecord record = uuid == null ? null : records.get(uuid);
                if (uuid == null || record == null || !record.isActive()) {
                    needsScan = true;
                    break;
                }
            }
            if (!needsScan) {
                ItemStack cursor = player.getItemOnCursor();
                if (isMace(cursor)) {
                    String uuid = trackedUuid(cursor);
                    MaceRecord record = uuid == null ? null : records.get(uuid);
                    if (uuid == null || record == null || !record.isActive()) needsScan = true;
                }
            }
            if (!needsScan) {
                for (ItemStack stack : player.getEnderChest().getContents()) {
                    if (!isMace(stack)) continue;
                    String uuid = trackedUuid(stack);
                    MaceRecord record = uuid == null ? null : records.get(uuid);
                    if (uuid == null || record == null || !record.isActive()) {
                        needsScan = true;
                        break;
                    }
                }
            }
            if (needsScan) scanPlayer(player, false);
        }
    }

    // ------------------------------------------------------------------
    // Pickup, quit and ownership
    // ------------------------------------------------------------------

    /** Called at MONITOR after EntityPickupItemEvent was not cancelled. */
    public void acceptPickup(Player player, Item item, MaceRecord record) {
        clearPickupBlock(item.getUniqueId());
        removeGlowTeams(item);
        MacePresence presence = presences.get(record.maceUuid);
        if (presence != null && presence.type == LocationType.DROPPED && item.getUniqueId().equals(presence.entityUuid)) {
            presences.remove(record.maceUuid);
        }
    }

    public void handlePlayerQuit(Player player) {
        String uuid = player.getUniqueId().toString();
        for (MaceRecord record : records.values()) {
            if (!record.isActive() || !uuid.equals(record.holderUuid)) continue;
            MacePresence presence = presences.get(record.maceUuid);
            if (presence != null && (presence.type == LocationType.PLAYER_INV || presence.type == LocationType.ENDER_CHEST)) {
                presences.put(record.maceUuid, MacePresence.offline(record));
                record.locationType = LocationType.OFFLINE;
                record.lastWorld = player.getWorld().getName();
                record.lastX = player.getLocation().getX();
                record.lastY = player.getLocation().getY();
                record.lastZ = player.getLocation().getZ();
                record.lastSeenAt = System.currentTimeMillis();
                database.saveMace(record);
            }
        }
    }

    public void touchLastSeen(Player player) {
        String uuid = player.getUniqueId().toString();
        for (MaceRecord record : records.values()) {
            if (record.isActive() && uuid.equals(record.holderUuid)) {
                record.lastSeenAt = System.currentTimeMillis();
            }
        }
    }

    /** Resets kill streak when the holder dies (called from the death listener). */
    public void resetStreaksForHolder(UUID holderUuid) {
        if (holderUuid == null) return;
        String raw = holderUuid.toString();
        boolean changed = false;
        for (MaceRecord record : records.values()) {
            if (record.isActive() && raw.equals(record.holderUuid) && record.killStreak != 0) {
                record.killStreak = 0;
                database.saveMace(record);
                changed = true;
            }
        }
    }

    // ------------------------------------------------------------------
    // Player/record lookups
    // ------------------------------------------------------------------

    public MaceRecord findActiveMace(Player player, boolean mainHandOnly) {
        if (player == null) return null;
        if (mainHandOnly) {
            MaceRecord hand = recordForStack(player.getInventory().getItemInMainHand());
            return hand != null && hand.isActive() ? hand : null;
        }
        MaceRecord best = null;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getSize(); i++) {
            MaceRecord record = recordForStack(inventory.getItem(i));
            if (record != null && record.isActive() && (best == null || record.tier().ordinal() > best.tier().ordinal())) {
                best = record;
            }
        }
        return best;
    }

    public boolean isCarryingActiveMace(Player player) {
        return findActiveMace(player, false) != null;
    }

    public boolean isWieldingActiveMace(Player player) {
        return findActiveMace(player, true) != null;
    }

    /** Main-hand check that also verifies holder identity to avoid stale PDC copies on other players. */
    public MaceRecord heldActiveMace(Player player) {
        if (player == null) return null;
        MaceRecord record = recordForStack(player.getInventory().getItemInMainHand());
        if (record == null || !record.isActive()) return null;
        if (record.holderUuid == null || !record.holderUuid.equals(player.getUniqueId().toString())) {
            // The scan will register it; for immediate combat checks accept the item only if no other live holder exists.
            MacePresence presence = presences.get(record.maceUuid);
            if (presence != null && presence.type != LocationType.DROPPED && presence.holderUuid != null
                    && !presence.holderUuid.equals(player.getUniqueId().toString()) && isPresenceAlive(presence)) {
                return null;
            }
        }
        return record;
    }

    public List<ItemStack> trackedMacesInInventory(Player player) {
        List<ItemStack> result = new ArrayList<>();
        if (player == null) return result;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (isTrackedMace(stack)) result.add(stack);
        }
        return result;
    }

    public int countCarriedMoreThanOne(Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            if (isTrackedMace(player.getInventory().getItem(i))) count++;
        }
        return count;
    }

    // ------------------------------------------------------------------
    // Global removal / extraction
    // ------------------------------------------------------------------

    /**
     * Removes every physical copy of a tracked mace UUID from online players, ender chests, loaded
     * containers, dropped item entities, item frames and armor stands. Returns the number removed.
     */
    public int purgeEverywhere(MaceRecord record, boolean refundHeavyCore) {
        if (record == null) return 0;
        String uuid = record.maceUuid;
        int removed = 0;
        Location refundLocation = null;

        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerInventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (uuid.equals(trackedUuid(stack))) {
                    inventory.setItem(slot, null);
                    removed++;
                    if (refundLocation == null) refundLocation = player.getLocation();
                }
            }
            if (uuid.equals(trackedUuid(player.getItemOnCursor()))) {
                player.setItemOnCursor(null);
                removed++;
                if (refundLocation == null) refundLocation = player.getLocation();
            }
            Inventory ender = player.getEnderChest();
            for (int slot = 0; slot < ender.getSize(); slot++) {
                if (uuid.equals(trackedUuid(ender.getItem(slot)))) {
                    ender.setItem(slot, null);
                    removed++;
                    if (refundLocation == null) refundLocation = player.getLocation();
                }
            }
            Inventory top = player.getOpenInventory().getTopInventory();
            if (top != null && (top.getHolder() == null || !top.getHolder().getClass().getName().startsWith("dev.activemaces.gui."))) {
                removed += removeFromInventory(top, uuid);
                if (refundLocation == null && removed > 0) refundLocation = player.getLocation();
            }
        }

        for (MacePresence presence : new ArrayList<>(presences.values())) {
            if (!uuid.equals(presence.maceUuid)) continue;
            if (presence.inventoryRef != null) {
                Inventory inventory = presence.inventoryRef.get();
                if (inventory != null) {
                    removed += removeFromInventory(inventory, uuid);
                    if (refundLocation == null) refundLocation = presence.location;
                }
            }
        }

        Set<Inventory> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState state : chunk.getTileEntities()) {
                    if (state instanceof InventoryHolder holder && holder.getInventory() != null) {
                        Inventory inventory = holder.getInventory();
                        if (visited.add(inventory)) {
                            int count = removeFromInventory(inventory, uuid);
                            if (count > 0) {
                                removed += count;
                                if (refundLocation == null) refundLocation = inventory.getLocation();
                            }
                        }
                    }
                }
            }
            for (Item item : new ArrayList<>(world.getEntitiesByClass(Item.class))) {
                if (uuid.equals(trackedUuid(item.getItemStack()))) {
                    if (refundLocation == null) refundLocation = item.getLocation();
                    removeGlowTeams(item);
                    item.remove();
                    removed++;
                }
            }
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity instanceof Player || entity instanceof ArmorStand) continue;
                if (!(entity instanceof InventoryHolder holder)) continue;
                try {
                    Inventory inventory = holder.getInventory();
                    if (inventory != null && visited.add(inventory)) {
                        int count = removeFromInventory(inventory, uuid);
                        if (count > 0) {
                            removed += count;
                            if (refundLocation == null) refundLocation = entity.getLocation();
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            for (ItemFrame frame : world.getEntitiesByClass(ItemFrame.class)) {
                if (uuid.equals(trackedUuid(frame.getItem()))) {
                    if (refundLocation == null) refundLocation = frame.getLocation();
                    frame.setItem(null, false);
                    removed++;
                }
            }
            for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) {
                EntityEquipment equipment = stand.getEquipment();
                if (equipment == null) continue;
                for (EquipmentSlot slot : STAND_SLOTS) {
                    if (uuid.equals(trackedUuid(equipment.getItem(slot)))) {
                        if (refundLocation == null) refundLocation = stand.getLocation();
                        equipment.setItem(slot, null, false);
                        removed++;
                    }
                }
            }
        }

        presences.remove(uuid);

        if (refundHeavyCore) {
            if (refundLocation == null) refundLocation = locationOf(record);
            if (refundLocation != null && refundLocation.getWorld() != null) {
                refundLocation.getWorld().dropItemNaturally(refundLocation, new ItemStack(Material.HEAVY_CORE));
            }
        }
        return removed;
    }

    /**
     * Extracts the first loaded physical copy of a mace (used for safe owner transfers and mints).
     * Returns null when the mace only exists in an offline player's .dat file, which is never edited.
     */
    public ItemStack extractMace(MaceRecord record) {
        if (record == null) return null;
        String uuid = record.maceUuid;
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerInventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (uuid.equals(trackedUuid(stack))) {
                    inventory.setItem(slot, null);
                    presences.remove(uuid);
                    return stack;
                }
            }
            Inventory ender = player.getEnderChest();
            for (int slot = 0; slot < ender.getSize(); slot++) {
                ItemStack stack = ender.getItem(slot);
                if (uuid.equals(trackedUuid(stack))) {
                    ender.setItem(slot, null);
                    presences.remove(uuid);
                    return stack;
                }
            }
            ItemStack cursor = player.getItemOnCursor();
            if (uuid.equals(trackedUuid(cursor))) {
                player.setItemOnCursor(null);
                presences.remove(uuid);
                return cursor;
            }
        }
        for (MacePresence presence : new ArrayList<>(presences.values())) {
            if (!uuid.equals(presence.maceUuid) || presence.inventoryRef == null) continue;
            Inventory inventory = presence.inventoryRef.get();
            if (inventory == null) continue;
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (uuid.equals(trackedUuid(stack))) {
                    inventory.setItem(slot, null);
                    presences.remove(uuid);
                    return stack;
                }
            }
        }
        for (World world : Bukkit.getWorlds()) {
            for (Item item : new ArrayList<>(world.getEntitiesByClass(Item.class))) {
                if (uuid.equals(trackedUuid(item.getItemStack()))) {
                    ItemStack stack = item.getItemStack().clone();
                    item.remove();
                    presences.remove(uuid);
                    return stack;
                }
            }
            for (ItemFrame frame : world.getEntitiesByClass(ItemFrame.class)) {
                if (uuid.equals(trackedUuid(frame.getItem()))) {
                    ItemStack stack = frame.getItem().clone();
                    frame.setItem(null, false);
                    presences.remove(uuid);
                    return stack;
                }
            }
            for (ArmorStand stand : world.getEntitiesByClass(ArmorStand.class)) {
                EntityEquipment equipment = stand.getEquipment();
                if (equipment == null) continue;
                for (EquipmentSlot slot : STAND_SLOTS) {
                    ItemStack stack = equipment.getItem(slot);
                    if (uuid.equals(trackedUuid(stack))) {
                        equipment.setItem(slot, null, false);
                        presences.remove(uuid);
                        return stack.clone();
                    }
                }
            }
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState state : chunk.getTileEntities()) {
                    if (state instanceof InventoryHolder holder) {
                        Inventory inventory = holder.getInventory();
                        for (int slot = 0; slot < inventory.getSize(); slot++) {
                            ItemStack stack = inventory.getItem(slot);
                            if (uuid.equals(trackedUuid(stack))) {
                                inventory.setItem(slot, null);
                                presences.remove(uuid);
                                return stack;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }

    private static int removeFromInventory(Inventory inventory, String maceUuid) {
        int removed = 0;
        if (inventory == null) return 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack == null) continue;
            try {
                ItemStack current = stack;
                ItemMeta meta = current.getItemMeta();
                if (meta == null) continue;
                String tagged = meta.getPersistentDataContainer().get(new NamespacedKey("activemaces", "mace_uuid"), PersistentDataType.STRING);
                if (maceUuid.equals(tagged)) {
                    inventory.setItem(slot, null);
                    removed++;
                }
            } catch (Exception ignored) {
            }
        }
        return removed;
    }

    // ------------------------------------------------------------------
    // Duplicate and revocation feedback
    // ------------------------------------------------------------------

    private void onDuplicateDetected(MaceRecord record, MacePresence existing, StackContext context) {
        String actor = context.player == null ? "SYSTEM" : context.player.getName();
        String where = context.locationType + ":" + context.slot;
        database.addAudit("DUPE_DETECTED", actor, record.maceUuid,
                "Removed duplicate copy of serial #" + record.serialNumber + " at " + where
                        + " (primary: " + existing.type + " / holder " + existing.holderUuid + ")");
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("serial", Integer.toString(record.serialNumber));
        placeholders.put("uuid", record.shortUuid());
        placeholders.put("player", actor);
        placeholders.put("holder", existing.holderUuid == null ? "unknown" : existing.holderUuid);
        placeholders.put("summary", "Duplicate of Mace #" + record.serialNumber + " removed from " + actor + " at " + where + ".");
        if (plugin.notifications() != null) {
            plugin.notifications().dispatch(NotificationEvent.DUPE_ALERT, placeholders, context.location);
        }
        if (context.player != null) {
            context.player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>A duplicate copy of Mace #" + record.serialNumber + " was detected and removed.</red>"));
            context.player.playSound(context.player.getLocation(), "minecraft:block.glass.break", SoundCategory.MASTER, 1.0f, 0.7f);
        }
    }

    private void onRevokedSweep(MaceRecord record, StackContext context) {
        String actor = context.player == null ? "SYSTEM" : context.player.getName();
        database.addAudit("LAZY_REVOKE_SWEPT", actor, record.maceUuid,
                "Removed " + record.state + " mace #" + record.serialNumber + " at " + context.locationType + " slot " + context.slot);
        if (context.player != null) {
            context.player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Mace #" + record.serialNumber + " has been " + record.state.name().toLowerCase(Locale.ROOT) + " and shattered.</red>"));
            context.player.playSound(context.player.getLocation(), "minecraft:block.glass.break", SoundCategory.MASTER, 1.0f, 0.8f);
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    public static Location locationOf(MaceRecord record) {
        if (record == null || record.lastWorld == null) return null;
        World world = Bukkit.getWorld(record.lastWorld);
        if (world == null) return null;
        return new Location(world, record.lastX, record.lastY, record.lastZ);
    }

    public static void giveOrDrop(Player player, ItemStack stack) {
        if (player == null || stack == null) return;
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(stack);
        for (ItemStack rest : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), rest);
        }
    }

    /** Removes a tracked mace UUID only from one specific player's inventory/cursor (used after cancelled drops). */
    public boolean removeTrackedMaceFromPlayer(Player player, String maceUuid) {
        if (player == null || maceUuid == null) return false;
        boolean removed = false;
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (maceUuid.equals(trackedUuid(stack))) {
                inventory.setItem(slot, null);
                removed = true;
            }
        }
        ItemStack cursor = player.getItemOnCursor();
        if (maceUuid.equals(trackedUuid(cursor))) {
            player.setItemOnCursor(null);
            removed = true;
        }
        if (removed) presences.remove(maceUuid);
        return removed;
    }

    public boolean hasSpaceFor(Player player, ItemStack stack) {
        if (player == null) return false;
        return player.getInventory().firstEmpty() != -1 || player.getInventory().containsAtLeast(stack, stack.getAmount());
    }

    public boolean carriesOnlyInEnderChest(Player player) {
        return !isCarryingActiveMace(player);
    }

    public int countTrackedMacesIncludingEnder(Player player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            if (isTrackedMace(player.getInventory().getItem(i))) count++;
        }
        for (int i = 0; i < player.getEnderChest().getSize(); i++) {
            if (isTrackedMace(player.getEnderChest().getItem(i))) count++;
        }
        return count;
    }

    public int countActiveOwnedBy(UUID holder) {
        if (holder == null) return 0;
        String raw = holder.toString();
        int count = 0;
        for (MaceRecord record : records.values()) {
            if (record.isActive() && raw.equals(record.holderUuid)) count++;
        }
        return count;
    }
}
