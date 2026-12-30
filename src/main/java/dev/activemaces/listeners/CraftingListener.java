package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.ItemStack;

public final class CraftingListener implements Listener {

    private final ActiveMacesPlugin plugin;

    public CraftingListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareItemCraftEvent event) {
        ItemStack result = event.getInventory().getResult();
        if (result == null || result.getType() != Material.MACE) return;
        if (!(event.getView().getPlayer() instanceof Player player)) return;
        ActiveMacesConfig cfg = plugin.config().get();

        if (isCraftingWorldDisabled(player, cfg)) {
            event.getInventory().setResult(null);
            return;
        }
        if (plugin.recipeRitual().isRitualActive(player)) {
            event.getInventory().setResult(null);
            return;
        }
        ScarcityEngine.CraftCheck check = plugin.scarcity().canCraftNewMace(player);
        if (!check.allowed()) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCraftHigh(CraftItemEvent event) {
        ItemStack result = event.getCurrentItem();
        if (result == null || result.getType() != Material.MACE) return;
        if (!(event.getView().getPlayer() instanceof Player player)) return;
        ActiveMacesConfig cfg = plugin.config().get();

        if (isCraftingWorldDisabled(player, cfg)) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>Mace crafting is disabled in this world.</red>"));
            return;
        }

        if (cfg.acquisition.forgingRitual.enabled) {
            plugin.recipeRitual().beginRitual(player, event);
            return;
        }

        if (event.isShiftClick() && cfg.scarcity.enforceOneByOneCrafting) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>Mace crafting must be done one at a time (shift-click is blocked).</red>"));
            player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.8f, 0.6f);
            return;
        }

        ScarcityEngine.CraftCheck check = plugin.scarcity().canCraftNewMace(player);
        if (!check.allowed()) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>" + Text.safe(check.reason()) + "</red>"));
            player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.8f, 0.6f);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraftMonitor(CraftItemEvent event) {
        ItemStack result = event.getCurrentItem();
        if (result == null || result.getType() != Material.MACE) return;
        if (!(event.getView().getPlayer() instanceof Player player)) return;
        if (plugin.config().get().acquisition.forgingRitual.enabled) return; // handled/cancelled by the ritual flow
        plugin.scarcity().reserveCraft(player);
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (player.isOnline()) {
                    plugin.scarcity().adoptCraftedMaces(player);
                    plugin.tracker().scanPlayer(player, false);
                }
            } finally {
                plugin.scarcity().releaseCraft(player);
            }
        });
    }

    private boolean isCraftingWorldDisabled(Player player, ActiveMacesConfig cfg) {
        for (String world : cfg.combat.disabledCraftingWorlds) {
            if (world != null && world.equalsIgnoreCase(player.getWorld().getName())) return true;
        }
        return false;
    }
}
