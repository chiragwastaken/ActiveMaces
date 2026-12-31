package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;

public final class StorageListener implements Listener {

    private final ActiveMacesPlugin plugin;

    public StorageListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onOpen(InventoryOpenEvent event) {
        plugin.storage().handleOpen(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (plugin.combat() != null) plugin.combat().handleOffhandClick(event);
        if (!event.isCancelled()) plugin.storage().handleClick(event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (plugin.combat() != null) plugin.combat().handleOffhandDrag(event);
        if (!event.isCancelled()) plugin.storage().handleDrag(event);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMoveItem(InventoryMoveItemEvent event) {
        plugin.storage().handleMoveItem(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        // RIGHT_CLICK_AIR reports isCancelled() == true because no block was clicked, so use
        // useInteractedBlock()/useItemInHand() instead of ignoreCancelled/isCancelled here.
        if (event.useInteractedBlock() != Event.Result.DENY) {
            plugin.storage().handleInteract(event);
        }
        if (plugin.combat() != null) plugin.combat().handleWindCharge(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        plugin.storage().handleInteractEntity(event);
        if (event.isCancelled()) return;
        // Frames and armor stands can receive/take a mace when their toggle allows storage:
        // rescan them on the next tick so the tracker's location and presence stay accurate.
        if (event.getRightClicked() instanceof org.bukkit.entity.ItemFrame frame) {
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> plugin.tracker().scanFrame(frame));
        } else if (event.getRightClicked() instanceof org.bukkit.entity.ArmorStand stand) {
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> plugin.tracker().scanArmorStand(stand));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        plugin.storage().handleBlockPlace(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCrafterCraft(CrafterCraftEvent event) {
        plugin.storage().handleCrafter(event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        plugin.storage().handleCommand(event);
    }
}
