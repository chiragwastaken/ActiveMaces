package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Heavy Core cap, Ominous Vault Heavy Core chance override and vault fallback rewards.
 */
public final class VaultListener implements Listener {

    private final ActiveMacesPlugin plugin;
    private long cachedCountAt;
    private int cachedCount;

    public VaultListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public void invalidateCache() {
        cachedCountAt = 0L;
    }

    private int heavyCoreCountCached() {
        long now = System.currentTimeMillis();
        if (now - cachedCountAt < 1200L) return cachedCount;
        cachedCount = countHeavyCores();
        cachedCountAt = now;
        return cachedCount;
    }

    public int countHeavyCores() {
        int count = 0;
        Set<Inventory> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Player player : Bukkit.getOnlinePlayers()) {
            count += countIn(player.getInventory());
            count += countIn(player.getEnderChest());
            ItemStack cursor = player.getItemOnCursor();
            if (cursor != null && cursor.getType() == Material.HEAVY_CORE) count += cursor.getAmount();
        }
        for (World world : Bukkit.getWorlds()) {
            for (Item item : world.getEntitiesByClass(Item.class)) {
                if (item.getItemStack().getType() == Material.HEAVY_CORE) count += item.getItemStack().getAmount();
            }
            for (Chunk chunk : world.getLoadedChunks()) {
                for (BlockState state : chunk.getTileEntities()) {
                    if (state instanceof InventoryHolder holder) {
                        Inventory inventory = holder.getInventory();
                        if (inventory != null && visited.add(inventory)) count += countIn(inventory);
                    }
                }
            }
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Player || !(entity instanceof InventoryHolder holder)) continue;
                try {
                    Inventory inventory = holder.getInventory();
                    if (inventory != null && visited.add(inventory)) count += countIn(inventory);
                } catch (Exception ignored) {
                }
            }
        }
        return count;
    }

    private static int countIn(Inventory inventory) {
        int count = 0;
        if (inventory == null) return 0;
        for (ItemStack stack : inventory.getContents()) {
            if (stack != null && stack.getType() == Material.HEAVY_CORE) count += stack.getAmount();
        }
        return count;
    }

    private boolean isCapped(ActiveMacesConfig cfg) {
        int cap = cfg.acquisition.heavyCoreMaxCap;
        if (cap < 0) return false;
        return heavyCoreCountCached() >= cap;
    }

    private ItemStack fallbackItem(ActiveMacesConfig cfg) {
        String raw = cfg.acquisition.vaultFallbackReward;
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("NONE")) return null;
        String[] parts = raw.trim().split(":");
        Material material = Material.matchMaterial(parts[0].trim().toUpperCase(Locale.ROOT));
        if (material == null || material.isAir() || material == Material.HEAVY_CORE) material = Material.DIAMOND;
        int amount = 1;
        if (parts.length > 1) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(parts[1].trim())));
            } catch (NumberFormatException ignored) {
            }
        }
        return new ItemStack(material, amount);
    }

    private boolean isVaultLoot(LootGenerateEvent event) {
        String key = event.getLootTable() == null || event.getLootTable().getKey() == null ? "" : event.getLootTable().getKey().toString().toLowerCase(Locale.ROOT);
        if (key.contains("trial_chambers/reward") || key.contains("vault")) return true;
        return event.getInventoryHolder() != null && event.getInventoryHolder().getClass().getName().toLowerCase(Locale.ROOT).contains("vault");
    }

    private boolean isOminousLoot(LootGenerateEvent event) {
        String key = event.getLootTable() == null || event.getLootTable().getKey() == null ? "" : event.getLootTable().getKey().toString().toLowerCase(Locale.ROOT);
        return key.contains("ominous");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        if (!isVaultLoot(event)) return;
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Acquisition acq = cfg.acquisition;
        List<ItemStack> loot = new ArrayList<>(event.getLoot());
        boolean ominous = isOminousLoot(event);
        boolean capped = isCapped(cfg);
        ItemStack fallback = fallbackItem(cfg);

        // Ominous vault Heavy Core chance override.
        if (ominous && acq.ominousVaultHeavyCoreChanceOverride >= 0) {
            double chance = Math.max(0.0, Math.min(1.0, acq.ominousVaultHeavyCoreChanceOverride));
            boolean roll = ThreadLocalRandomCurrent() < chance;
            boolean hasHeavy = loot.stream().anyMatch(stack -> stack != null && stack.getType() == Material.HEAVY_CORE);
            if (!roll) {
                loot.removeIf(stack -> stack != null && stack.getType() == Material.HEAVY_CORE);
            } else if (!hasHeavy) {
                loot.add(new ItemStack(Material.HEAVY_CORE, 1));
            }
        }

        // Heavy Core cap / fallback replacement. Capped Heavy Cores are always removed,
        // including when the fallback reward is configured as NONE.
        if (capped && acq.blockHeavyCoreVaultDropWhenCapped) {
            List<ItemStack> replacement = new ArrayList<>();
            for (ItemStack stack : loot) {
                if (stack != null && stack.getType() == Material.HEAVY_CORE && fallback != null) {
                    replacement.add(fallback.clone());
                }
            }
            loot.removeIf(stack -> stack != null && stack.getType() == Material.HEAVY_CORE);
            loot.addAll(replacement);
        }
        event.setLoot(loot);
    }

    private static double ThreadLocalRandomCurrent() {
        return java.util.concurrent.ThreadLocalRandom.current().nextDouble();
    }

    /**
     * Dynamically registered for servers that ship {@code VaultDisplayItemEvent} (added after 1.21).
     * Invoked through reflection so this class still loads on the oldest supported 1.21 builds.
     */
    public void handleVaultDisplay(Event rawEvent) {
        try {
            Object displayObject = rawEvent.getClass().getMethod("getDisplayItem").invoke(rawEvent);
            if (!(displayObject instanceof ItemStack display) || display.getType() != Material.HEAVY_CORE) return;
            ActiveMacesConfig cfg = plugin.config().get();
            ActiveMacesConfig.Acquisition acq = cfg.acquisition;
            boolean ominous = false;
            try {
                Object block = rawEvent.getClass().getMethod("getBlock").invoke(rawEvent);
                if (block != null) {
                    Object blockData = block.getClass().getMethod("getBlockData").invoke(block);
                    if (blockData != null) {
                        ominous = (Boolean) blockData.getClass().getMethod("isOminous").invoke(blockData);
                    }
                }
            } catch (Throwable ignored) {
            }
            boolean hide = isCapped(cfg) && acq.blockHeavyCoreVaultDropWhenCapped;
            if (ominous && acq.ominousVaultHeavyCoreChanceOverride >= 0) {
                double chance = Math.max(0.0, Math.min(1.0, acq.ominousVaultHeavyCoreChanceOverride));
                if (acq.ominousVaultHeavyCoreChanceOverride == 0.0 || ThreadLocalRandomCurrent() >= chance) hide = true;
            }
            if (hide) {
                ItemStack fallback = fallbackItem(cfg);
                rawEvent.getClass().getMethod("setDisplayItem", ItemStack.class).invoke(rawEvent, (Object) fallback);
            }
        } catch (Throwable ignored) {
            // Display mirroring is best-effort; real loot is enforced in LootGenerateEvent.
        }
    }
}
