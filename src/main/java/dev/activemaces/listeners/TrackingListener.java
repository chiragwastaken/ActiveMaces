package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Locations;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lazy-revocation hooks, duplicate detection scans, dropped-mace physics and lifecycle events.
 */
public final class TrackingListener implements Listener {

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;

    public TrackingListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            tracker.scanPlayer(player, true);
            if (plugin.effectsBounty() != null) plugin.effectsBounty().handleHolderJoin(player);
        }, 3L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        ActiveMacesConfig cfg = plugin.config().get();
        if (plugin.chatInput() != null) plugin.chatInput().clearPending(player);
        if (plugin.guiManager() != null) plugin.guiManager().handleQuit(player);
        if (plugin.recipeRitual() != null) plugin.recipeRitual().handlePlayerQuit(player);
        if (plugin.effectsBounty() != null) plugin.effectsBounty().handleHolderLeave(player);

        if (cfg.death.combatLogDropEnabled && plugin.combatTagger().isTagged(player, cfg.death.combatTagSeconds)
                && tracker.isCarryingActiveMace(player)) {
            dropCombatLogMaces(player, cfg);
        }
        tracker.handlePlayerQuit(player);
        if (plugin.combat() != null) plugin.combat().handleQuit(player);
    }

    private void dropCombatLogMaces(Player player, ActiveMacesConfig cfg) {
        Location dropLocation = player.getLocation();
        Player attacker = plugin.combatTagger().lastAttacker(player, 15);
        if (Locations.isInVoid(dropLocation) || Locations.isNearVoid(dropLocation) || dropLocation.getY() < player.getWorld().getMinHeight() + 2) {
            if (attacker != null && attacker.isOnline()) {
                dropLocation = attacker.getLocation();
            } else {
                Location safe = Locations.findSafeLocation(dropLocation, 24);
                if (safe != null) dropLocation = safe;
            }
        }
        int dropped = 0;
        if (dropLocation.getWorld() == null) dropLocation = player.getLocation();
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!tracker.isActiveTrackedMace(stack)) continue;
            ItemStack drop = stack.clone();
            player.getInventory().setItem(slot, null);
            dropLocation.getWorld().dropItemNaturally(dropLocation, drop);
            dropped++;
        }
        if (dropped > 0) {
            plugin.database().addAudit("COMBAT_LOG_DROP", player.getName(), null,
                    "Dropped " + dropped + " carried Active Mace(s) on combat-log disconnect at "
                            + dropLocation.getWorld().getName() + " " + dropLocation.getBlockX() + "," + dropLocation.getBlockY() + "," + dropLocation.getBlockZ());
            if (attacker != null && attacker.isOnline()) {
                attacker.sendMessage(Text.parse(cfg.prefix + "<gold>" + Text.safe(player.getName()) + "</gold> <gray>combat-logged! Their Active Mace dropped at your location.</gray>"));
            }
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.equals(player)) continue;
                online.playSound(online.getLocation(), "minecraft:entity.item.break", SoundCategory.MASTER, 0.8f, 0.8f);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Inventory top = event.getInventory();
        if (dev.activemaces.storage.StorageRestrictionManager.isPluginGui(top)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) tracker.scanOpenInventory(player, top);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        // CraftItemEvent extends InventoryClickEvent: crafted maces are adopted by CraftingListener on its own schedule.
        if (event instanceof org.bukkit.event.inventory.CraftItemEvent) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (dev.activemaces.storage.StorageRestrictionManager.isPluginGui(top)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            tracker.scanOpenInventory(player, top);
            tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (dev.activemaces.storage.StorageRestrictionManager.isPluginGui(top)) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            tracker.scanOpenInventory(player, top);
            tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (dev.activemaces.storage.StorageRestrictionManager.isPluginGui(event.getInventory())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        ItemStack stack = item.getItemStack();
        if (!(event.getEntity() instanceof Player player)) {
            if (plugin.storage() != null) plugin.storage().handleMobPickup(event);
            return;
        }
        if (!tracker.isMace(stack)) return;
        String uuid = tracker.trackedUuid(stack);
        if (uuid == null) return;
        MaceRecord record = tracker.record(uuid);
        if (record == null) return;
        if (!record.isActive()) {
            event.setCancelled(true);
            tracker.handleDroppedItemEntity(item);
            return;
        }
        ActiveMacesConfig cfg = plugin.config().get();
        if (tracker.isPickupBlocked(item, player)) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>You cannot pick up this mace for another "
                    + Text.number(tracker.pickupCooldownRemainingMillis(item, player) / 1000.0) + "s.</red>"));
            return;
        }
        boolean alreadyOwner = player.getUniqueId().toString().equals(record.holderUuid);
        if (!alreadyOwner && !plugin.scarcity().canBypass(player)) {
            int max = cfg.scarcity.maxPerPlayer;
            if (max >= 0 && tracker.countActiveOwnedBy(player.getUniqueId()) >= max) {
                event.setCancelled(true);
                player.sendActionBar(Text.parse(cfg.prefix + "<red>You can only hold " + max + " Active Mace" + (max == 1 ? "" : "s") + " at once.</red>"));
                return;
            }
            if (plugin.scarcity().isAscensionLocked() && !record.claims.contains(dev.activemaces.config.MaceEnchant.DENSITY)
                    && !record.claims.contains(dev.activemaces.config.MaceEnchant.BREACH)) {
                // A non-legendary mace can only exist through an admin bypass; still allow recovery by staff with bypass only.
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickupAccepted(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Item item = event.getItem();
        MaceRecord record = tracker.recordForStack(item.getItemStack());
        if (record == null || !record.isActive()) return;
        tracker.acceptPickup(player, item, record);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) tracker.scanPlayer(player, false);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        Item drop = event.getItemDrop();
        ItemStack stack = drop.getItemStack();
        if (!tracker.isActiveTrackedMace(stack)) return;
        MaceRecord record = tracker.recordForStack(stack);
        if (record == null) return;
        ActiveMacesConfig cfg = plugin.config().get();
        if (cfg.death.droppedMacePickupCooldownSeconds > 0) {
            tracker.blockPickup(drop, player, cfg.death.droppedMacePickupCooldownSeconds);
        }

        Location location = player.getLocation();
        boolean nearVoid = cfg.death.preventVoidSpiteDrop
                && (Locations.isInVoid(location) || Locations.isNearVoid(location) || location.getY() < player.getWorld().getMinHeight() + 1);
        if (nearVoid) {
            // PlayerDropItemEvent cancellation returns the dropped stack to the player's inventory
            // (or cursor) on Paper. Resolve on the next tick after removing that returned copy so the
            // mace is transferred/bounced exactly once with no duplication.
            event.setCancelled(true);
            ItemStack saved = stack.clone();
            Player attacker = cfg.death.voidSpiteMode == dev.activemaces.config.ConfigEnums.VoidSpiteMode.TRANSFER_OR_BOUNCE
                    ? plugin.combatTagger().lastAttacker(player, 15) : null;
            if (attacker != null && attacker.getUniqueId().equals(player.getUniqueId())) attacker = null;
            Location safe = attacker == null ? Locations.findSafeLocation(location, 24) : null;
            final Player resolvedAttacker = attacker;
            final Location resolvedSafe = safe;
            Bukkit.getScheduler().runTask(plugin, () -> {
                tracker.removeTrackedMaceFromPlayer(player, record.maceUuid);
                if (resolvedAttacker != null && resolvedAttacker.isOnline() && !resolvedAttacker.getUniqueId().equals(player.getUniqueId())) {
                    MaceTracker.giveOrDrop(resolvedAttacker, saved);
                    plugin.database().addAudit("VOID_SPITE_TRANSFER", player.getName(), record.maceUuid,
                            "Serial #" + record.serialNumber + " transferred to last attacker " + resolvedAttacker.getName() + " after a void spite drop");
                    plugin.scarcity().dispatchStolenOnKill(record, resolvedAttacker, player.getName(), "caught from the void");
                    if (resolvedAttacker.isOnline()) tracker.scanPlayer(resolvedAttacker, false);
                    if (player.isOnline()) {
                        player.sendActionBar(Text.parse(cfg.prefix + "<red>Void spite blocked — your mace went to your last attacker.</red>"));
                    }
                } else if (resolvedSafe != null) {
                    Item bounced = resolvedSafe.getWorld().dropItemNaturally(resolvedSafe, saved);
                    tracker.blockPickup(bounced, player, cfg.death.droppedMacePickupCooldownSeconds);
                    plugin.database().addAudit("VOID_SPITE_BOUNCE", player.getName(), record.maceUuid,
                            "Serial #" + record.serialNumber + " bounced to " + resolvedSafe.getWorld().getName() + " " + resolvedSafe.getBlockX() + "," + resolvedSafe.getBlockY() + "," + resolvedSafe.getBlockZ());
                    if (player.isOnline()) {
                        player.sendActionBar(Text.parse(cfg.prefix + "<yellow>Void spite blocked — your mace bounced to solid ground.</yellow>"));
                    }
                } else {
                    plugin.scarcity().markDestroyed(record, "void", player.getName(), true);
                }
            });
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!drop.isDead()) {
                MaceRecord latest = tracker.record(record.maceUuid);
                if (latest != null && latest.isActive()) tracker.applyDroppedSettings(drop, latest);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        var chunk = event.getChunk();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (chunk.isLoaded()) tracker.scanChunk(chunk);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (event.isCancelled()) return;
        if (tracker.handleItemSpawn(event)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemDamage(EntityDamageEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getEntity() instanceof Item item)) return;
        ItemStack stack = item.getItemStack();
        MaceRecord record = tracker.recordForStack(stack);
        if (record == null || !record.isActive()) return;
        ActiveMacesConfig cfg = plugin.config().get();
        EntityDamageEvent.DamageCause cause = event.getCause();

        if (cause == EntityDamageEvent.DamageCause.VOID) {
            if (!cfg.death.preventVoidSpiteDrop) {
                plugin.scarcity().markDestroyed(record, "void", "WORLD", true);
                return;
            }
            event.setCancelled(true);
            Location safe = Locations.findSafeLocation(item.getLocation(), 24);
            if (safe == null) {
                plugin.scarcity().markDestroyed(record, "void_no_safe_location", "WORLD", true);
                item.remove();
                return;
            }
            item.teleport(safe);
            item.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
            tracker.applyDroppedSettings(item, record);
            plugin.database().addAudit("VOID_BOUNCE", "WORLD", record.maceUuid,
                    "Serial #" + record.serialNumber + " bounced out of the void to " + safe.getWorld().getName() + " " + safe.getBlockX() + "," + safe.getBlockY() + "," + safe.getBlockZ());
            return;
        }

        boolean fireLike = cause == EntityDamageEvent.DamageCause.FIRE || cause == EntityDamageEvent.DamageCause.FIRE_TICK
                || cause == EntityDamageEvent.DamageCause.LAVA || cause == EntityDamageEvent.DamageCause.HOT_FLOOR;
        boolean explosive = cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION || cause == EntityDamageEvent.DamageCause.ENTITY_EXPLOSION;
        boolean cactus = cause == EntityDamageEvent.DamageCause.CONTACT;
        if (!fireLike && !explosive && !cactus) return;

        if (cfg.death.droppedMaceFireLavaImmune) {
            event.setCancelled(true);
            return;
        }
        if (event.getFinalDamage() >= item.getHealth()) {
            plugin.scarcity().markDestroyed(record, cause.name().toLowerCase(), "WORLD", true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemDespawn(ItemDespawnEvent event) {
        Item item = event.getEntity();
        if (!tracker.isMace(item.getItemStack())) return;
        MaceRecord record = tracker.recordForStack(item.getItemStack());
        if (record == null || !record.isActive()) return;
        // Active dropped maces are managed by the custom despawn timer, never vanilla's 5 minute clock.
        event.setCancelled(true);
        tracker.handleDroppedItemEntity(item);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemBreak(PlayerItemBreakEvent event) {
        MaceRecord record = tracker.recordForStack(event.getBrokenItem());
        if (record == null || !record.isActive()) return;
        plugin.scarcity().markDestroyed(record, "item_break", event.getPlayer().getName(), true);
    }
}
