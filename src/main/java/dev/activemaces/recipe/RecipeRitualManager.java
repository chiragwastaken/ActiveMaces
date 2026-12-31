package dev.activemaces.recipe;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Handles the live-editable 3×3 recipe registration, vanilla recipe toggling and the optional
 * timed Forging Ritual with ingredient escrow, broadcasts and cancellation refunds.
 */
public final class RecipeRitualManager {

    private static final class ActiveRitual {
        final UUID playerUuid;
        final String playerName;
        final Location location;
        final long endsAt;
        final int durationSeconds;
        final List<ItemStack> escrowedIngredients = new ArrayList<>();
        BukkitTask task;
        int ticks;

        ActiveRitual(Player player, Location location, int durationSeconds) {
            this.playerUuid = player.getUniqueId();
            this.playerName = player.getName();
            this.location = location.clone();
            this.durationSeconds = durationSeconds;
            this.endsAt = System.currentTimeMillis() + durationSeconds * 1000L;
        }
    }

    private final ActiveMacesPlugin plugin;
    private final NamespacedKey customKey;
    private final NamespacedKey vanillaKey;
    private final Map<UUID, ActiveRitual> rituals = new HashMap<>();
    private boolean vanillaRemoved;

    public RecipeRitualManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.customKey = new NamespacedKey(plugin, "custom_mace");
        this.vanillaKey = NamespacedKey.minecraft("mace");
    }

    // ------------------------------------------------------------------
    // Recipe registration
    // ------------------------------------------------------------------

    public void applyRecipeConfiguration() {
        ActiveMacesConfig cfg = plugin.config().get();
        Bukkit.removeRecipe(customKey);

        if (cfg.acquisition.disableVanillaRecipe) {
            Recipe existing = Bukkit.getRecipe(vanillaKey);
            if (existing != null) {
                vanillaRemoved = Bukkit.removeRecipe(vanillaKey);
                if (!vanillaRemoved) {
                    plugin.getLogger().warning("Could not remove the vanilla mace recipe (minecraft:mace). Is another plugin managing it?");
                }
            }
        } else if (vanillaRemoved || Bukkit.getRecipe(vanillaKey) == null) {
            restoreVanillaRecipe();
        }

        if (cfg.acquisition.customRecipeEnabled) {
            registerCustomRecipe(cfg.acquisition.customRecipeGrid);
        }
    }

    private void restoreVanillaRecipe() {
        try {
            if (Bukkit.getRecipe(vanillaKey) != null) return;
            ShapedRecipe recipe = new ShapedRecipe(vanillaKey, new ItemStack(Material.MACE));
            recipe.shape(" A ", " B ");
            recipe.setIngredient('A', Material.HEAVY_CORE);
            recipe.setIngredient('B', Material.BREEZE_ROD);
            Bukkit.addRecipe(recipe);
            vanillaRemoved = false;
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not restore the vanilla mace recipe: " + exception.getMessage());
        }
    }

    private void registerCustomRecipe(List<String> grid) {
        if (grid == null || grid.size() < 9) {
            plugin.getLogger().warning("Custom mace recipe grid is incomplete; skipping registration.");
            return;
        }
        Material[][] cells = new Material[3][3];
        for (int index = 0; index < 9; index++) {
            String raw = grid.get(index);
            Material material = materialOrNull(raw);
            cells[index / 3][index % 3] = material;
        }
        int minRow = 3, maxRow = -1, minCol = 3, maxCol = -1;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                if (cells[row][col] != null) {
                    minRow = Math.min(minRow, row);
                    maxRow = Math.max(maxRow, row);
                    minCol = Math.min(minCol, col);
                    maxCol = Math.max(maxCol, col);
                }
            }
        }
        if (maxRow < 0) {
            plugin.getLogger().warning("Custom mace recipe is empty; skipping registration.");
            return;
        }
        Map<Material, Character> symbols = new LinkedHashMap<>();
        char next = 'A';
        for (int row = minRow; row <= maxRow; row++) {
            for (int col = minCol; col <= maxCol; col++) {
                Material material = cells[row][col];
                if (material != null && !symbols.containsKey(material)) {
                    symbols.put(material, next++);
                    if (next > 'Z') break;
                }
            }
        }
        int height = maxRow - minRow + 1;
        int width = maxCol - minCol + 1;
        String[] shape = new String[height];
        for (int row = 0; row < height; row++) {
            StringBuilder line = new StringBuilder();
            for (int col = 0; col < width; col++) {
                Material material = cells[minRow + row][minCol + col];
                line.append(material == null ? ' ' : symbols.get(material));
            }
            shape[row] = line.toString();
        }
        try {
            ShapedRecipe recipe = new ShapedRecipe(customKey, new ItemStack(Material.MACE));
            recipe.shape(shape);
            for (Map.Entry<Material, Character> entry : symbols.entrySet()) {
                recipe.setIngredient(entry.getValue(), entry.getKey());
            }
            Bukkit.addRecipe(recipe);
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not register the custom mace recipe: " + exception.getMessage());
        }
    }

    public static Material materialOrNull(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.equalsIgnoreCase("EMPTY") || trimmed.equalsIgnoreCase("AIR")) return null;
        Material material = Material.matchMaterial(trimmed);
        if (material == null || material.isAir()) return null;
        return material;
    }

    public List<String> vanillaGrid() {
        return new ArrayList<>(List.of(
                "EMPTY", "EMPTY", "EMPTY",
                "EMPTY", "HEAVY_CORE", "EMPTY",
                "EMPTY", "BREEZE_ROD", "EMPTY"
        ));
    }

    public void shutdown() {
        Bukkit.removeRecipe(customKey);
        if (vanillaRemoved) restoreVanillaRecipe();
        for (ActiveRitual ritual : new ArrayList<>(rituals.values())) {
            cancelRitualInternal(ritual, "plugin shutdown", true, false);
        }
        rituals.clear();
    }

    // ------------------------------------------------------------------
    // Forging ritual
    // ------------------------------------------------------------------

    public boolean isRitualActive(Player player) {
        return player != null && rituals.containsKey(player.getUniqueId());
    }

    public int activeRitualCount() {
        return rituals.size();
    }

    /**
     * Starts a ritual for a mace craft. Consumes one of each matrix ingredient into escrow and
     * cancels the vanilla craft event. Returns true when the ritual was started.
     */
    public boolean beginRitual(Player player, CraftItemEvent event) {
        ActiveMacesConfig cfg = plugin.config().get();
        CraftingInventory craft = event.getInventory();
        if (craft == null || event.getRecipe() == null) return false;
        ItemStack result = craft.getResult();
        if (result == null || result.getType() != Material.MACE) return false;
        if (rituals.containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>You already have a forging ritual in progress.</red>"));
            return true;
        }
        ScarcityEngine.CraftCheck check = plugin.scarcity().canCraftNewMace(player);
        if (!check.allowed()) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>" + Text.safe(check.reason()) + "</red>"));
            player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.8f, 0.6f);
            return true;
        }

        ItemStack[] matrix = craft.getMatrix();
        List<ItemStack> ingredients = new ArrayList<>();
        for (int index = 0; index < matrix.length; index++) {
            ItemStack item = matrix[index];
            if (item == null || item.getType().isAir()) continue;
            ingredients.add(item.clone());
            ItemStack remainder = item.clone();
            remainder.setAmount(item.getAmount() - 1);
            craft.setItem(index + 1, remainder.getAmount() <= 0 ? null : remainder);
        }
        if (ingredients.isEmpty()) return false;

        event.setCancelled(true);

        Location location = craft.getLocation();
        if (location == null || location.getWorld() == null) location = player.getLocation();
        int duration = Math.max(1, cfg.acquisition.forgingRitual.durationSeconds);
        ActiveRitual ritual = new ActiveRitual(player, location, duration);
        for (ItemStack ingredient : ingredients) {
            ItemStack one = ingredient.clone();
            one.setAmount(1);
            ritual.escrowedIngredients.add(one);
        }
        rituals.put(player.getUniqueId(), ritual);

        plugin.database().addAudit("RITUAL_STARTED", player.getName(), null,
                "Forging ritual at " + location.getWorld().getName() + " " + location.getBlockX() + "," + location.getBlockY() + "," + location.getBlockZ()
                        + " duration=" + duration + "s ingredients=" + ritual.escrowedIngredients.size());

        if (cfg.acquisition.forgingRitual.broadcastApproxCoords) {
            int approxX = Math.floorDiv(location.getBlockX(), 100) * 100;
            int approxZ = Math.floorDiv(location.getBlockZ(), 100) * 100;
            Map<String, String> placeholders = new LinkedHashMap<>();
            placeholders.put("player", player.getName());
            placeholders.put("world", location.getWorld().getName());
            placeholders.put("x", Integer.toString(approxX));
            placeholders.put("z", Integer.toString(approxZ));
            placeholders.put("duration", Integer.toString(duration));
            plugin.notifications().broadcastTemplate(cfg.prefix + "<gradient:#ffcc33:#ff7b00><bold>FORGING RITUAL</bold></gradient> <dark_gray>»</dark_gray> <white>{player}</white> <gray>began a Mace forging ritual near</gray> <aqua>{world} {x}, {z}</aqua> <dark_gray>(~{duration}s)</dark_gray>", placeholders);
        }

        player.showTitle(Title.title(
                Text.parse("<gradient:#ffcc33:#ff7b00><bold>FORGING RITUAL</bold></gradient>"),
                Text.parse("<gray>Defend the forge for <yellow>" + duration + "s</yellow></gray>"),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(2), Duration.ofMillis(500))
        ));
        player.playSound(location, "minecraft:block.beacon.activate", SoundCategory.MASTER, 1.0f, 1.0f);

        ritual.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tickRitual(ritual), 20L, 20L);
        return true;
    }

    private void tickRitual(ActiveRitual ritual) {
        Player player = Bukkit.getPlayer(ritual.playerUuid);
        if (player == null || !player.isOnline()) {
            cancelRitualInternal(ritual, "holder disconnected", true, true);
            return;
        }
        long remainingMillis = ritual.endsAt - System.currentTimeMillis();
        if (remainingMillis <= 0) {
            completeRitual(ritual, player);
            return;
        }
        int remainingSeconds = (int) Math.ceil(remainingMillis / 1000.0);
        double progress = 1.0 - (remainingMillis / (double) (ritual.durationSeconds * 1000L));
        int filled = (int) Math.round(Math.max(0.0, Math.min(1.0, progress)) * 20);
        String bar = "<gold>" + "■".repeat(filled) + "<dark_gray>" + "■".repeat(20 - filled) + "</dark_gray>";
        player.sendActionBar(Text.parse("<gradient:#ffcc33:#ff7b00><bold>FORGING</bold></gradient> " + bar + " <yellow>" + remainingSeconds + "s</yellow>"));

        ActiveMacesConfig cfg = plugin.config().get();
        if (cfg.acquisition.forgingRitual.cosmeticLightning && ritual.ticks % 3 == 0) {
            World world = ritual.location.getWorld();
            if (world != null) {
                Location strike = ritual.location.clone().add((Math.random() - 0.5) * 3.0, 0.0, (Math.random() - 0.5) * 3.0);
                world.strikeLightningEffect(strike);
                world.playSound(ritual.location, "minecraft:block.anvil.use", SoundCategory.BLOCKS, 0.8f, 0.8f + (float) Math.random() * 0.4f);
            }
        }
        ritual.ticks++;
    }

    private void completeRitual(ActiveRitual ritual, Player player) {
        ritual.task.cancel();
        rituals.remove(ritual.playerUuid);
        ScarcityEngine.CraftCheck check = plugin.scarcity().canCraftNewMace(player);
        if (!check.allowed()) {
            refundEscrow(player, ritual, "no mace slot available at completion: " + check.reason());
            return;
        }
        ScarcityEngine.MintResult result = plugin.scarcity().mintMace(player, "plain", false, player.getName());
        if (!result.success()) {
            refundEscrow(player, ritual, "mint failed: " + result.error());
            return;
        }
        ActiveMacesConfig cfg = plugin.config().get();
        String ritualWorld = ritual.location.getWorld() == null ? "unknown" : ritual.location.getWorld().getName();
        plugin.database().addAudit("RITUAL_COMPLETED", player.getName(), result.record().maceUuid,
                "Forging ritual completed at " + ritualWorld + " " + ritual.location.getBlockX() + "," + ritual.location.getBlockY() + "," + ritual.location.getBlockZ());
        player.showTitle(Title.title(
                Text.parse("<gradient:#ffcc33:#ff7b00><bold>MACE FORGED</bold></gradient>"),
                Text.parse("<gray>Mace <gold>#" + result.record().serialNumber + "</gold> rises from the forge.</gray>"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofSeconds(2), Duration.ofMillis(500))
        ));
        player.playSound(player.getLocation(), "minecraft:entity.lightning_bolt.thunder", SoundCategory.MASTER, 0.8f, 1.2f);
        player.playSound(player.getLocation(), "minecraft:block.anvil.use", SoundCategory.MASTER, 1.0f, 1.0f);
        if (cfg.acquisition.forgingRitual.cosmeticLightning) {
            World world = ritual.location.getWorld();
            if (world != null) world.strikeLightningEffect(ritual.location);
        }
    }

    public void handlePlayerDamage(Player player) {
        if (player == null) return;
        if (!plugin.config().get().acquisition.forgingRitual.cancelOnDeathOrDamage) return;
        ActiveRitual ritual = rituals.get(player.getUniqueId());
        if (ritual != null) {
            cancelRitualInternal(ritual, "the smith was interrupted", true, true);
        }
    }

    public void handlePlayerQuit(Player player) {
        if (player == null) return;
        ActiveRitual ritual = rituals.get(player.getUniqueId());
        if (ritual == null) return;
        // Refund as items at the forge before the player fully disconnects.
        cancelRitualInternal(ritual, "disconnected", true, true);
    }

    private void cancelRitualInternal(ActiveRitual ritual, String reason, boolean refund, boolean notify) {
        if (ritual.task != null) ritual.task.cancel();
        rituals.remove(ritual.playerUuid);
        Player player = Bukkit.getPlayer(ritual.playerUuid);
        plugin.database().addAudit("RITUAL_CANCELLED", ritual.playerName, null, "Forging ritual cancelled: " + reason + " (refund=" + refund + ")");
        if (refund) {
            refundEscrow(player, ritual, reason);
            return;
        }
        if (notify && player != null && player.isOnline()) {
            player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Forging ritual cancelled: " + Text.safe(reason) + ".</red>"));
        }
    }

    private void refundEscrow(Player player, ActiveRitual ritual, String reason) {
        if (player != null && player.isOnline()) {
            for (ItemStack ingredient : ritual.escrowedIngredients) {
                MaceTracker.giveOrDrop(player, ingredient.clone());
            }
            player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Forging ritual cancelled (" + Text.safe(reason) + "). Your ingredients were returned.</red>"));
            player.playSound(player.getLocation(), "minecraft:block.fire.extinguish", SoundCategory.MASTER, 1.0f, 1.0f);
        } else if (ritual.location.getWorld() != null) {
            for (ItemStack ingredient : ritual.escrowedIngredients) {
                ritual.location.getWorld().dropItemNaturally(ritual.location, ingredient.clone());
            }
        }
    }
}
