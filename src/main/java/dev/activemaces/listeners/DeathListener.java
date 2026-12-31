package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.OnDeathPolicy;
import dev.activemaces.config.ConfigEnums.VoidSpiteMode;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Locations;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Death policies, keepInventory override, direct-to-killer loot, void-spite protection and PvP
 * kill/bounty hooks.
 */
public final class DeathListener implements Listener {

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;

    public DeathListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        ActiveMacesConfig cfg = plugin.config().get();

        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId()) && plugin.effectsBounty() != null) {
            plugin.effectsBounty().handlePvpDeath(victim, killer);
        }

        Map<String, MaceRecord> records = new LinkedHashMap<>();
        for (ItemStack stack : event.getDrops()) {
            MaceRecord record = tracker.recordForStack(stack);
            if (record != null && record.isActive()) records.putIfAbsent(record.maceUuid, record);
        }
        for (ItemStack stack : victim.getInventory().getContents()) {
            MaceRecord record = tracker.recordForStack(stack);
            if (record != null && record.isActive()) records.putIfAbsent(record.maceUuid, record);
        }

        if (!records.isEmpty()) {
            boolean voidDeath = isVoidDeath(victim);
            OnDeathPolicy policy = cfg.death.onDeathPolicy;
            // KeepInventory retains the inventory; event drops must be cleared separately or items duplicate.
            if (event.getKeepInventory()) event.getDrops().clear();
            switch (policy) {
                case KEEP -> {
                    event.setKeepInventory(true);
                    event.getDrops().clear();
                }
                case DELETE_AND_FREE_SLOT -> {
                    event.getDrops().removeIf(stack -> tracker.isTrackedMace(stack));
                    for (MaceRecord record : records.values()) {
                        plugin.scarcity().markDestroyed(record, "death", victim.getName(), true);
                    }
                }
                case DIRECT_TO_KILLER -> {
                    if (killer != null && killer.isOnline() && !killer.getUniqueId().equals(victim.getUniqueId())) {
                        giveMacesToKiller(victim, killer, event, records, cfg);
                    } else {
                        handleDropPolicy(victim, event, records, voidDeath, cfg);
                    }
                }
                case DROP -> handleDropPolicy(victim, event, records, voidDeath, cfg);
            }
        }

        tracker.resetStreaksForHolder(victim.getUniqueId());
        plugin.combatTagger().clear(victim.getUniqueId());
    }

    private boolean isVoidDeath(Player victim) {
        EntityDamageEvent last = victim.getLastDamageCause();
        if (last != null && last.getCause() == EntityDamageEvent.DamageCause.VOID) return true;
        return Locations.isInVoid(victim.getLocation());
    }

    private void handleDropPolicy(Player victim, PlayerDeathEvent event, Map<String, MaceRecord> records, boolean voidDeath, ActiveMacesConfig cfg) {
        boolean keepInventory = event.getKeepInventory();
        if (keepInventory) {
            if (!cfg.death.overrideKeepInventory) return; // Respect keepInventory: maces stay with the victim.
            // Override only for maces: keep other items safely in the inventory, manually drop the maces.
            event.setKeepInventory(true);
            event.getDrops().clear();
            List<ItemStack> manuallyDropped = new ArrayList<>();
            for (int slot = 0; slot < victim.getInventory().getSize(); slot++) {
                ItemStack stack = victim.getInventory().getItem(slot);
                MaceRecord record = tracker.recordForStack(stack);
                if (record == null || !record.isActive()) continue;
                victim.getInventory().setItem(slot, null);
                tracker.removePresence(record.maceUuid);
                manuallyDropped.add(stack.clone());
            }
            for (ItemStack stack : manuallyDropped) {
                MaceRecord record = tracker.recordForStack(stack);
                if (record == null || !record.isActive()) continue;
                if (voidDeath && cfg.death.preventVoidSpiteDrop) {
                    handleVoidDeathMace(victim, record, stack, cfg);
                } else {
                    victim.getWorld().dropItemNaturally(victim.getLocation(), stack);
                }
            }
            return;
        }

        // Normal drop path: the server will spawn event.getDrops() after this event. The victim's
        // inventory still holds the maces while those Item entities spawn, so retire the PLAYER_INV
        // presence first — otherwise the death drop would look like a duplicate UUID.
        if (voidDeath && cfg.death.preventVoidSpiteDrop) {
            List<ItemStack> voidMaces = new ArrayList<>();
            event.getDrops().removeIf(stack -> {
                MaceRecord record = tracker.recordForStack(stack);
                if (record != null && record.isActive()) {
                    voidMaces.add(stack.clone());
                    // Bounced/transferred maces get a fresh presence from ItemSpawn or the attacker scan.
                    tracker.removePresence(record.maceUuid);
                    return true;
                }
                return false;
            });
            for (ItemStack stack : voidMaces) {
                MaceRecord record = tracker.recordForStack(stack);
                if (record != null && record.isActive()) handleVoidDeathMace(victim, record, stack, cfg);
            }
            return;
        }
        for (MaceRecord record : records.values()) {
            tracker.removePresence(record.maceUuid);
        }
    }

    private void handleVoidDeathMace(Player victim, MaceRecord record, ItemStack stack, ActiveMacesConfig cfg) {
        Player attacker = cfg.death.voidSpiteMode == VoidSpiteMode.TRANSFER_OR_BOUNCE
                ? plugin.combatTagger().lastAttacker(victim, 15) : null;
        if (attacker != null && attacker.isOnline() && !attacker.getUniqueId().equals(victim.getUniqueId())) {
            ItemStack saved = stack.clone();
            record.holderUuid = attacker.getUniqueId().toString();
            record.holderName = attacker.getName();
            record.locationType = dev.activemaces.data.LocationType.PLAYER_INV;
            record.lastWorld = attacker.getWorld().getName();
            record.lastX = attacker.getLocation().getX();
            record.lastY = attacker.getLocation().getY();
            record.lastZ = attacker.getLocation().getZ();
            record.lastSeenAt = System.currentTimeMillis();
            record.killStreak = 0;
            plugin.database().saveMace(record);
            plugin.database().addAudit("VOID_SPITE_TRANSFER", victim.getName(), record.maceUuid,
                    "Serial #" + record.serialNumber + " transferred to last attacker " + attacker.getName() + " on void death");
            MaceTracker.giveOrDrop(attacker, saved);
            plugin.scarcity().dispatchStolenOnKill(record, attacker, victim.getName(), "caught from the void");
            if (plugin.effectsBounty() != null) plugin.effectsBounty().onOwnershipTransfer(record, victim.getName(), attacker, "void spite");
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (attacker.isOnline()) tracker.scanPlayer(attacker, false);
            });
            attacker.playSound(attacker.getLocation(), "minecraft:entity.player.levelup", SoundCategory.MASTER, 0.8f, 1.2f);
            return;
        }

        Location safe = Locations.findSafeLocation(victim.getLocation(), 24);
        if (safe == null) {
            record.killStreak = 0;
            plugin.scarcity().markDestroyed(record, "void_no_safe_location", victim.getName(), true);
            return;
        }
        Location target = safe;
        plugin.database().addAudit("VOID_SPITE_BOUNCE", victim.getName(), record.maceUuid,
                "Serial #" + record.serialNumber + " bounced out of the void to " + target.getWorld().getName() + " " + target.getBlockX() + "," + target.getBlockY() + "," + target.getBlockZ());
        target.getWorld().dropItemNaturally(target, stack.clone());
        victim.sendActionBar(Text.parse(cfg.prefix + "<yellow>Void spite blocked — your mace bounced to solid ground.</yellow>"));
        if (!Bukkit.getOnlinePlayers().isEmpty()) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.equals(victim)) continue;
                online.sendMessage(Text.parse(cfg.prefix + "<gold>" + Text.safe(victim.getName()) + "</gold><gray>'s Mace bounced safely out of the void!</gray>"));
            }
        }
    }

    private void giveMacesToKiller(Player victim, Player killer, PlayerDeathEvent event, Map<String, MaceRecord> records, ActiveMacesConfig cfg) {
        event.getDrops().removeIf(stack -> tracker.isTrackedMace(stack));
        int moved = 0;
        for (MaceRecord record : records.values()) {
            if (!record.isActive()) continue;
            ItemStack extracted = tracker.extractMace(record);
            if (extracted == null) extracted = tracker.createMaceItem(record);
            if (record.pendingStrip) {
                extracted.removeEnchantments();
                record.claims.clear();
                record.pendingStrip = false;
            }
            tracker.applyAesthetics(extracted, record);
            record.holderUuid = killer.getUniqueId().toString();
            record.holderName = killer.getName();
            record.locationType = dev.activemaces.data.LocationType.PLAYER_INV;
            record.lastWorld = killer.getWorld().getName();
            record.lastX = killer.getLocation().getX();
            record.lastY = killer.getLocation().getY();
            record.lastZ = killer.getLocation().getZ();
            record.lastSeenAt = System.currentTimeMillis();
            record.killStreak = 0;
            plugin.database().saveMace(record);
            MaceTracker.giveOrDrop(killer, extracted);
            plugin.database().addAudit("STOLEN_ON_KILL", killer.getName(), record.maceUuid,
                    "Serial #" + record.serialNumber + " went directly from " + victim.getName() + " to killer " + killer.getName());
            plugin.scarcity().dispatchStolenOnKill(record, killer, victim.getName(), "stolen on kill");
            if (plugin.effectsBounty() != null) plugin.effectsBounty().onOwnershipTransfer(record, victim.getName(), killer, "kill");
            moved++;
        }
        if (moved > 0) {
            final int count = moved;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (killer.isOnline()) {
                    tracker.scanPlayer(killer, false);
                    killer.sendActionBar(Text.parse(cfg.prefix + "<gold>You took " + count + " Active Mace" + (count == 1 ? "" : "s") + " from " + Text.safe(victim.getName()) + "!</gold>"));
                }
            });
        }
    }
}
