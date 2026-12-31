package dev.activemaces.effects;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.BountyType;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceTier;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holder presence: passive potion effects, max-health trade-offs, tier-colored nametags,
 * join/leave and ownership-transfer hype, locator compass / ActionBar radar, BossBar,
 * periodic fuzzed coordinate broadcasts, kill-streak bounties and PvP kill statistics.
 */
public final class HolderEffectBountyManager {

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;
    private final dev.activemaces.bounty.BountyManager bountyManager;
    private final NamespacedKey maxHealthKey;

    private final Map<UUID, Set<PotionEffectType>> appliedEffects = new ConcurrentHashMap<>();
    private final Set<UUID> maxHealthApplied = ConcurrentHashMap.newKeySet();
    private final Set<UUID> coloredNametags = ConcurrentHashMap.newKeySet();
    private final Map<UUID, BossBar> bossBars = new ConcurrentHashMap<>();
    private final Set<UUID> trackers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> lastTrackUpdate = new ConcurrentHashMap<>();

    private BukkitTask effectTask;
    private BukkitTask trackingTask;
    private long lastPeriodicCoordinateBroadcast;

    public HolderEffectBountyManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
        this.bountyManager = new dev.activemaces.bounty.BountyManager(plugin);
        this.maxHealthKey = new NamespacedKey(plugin, "max_health_modifier");
    }

    public void startTasks() {
        stopTasks();
        if (effectTask != null) effectTask.cancel();
        effectTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickEffectsAndBossBar, 20L, 20L);
        if (trackingTask != null) trackingTask.cancel();
        trackingTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickTracking, 10L, 10L);
        lastPeriodicCoordinateBroadcast = System.currentTimeMillis();
    }

    public void stopTasks() {
        if (effectTask != null) {
            effectTask.cancel();
            effectTask = null;
        }
        if (trackingTask != null) {
            trackingTask.cancel();
            trackingTask = null;
        }
    }

    public void shutdown() {
        stopTasks();
        cleanupAll();
    }

    // ------------------------------------------------------------------
    // Periodic holder effects and nametags
    // ------------------------------------------------------------------

    private void tickEffectsAndBossBar() {
        ActiveMacesConfig cfg = plugin.config().get();
        for (Player player : Bukkit.getOnlinePlayers()) {
            MaceRecord record = tracker.findActiveMace(player, cfg.effects.effectScope == dev.activemaces.config.ConfigEnums.EffectScope.HELD);
            if (record == null) {
                clearEffects(player);
                clearNametag(player);
            } else {
                applyEffects(player, cfg);
                applyNametag(player, cfg, record);
            }
        }
        updateBossBars(cfg);
        maybeBroadcastCoordinates(cfg);
    }

    private void applyEffects(Player player, ActiveMacesConfig cfg) {
        ActiveMacesConfig.Effects e = cfg.effects;
        Set<PotionEffectType> applied = appliedEffects.computeIfAbsent(player.getUniqueId(), uuid -> new HashSet<>());
        if (player.isDead()) return;
        applyPotion(player, applied, PotionEffectType.GLOWING, e.glowingEnabled, e.glowingAmplifier);
        applyPotion(player, applied, PotionEffectType.SPEED, e.speedEnabled, e.speedAmplifier);
        applyPotion(player, applied, PotionEffectType.SLOWNESS, e.slownessEnabled, e.slownessAmplifier);
        applyPotion(player, applied, PotionEffectType.STRENGTH, e.strengthEnabled, e.strengthAmplifier);
        applyPotion(player, applied, PotionEffectType.WEAKNESS, e.weaknessEnabled, e.weaknessAmplifier);
        applyPotion(player, applied, PotionEffectType.RESISTANCE, e.resistanceEnabled, e.resistanceAmplifier);
        applyPotion(player, applied, PotionEffectType.HEALTH_BOOST, e.healthBoostEnabled, e.healthBoostAmplifier);

        Attribute maxHealthType = dev.activemaces.util.AttributeCompat.maxHealth();
        AttributeInstance attribute = maxHealthType == null ? null : player.getAttribute(maxHealthType);
        if (attribute != null) {
            AttributeModifier existing = attribute.getModifier(maxHealthKey);
            if (e.maxHealthEnabled && Math.abs(e.maxHealthHearts) > 0.0001) {
                double amount = e.maxHealthHearts * 2.0;
                if (existing == null || Math.abs(existing.getAmount() - amount) > 0.0001) {
                    if (existing != null) attribute.removeModifier(existing);
                    attribute.addTransientModifier(new AttributeModifier(maxHealthKey, amount, AttributeModifier.Operation.ADD_NUMBER));
                }
                maxHealthApplied.add(player.getUniqueId());
                if (player.getHealth() > attribute.getValue()) {
                    player.setHealth(Math.max(1.0, attribute.getValue()));
                }
            } else if (existing != null) {
                attribute.removeModifier(existing);
                maxHealthApplied.remove(player.getUniqueId());
                if (player.getHealth() > attribute.getValue()) {
                    player.setHealth(attribute.getValue());
                }
            }
        }
    }

    private void applyPotion(Player player, Set<PotionEffectType> applied, PotionEffectType type, boolean enabled, int amplifier) {
        if (enabled) {
            int amp = Math.max(0, amplifier);
            PotionEffect current = player.getPotionEffect(type);
            if (current == null || current.getAmplifier() != amp || current.getDuration() < 30) {
                player.addPotionEffect(new PotionEffect(type, 80, amp, true, false, true));
            }
            applied.add(type);
        } else if (applied.remove(type)) {
            player.removePotionEffect(type);
        }
    }

    private void clearEffects(Player player) {
        Set<PotionEffectType> applied = appliedEffects.remove(player.getUniqueId());
        if (applied != null) {
            for (PotionEffectType type : applied) {
                player.removePotionEffect(type);
            }
        }
        if (maxHealthApplied.remove(player.getUniqueId())) {
            Attribute maxHealthType = dev.activemaces.util.AttributeCompat.maxHealth();
            AttributeInstance attribute = maxHealthType == null ? null : player.getAttribute(maxHealthType);
            if (attribute != null) {
                AttributeModifier existing = attribute.getModifier(maxHealthKey);
                if (existing != null) {
                    attribute.removeModifier(existing);
                    if (player.getHealth() > attribute.getValue()) player.setHealth(attribute.getValue());
                }
            }
        }
    }

    private ChatColor tierColor(ActiveMacesConfig.Effects e, MaceTier tier) {
        return switch (tier) {
            case PLAIN -> e.plainColor;
            case DENSITY -> e.densityColor;
            case BREACH -> e.breachColor;
            case WIND_BURST -> e.windBurstColor;
        };
    }

    private void applyNametag(Player player, ActiveMacesConfig cfg, MaceRecord record) {
        if (!cfg.effects.coloredHolderNametag) {
            clearNametag(player);
            return;
        }
        ChatColor color = tierColor(cfg.effects, record.tier());
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            removeHolderTeams(board, player);
            String teamName = "amh_" + color.name().toLowerCase(Locale.ROOT);
            if (teamName.length() > 16) teamName = teamName.substring(0, 16);
            Team team = board.getTeam(teamName);
            if (team == null) team = board.registerNewTeam(teamName);
            team.setColor(color);
            team.addEntry(player.getName());
            String tag = color.name().toLowerCase(Locale.ROOT);
            player.playerListName(Text.parse("<" + tag + ">" + Text.safe(player.getName()) + "</" + tag + ">"));
            coloredNametags.add(player.getUniqueId());
        } catch (Exception ignored) {
        }
    }

    private void clearNametag(Player player) {
        if (!coloredNametags.remove(player.getUniqueId())) return;
        try {
            Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
            removeHolderTeams(board, player);
            player.playerListName(Component.text(player.getName()));
        } catch (Exception ignored) {
        }
    }

    private void removeHolderTeams(Scoreboard board, Player player) {
        for (Team team : board.getTeams()) {
            if (team.getName().startsWith("amh_") && team.hasEntry(player.getName())) {
                team.removeEntry(player.getName());
            }
        }
    }

    // ------------------------------------------------------------------
    // BossBar
    // ------------------------------------------------------------------

    private void updateBossBars(ActiveMacesConfig cfg) {
        ActiveMacesConfig.Effects e = cfg.effects;
        if (!e.bossBarEnabled) {
            hideAllBossBars();
            return;
        }
        List<Player> holders = new ArrayList<>();
        for (MaceRecord record : tracker.activeRecords()) {
            if (record.holderUuid == null) continue;
            Player holder = onlineHolder(record);
            if (holder != null && !holders.contains(holder)) holders.add(holder);
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            Player nearestHolder = null;
            double nearestDistance = Double.MAX_VALUE;
            boolean nearestSameWorld = false;
            for (Player holder : holders) {
                boolean sameWorld = holder.getWorld().equals(viewer.getWorld());
                // Never call Location#distance across worlds: Paper throws IllegalArgumentException.
                double distance = sameWorld ? holder.getLocation().distance(viewer.getLocation()) : Double.MAX_VALUE;
                if (e.bossBarMode == dev.activemaces.config.ConfigEnums.BossBarMode.PROXIMITY) {
                    if (!sameWorld || distance > e.bossBarRange) continue;
                }
                if (nearestHolder == null || (sameWorld && !nearestSameWorld) || (sameWorld == nearestSameWorld && distance < nearestDistance)) {
                    nearestHolder = holder;
                    nearestDistance = distance;
                    nearestSameWorld = sameWorld;
                }
            }
            if (nearestHolder == null) {
                hideBossBar(viewer);
                continue;
            }
            double progress;
            if (e.bossBarProgress >= 0) {
                progress = e.bossBarProgress;
            } else if (e.bossBarMode == dev.activemaces.config.ConfigEnums.BossBarMode.PROXIMITY) {
                progress = Math.max(0.05, Math.min(1.0, 1.0 - (nearestSameWorld ? nearestDistance / Math.max(1.0, e.bossBarRange) : 0.5)));
            } else {
                int max = cfg.scarcity.maxTotalMaces;
                progress = max > 0 ? Math.max(0.05, Math.min(1.0, holders.size() / (double) max)) : 1.0;
            }
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("holders", Integer.toString(holders.size()));
            placeholders.put("active", Integer.toString(tracker.activeCount()));
            placeholders.put("max", cfg.scarcity.maxTotalMaces < 0 ? "∞" : Integer.toString(cfg.scarcity.maxTotalMaces));
            placeholders.put("remaining", plugin.scarcity().remainingGlobal() < 0 ? "∞" : Integer.toString(plugin.scarcity().remainingGlobal()));
            placeholders.put("nearest", nearestHolder.getName());
            placeholders.put("distance", nearestSameWorld ? Integer.toString((int) Math.round(nearestDistance)) : "other dimension");
            String rendered = Text.legacy(Text.apply(e.bossBarTitle, toSafeMap(placeholders)));
            BossBar bar = bossBars.get(viewer.getUniqueId());
            if (bar == null) {
                bar = Bukkit.createBossBar(rendered, mapBarColor(e.bossBarColor), BarStyle.SOLID);
                bossBars.put(viewer.getUniqueId(), bar);
                bar.addPlayer(viewer);
            } else {
                bar.setTitle(rendered);
                bar.setColor(mapBarColor(e.bossBarColor));
            }
            bar.setProgress(Math.max(0.0, Math.min(1.0, progress)));
            bar.setVisible(true);
        }
    }

    private static Map<String, String> toSafeMap(Map<String, String> raw) {
        Map<String, String> safe = new LinkedHashMap<>();
        raw.forEach((key, value) -> safe.put(key, Text.safe(value)));
        return safe;
    }

    private Player onlineHolder(MaceRecord record) {
        if (record == null || record.holderUuid == null) return null;
        try {
            Player player = Bukkit.getPlayer(UUID.fromString(record.holderUuid));
            return player != null && player.isOnline() ? player : null;
        } catch (Exception exception) {
            return null;
        }
    }

    private BarColor mapBarColor(ChatColor color) {
        return switch (color) {
            case RED, DARK_RED -> BarColor.RED;
            case GREEN, DARK_GREEN -> BarColor.GREEN;
            case BLUE, AQUA, DARK_AQUA -> BarColor.BLUE;
            case YELLOW, GOLD -> BarColor.YELLOW;
            case LIGHT_PURPLE, DARK_PURPLE -> BarColor.PURPLE;
            case WHITE, GRAY, DARK_GRAY -> BarColor.WHITE;
            default -> BarColor.PURPLE;
        };
    }

    private void hideBossBar(Player viewer) {
        BossBar bar = bossBars.remove(viewer.getUniqueId());
        if (bar != null) {
            bar.removePlayer(viewer);
            bar.setVisible(false);
        }
    }

    private void hideAllBossBars() {
        for (Map.Entry<UUID, BossBar> entry : new ArrayList<>(bossBars.entrySet())) {
            BossBar bar = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null) bar.removePlayer(player);
            bar.setVisible(false);
        }
        bossBars.clear();
    }

    // ------------------------------------------------------------------
    // Periodic fuzzed coordinate broadcast
    // ------------------------------------------------------------------

    private void maybeBroadcastCoordinates(ActiveMacesConfig cfg) {
        int minutes = cfg.effects.periodicCoordinateBroadcastMinutes;
        if (minutes <= 0) return;
        long now = System.currentTimeMillis();
        if (now - lastPeriodicCoordinateBroadcast < minutes * 60_000L) return;
        lastPeriodicCoordinateBroadcast = now;
        for (MaceRecord record : tracker.activeRecords()) {
            if (record.holderUuid == null) continue;
            Player holder = onlineHolder(record);
            if (holder == null) continue;
            Location base = holder.getLocation();
            Fuzzed fuzzed = fuzz(record, base, cfg.effects.trackCoordinateFuzzRadius);
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("holder", holder.getName());
            placeholders.put("tier", record.tier().label());
            placeholders.put("serial", Integer.toString(record.serialNumber));
            placeholders.put("world", base.getWorld().getName());
            placeholders.put("x", Integer.toString(fuzzed.x));
            placeholders.put("y", Integer.toString(fuzzed.y));
            placeholders.put("z", Integer.toString(fuzzed.z));
            placeholders.put("fuzz", Integer.toString(cfg.effects.trackCoordinateFuzzRadius));
            plugin.notifications().broadcastTemplate(cfg.effects.coordinateBroadcastTemplate, placeholders);
        }
    }

    private record Fuzzed(int x, int y, int z) {
    }

    private Fuzzed fuzz(MaceRecord record, Location base, int radius) {
        int r = Math.max(0, radius);
        long bucket = System.currentTimeMillis() / 300_000L;
        Random random = new Random(record.serialNumber * 1_000_003L + bucket * 9_176L);
        int dx = r == 0 ? 0 : random.nextInt(r * 2 + 1) - r;
        int dz = r == 0 ? 0 : random.nextInt(r * 2 + 1) - r;
        int y = Math.max(base.getWorld().getMinHeight(), Math.min(base.getWorld().getMaxHeight() - 1, base.getBlockY()));
        return new Fuzzed(base.getBlockX() + dx, y, base.getBlockZ() + dz);
    }

    // ------------------------------------------------------------------
    // Locator compass / ActionBar radar
    // ------------------------------------------------------------------

    public ItemStack createTrackerCompass() {
        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.parse("<gradient:#ffcc33:#ff7b00><bold>Mace Locator</bold></gradient>").decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Text.parse("<gray>Points toward the nearest</gray> <gold>Active Mace</gold> <gray>holder.</gray>"),
                    Text.parse("<dark_gray>Coordinates are fuzzed for fair play.</dark_gray>")
            ));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(tracker.trackerCompassKey(), PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean giveTrackerCompass(Player player) {
        if (player == null) return false;
        trackers.add(player.getUniqueId());
        ActiveMacesConfig cfg = plugin.config().get();
        if (cfg.effects.trackMode == dev.activemaces.config.ConfigEnums.TrackMode.ACTIONBAR) return true;
        boolean has = false;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (tracker.isTrackerCompass(stack)) {
                has = true;
                break;
            }
        }
        if (!has) {
            MaceTracker.giveOrDrop(player, createTrackerCompass());
        }
        player.sendActionBar(Text.parse(cfg.prefix + "<green>Mace locator active.</green> <gray>Use</gray> <yellow>/am track</yellow> <gray>any time to refresh it.</gray>"));
        return true;
    }

    public boolean isTracking(Player player) {
        return player != null && trackers.contains(player.getUniqueId());
    }

    private void tickTracking() {
        ActiveMacesConfig cfg = plugin.config().get();
        long interval = Math.max(1, cfg.effects.trackUpdateIntervalTicks) * 50L;
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean hasCompass = findTrackerCompassSlot(player) >= 0;
            if (hasCompass) trackers.add(player.getUniqueId());
            if (!trackers.contains(player.getUniqueId())) continue;
            long last = lastTrackUpdate.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < interval) continue;
            lastTrackUpdate.put(player.getUniqueId(), now);
            updateTrackerFor(player, cfg);
        }
    }

    private int findTrackerCompassSlot(Player player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            if (tracker.isTrackerCompass(player.getInventory().getItem(slot))) return slot;
        }
        return -1;
    }

    private void updateTrackerFor(Player player, ActiveMacesConfig cfg) {
        ActiveMacesConfig.Effects e = cfg.effects;
        MaceRecord nearestRecord = null;
        Player nearestHolder = null;
        double bestDistance = Double.MAX_VALUE;
        boolean nearestSameWorld = true;
        boolean foundOtherWorld = false;

        for (MaceRecord record : tracker.activeRecords()) {
            if (record.holderUuid == null) continue;
            Player holder = onlineHolder(record);
            if (holder == null) continue;
            boolean self = holder.getUniqueId().equals(player.getUniqueId());
            if (self && tracker.activeCount() > 1) continue;
            if (holder.getWorld().equals(player.getWorld())) {
                double distance = holder.getLocation().distance(player.getLocation());
                if (nearestRecord == null || !nearestSameWorld || distance < bestDistance) {
                    nearestRecord = record;
                    nearestHolder = holder;
                    bestDistance = distance;
                    nearestSameWorld = true;
                }
            } else if (e.trackCrossDimension && !foundOtherWorld && nearestRecord == null) {
                foundOtherWorld = true;
                nearestRecord = record;
                nearestHolder = holder;
                nearestSameWorld = false;
            }
        }

        int compassSlot = findTrackerCompassSlot(player);
        if (nearestRecord == null || nearestHolder == null) {
            player.sendActionBar(Text.parse(e.trackNoSignalMessage));
            return;
        }
        if (!nearestSameWorld && !e.trackCrossDimension) {
            player.sendActionBar(Text.parse(e.trackNoSignalMessage));
            return;
        }
        Location base = nearestHolder.getLocation();
        Fuzzed fuzzed = fuzz(nearestRecord, base, e.trackCoordinateFuzzRadius);
        World world = base.getWorld();

        if (compassSlot >= 0) {
            ItemStack compass = player.getInventory().getItem(compassSlot);
            ItemMeta meta = compass.getItemMeta();
            if (meta instanceof CompassMeta compassMeta) {
                Location target = new Location(world, fuzzed.x + 0.5, fuzzed.y, fuzzed.z + 0.5);
                try {
                    compassMeta.setLodestone(target);
                    compassMeta.setLodestoneTracked(false);
                    compass.setItemMeta(compassMeta);
                    player.getInventory().setItem(compassSlot, compass);
                } catch (Exception ignored) {
                }
            }
        }

        if (e.trackMode == dev.activemaces.config.ConfigEnums.TrackMode.COMPASS) return;
        String distanceText = nearestSameWorld ? Math.round(bestDistance) + "m" : "other dimension";
        String message = "<gradient:#ffcc33:#ff7b00><bold>MACE SIGNAL</bold></gradient> <dark_gray>»</dark_gray> <white>" + Text.safe(nearestHolder.getName()) + "</white>"
                + " <dark_gray>|</dark_gray> <aqua>" + nearestRecord.tier().label() + " Mace #" + nearestRecord.serialNumber + "</aqua>"
                + " <dark_gray>|</dark_gray> <yellow>" + Text.safe(distanceText) + "</yellow>"
                + " <dark_gray>|</dark_gray> <gray>" + Text.safe(world.getName()) + " " + fuzzed.x + ", " + fuzzed.z + " (±" + e.trackCoordinateFuzzRadius + ")</gray>";
        player.sendActionBar(Text.parse(cfg.prefix + message));
    }

    // ------------------------------------------------------------------
    // Join / leave / ownership hype
    // ------------------------------------------------------------------

    public void handleHolderJoin(Player player) {
        if (player == null || !player.isOnline()) return;
        if (findTrackerCompassSlot(player) >= 0) trackers.add(player.getUniqueId());
        ActiveMacesConfig cfg = plugin.config().get();
        MaceRecord record = tracker.findActiveMace(player, false);
        if (record == null) return;
        applyEffects(player, cfg);
        applyNametag(player, cfg, record);
        if (cfg.effects.announceHolderJoinLeave) {
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("player", player.getName());
            placeholders.put("action", "joined");
            placeholders.put("tier", record.tier().label());
            placeholders.put("serial", Integer.toString(record.serialNumber));
            placeholders.put("uuid", record.shortUuid());
            placeholders.put("summary", player.getName() + " joined carrying " + record.tier().label() + " Mace #" + record.serialNumber + ".");
            plugin.notifications().dispatch(NotificationEvent.HOLDER_JOIN_LEAVE, placeholders, player.getLocation());
        }
    }

    public void handleHolderLeave(Player player) {
        if (player == null) return;
        ActiveMacesConfig cfg = plugin.config().get();
        MaceRecord record = tracker.findActiveMace(player, false);
        if (record != null && cfg.effects.announceHolderJoinLeave) {
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("player", player.getName());
            placeholders.put("action", "left");
            placeholders.put("tier", record.tier().label());
            placeholders.put("serial", Integer.toString(record.serialNumber));
            placeholders.put("uuid", record.shortUuid());
            placeholders.put("summary", player.getName() + " left the server carrying " + record.tier().label() + " Mace #" + record.serialNumber + ".");
            plugin.notifications().dispatch(NotificationEvent.HOLDER_JOIN_LEAVE, placeholders, player.getLocation());
        }
        cleanupPlayer(player);
    }

    public void onOwnershipTransfer(MaceRecord record, String previousHolderName, Player newHolder, String reason) {
        if (record == null || newHolder == null) return;
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.effects.announceOwnershipTransfer) return;
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", newHolder.getName());
        placeholders.put("previous", previousHolderName == null || previousHolderName.isBlank() ? "the ground" : previousHolderName);
        placeholders.put("tier", record.tier().label());
        placeholders.put("serial", Integer.toString(record.serialNumber));
        placeholders.put("uuid", record.shortUuid());
        placeholders.put("reason", reason == null ? "transfer" : reason);
        plugin.notifications().broadcastTemplate(cfg.effects.ownershipTransferTemplate, placeholders);
    }

    // ------------------------------------------------------------------
    // PvP kills, kill streaks and bounties
    // ------------------------------------------------------------------

    public void handlePvpDeath(Player victim, Player killer) {
        if (victim == null || killer == null || victim.getUniqueId().equals(killer.getUniqueId())) return;
        ActiveMacesConfig cfg = plugin.config().get();
        MaceRecord victimMace = tracker.findActiveMace(victim, false);
        int victimStreakBefore = victimMace == null ? 0 : victimMace.killStreak;

        // Bounty is paid for killing an Active Mace holder, scaling with the victim's current kill streak.
        if (victimMace != null && cfg.effects.bountyEnabled) {
            bountyManager.payBounty(killer, victim, victimMace, victimStreakBefore, cfg);
        }

        // Kills and streaks belong to the mace used in the killer's main hand.
        MaceRecord weapon = tracker.heldActiveMace(killer);
        if (weapon != null) {
            weapon.kills++;
            weapon.killStreak++;
            weapon.lastSeenAt = System.currentTimeMillis();
            plugin.database().saveMace(weapon);
            plugin.database().addAudit("PVP_KILL", killer.getName(), weapon.maceUuid,
                    "Mace #" + weapon.serialNumber + " killed " + victim.getName() + "; kills=" + weapon.kills + " streak=" + weapon.killStreak);
            tracker.refreshOnlineItemsLater();
        }

        // Dying resets the victim's mace streak.
        tracker.resetStreaksForHolder(victim.getUniqueId());
    }

    // ------------------------------------------------------------------
    // Cleanup
    // ------------------------------------------------------------------

    private void cleanupPlayer(Player player) {
        clearEffects(player);
        clearNametag(player);
        hideBossBar(player);
        trackers.remove(player.getUniqueId());
        lastTrackUpdate.remove(player.getUniqueId());
    }

    public void cleanupAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            cleanupPlayer(player);
        }
        hideAllBossBars();
        appliedEffects.clear();
        maxHealthApplied.clear();
        coloredNametags.clear();
        trackers.clear();
        lastTrackUpdate.clear();
    }

    /** Called after config reload so removed effects / nametags / bossbars disappear cleanly. */
    public void refreshAfterReload() {
        hideAllBossBars();
        for (Player player : Bukkit.getOnlinePlayers()) {
            ActiveMacesConfig cfg = plugin.config().get();
            MaceRecord record = tracker.findActiveMace(player, cfg.effects.effectScope == dev.activemaces.config.ConfigEnums.EffectScope.HELD);
            if (record == null) {
                clearEffects(player);
                clearNametag(player);
            } else {
                applyEffects(player, cfg);
                applyNametag(player, cfg, record);
            }
        }
    }
}
