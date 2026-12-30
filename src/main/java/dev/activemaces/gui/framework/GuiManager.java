package dev.activemaces.gui.framework;

import dev.activemaces.ActiveMacesPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Opens menus, owns the click/drag/close listener and guarantees GUI items can never be removed.
 */
public final class GuiManager implements Listener {

    private final ActiveMacesPlugin plugin;
    private final Map<UUID, AbstractDoubleChestMenu> openMenus = new ConcurrentHashMap<>();

    public GuiManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, AbstractDoubleChestMenu menu) {
        if (player == null || menu == null || !player.isOnline()) return;
        openMenus.put(player.getUniqueId(), menu);
        menu.render();
        player.openInventory(menu.getInventory());
        menu.onOpen(player);
        GuiSounds.open(player);
    }

    public AbstractDoubleChestMenu getOpenMenu(Player player) {
        if (player == null) return null;
        AbstractDoubleChestMenu menu = openMenus.get(player.getUniqueId());
        if (menu == null) return null;
        InventoryHolder holder = player.getOpenInventory().getTopInventory().getHolder();
        if (holder != menu) {
            openMenus.remove(player.getUniqueId(), menu);
            return null;
        }
        return menu;
    }

    public void refreshOpenMenus() {
        for (AbstractDoubleChestMenu menu : openMenus.values()) {
            Player player = menu.viewer();
            if (player != null && player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == menu) {
                menu.refresh();
            }
        }
    }

    public void handleQuit(Player player) {
        if (player != null) openMenus.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof AbstractDoubleChestMenu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != top) return;
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0 || rawSlot >= AbstractDoubleChestMenu.SIZE) return;
        menu.handleClick(new ClickContext(player, menu, event.getClick(), rawSlot, event));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof AbstractDoubleChestMenu menu)) return;
        try {
            menu.handleDrag(event);
        } finally {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof AbstractDoubleChestMenu menu)) return;
        openMenus.remove(event.getPlayer().getUniqueId(), menu);
        if (event.getPlayer() instanceof Player player) {
            menu.onClose(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        openMenus.remove(event.getPlayer().getUniqueId());
    }
}
