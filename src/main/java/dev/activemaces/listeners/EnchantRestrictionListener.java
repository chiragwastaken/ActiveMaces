package dev.activemaces.listeners;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.GrindstonePolicy;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.GrindstoneInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * First-claim enchantment locking across enchanting tables, anvils, grindstones, villagers, loot
 * and book combining, plus grindstone/sacrifice handling and claim commits.
 */
public final class EnchantRestrictionListener implements Listener {

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;

    public EnchantRestrictionListener(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
    }

    // ------------------------------------------------------------------
    // Enchanting table
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareEnchant(PrepareItemEnchantEvent event) {
        ItemStack item = event.getItem();
        if (!isEnchantRelevant(item)) return;
        ActiveMacesConfig cfg = plugin.config().get();
        Player player = event.getEnchanter();
        if (!cfg.enchanting.allowEnchanting) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>Mace enchanting is disabled on this server.</red>"));
            return;
        }
        MaceRecord record = item.getType() == Material.MACE ? tracker.recordForStack(item) : null;
        EnumMap<MaceEnchant, Integer> actual = plugin.scarcity().trackedLevels(item);
        boolean bypass = plugin.scarcity().canBypass(player);

        EnchantmentOffer[] offers = event.getOffers();
        boolean any = false;
        for (int index = 0; index < offers.length; index++) {
            EnchantmentOffer offer = offers[index];
            if (offer == null || offer.getEnchantment() == null) continue;
            MaceEnchant me = MaceEnchant.fromBukkit(offer.getEnchantment());
            if (me == null) {
                any = true;
                continue;
            }
            if (!isNewOrRepeatClaimAllowed(me, offer.getEnchantmentLevel(), record, actual, cfg, 0, item.getType() == Material.MACE, bypass)) {
                offers[index] = null;
            } else {
                any = true;
            }
        }
        if (!any) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnchantHigh(EnchantItemEvent event) {
        ItemStack item = event.getItem();
        if (!isEnchantRelevant(item)) return;
        ActiveMacesConfig cfg = plugin.config().get();
        Player player = event.getEnchanter();
        if (!cfg.enchanting.allowEnchanting) {
            event.setCancelled(true);
            player.sendActionBar(Text.parse(cfg.prefix + "<red>Mace enchanting is disabled on this server.</red>"));
            return;
        }
        MaceRecord record = item.getType() == Material.MACE ? tracker.recordForStack(item) : null;
        EnumMap<MaceEnchant, Integer> actual = plugin.scarcity().trackedLevels(item);
        boolean mace = item.getType() == Material.MACE;
        boolean bypass = plugin.scarcity().canBypass(player);

        List<String> blocked = new ArrayList<>();
        var iterator = event.getEnchantsToAdd().entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Enchantment, Integer> entry = iterator.next();
            MaceEnchant me = MaceEnchant.fromBukkit(entry.getKey());
            if (me == null) continue;
            int level = entry.getValue();
            if (!isNewOrRepeatClaimAllowed(me, level, record, actual, cfg, 0, mace, bypass)) {
                blocked.add(me.display() + " " + MaceTracker.roman(level));
                iterator.remove();
            } else {
                actual.put(me, level);
            }
        }
        if (event.getEnchantsToAdd().isEmpty()) {
            event.setCancelled(true);
            if (!blocked.isEmpty()) {
                player.sendActionBar(Text.parse(cfg.prefix + "<red>Locked by server quota/level rules: " + Text.safe(String.join(", ", blocked)) + "</red>"));
                player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.8f, 0.6f);
            }
        } else if (!blocked.isEmpty()) {
            player.sendActionBar(Text.parse(cfg.prefix + "<yellow>Filtered locked enchant(s): " + Text.safe(String.join(", ", blocked)) + "</yellow>"));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchantCommit(EnchantItemEvent event) {
        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.MACE) return;
        MaceRecord record = tracker.recordForStack(item);
        if (record == null || !record.isActive()) return;
        Player player = event.getEnchanter();
        boolean changed = false;
        for (Map.Entry<Enchantment, Integer> entry : event.getEnchantsToAdd().entrySet()) {
            MaceEnchant me = MaceEnchant.fromBukkit(entry.getKey());
            if (me == null) continue;
            if (record.claims.add(me)) {
                changed = true;
                plugin.scarcity().onEnchantClaimed(record, player, me, entry.getValue());
            }
        }
        if (changed) {
            record.lastSeenAt = System.currentTimeMillis();
            plugin.database().saveMace(record);
            plugin.scarcity().scheduleAscensionCheck();
            tracker.refreshOnlineItemsLater();
        }
    }

    // ------------------------------------------------------------------
    // Anvil
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        ItemStack result = event.getResult();
        if (result == null || result.getType().isAir()) return;
        AnvilInventory inventory = event.getInventory();
        ItemStack base = inventory.getItem(0);
        ItemStack second = inventory.getItem(1);
        ActiveMacesConfig cfg = plugin.config().get();
        Material type = result.getType();
        Player anvilViewer = event.getView().getPlayer() instanceof Player player ? player : null;
        boolean bypass = anvilViewer != null && plugin.scarcity().canBypass(anvilViewer);

        if (type == Material.MACE) {
            MaceRecord baseRecord = tracker.recordForStack(base);
            MaceRecord secondRecord = tracker.recordForStack(second);
            boolean baseIsMace = base != null && base.getType() == Material.MACE;
            boolean secondIsMace = second != null && second.getType() == Material.MACE;
            if (baseIsMace && secondIsMace && !cfg.enchanting.allowMaceCombining) {
                event.setResult(null);
                return;
            }
            if (baseIsMace && second != null && second.getType() == Material.BREEZE_ROD && !cfg.enchanting.allowBreezeRodAnvilRepair) {
                event.setResult(null);
                return;
            }
            if (!validateMaceResult(result, base, baseRecord, secondRecord, cfg, bypass)) {
                event.setResult(null);
            }
            return;
        }

        if (type == Material.ENCHANTED_BOOK || type == Material.BOOK) {
            if (!cfg.enchanting.allowEnchanting) {
                event.setResult(null);
                return;
            }
            for (Map.Entry<Enchantment, Integer> entry : result.getEnchantments().entrySet()) {
                MaceEnchant me = MaceEnchant.fromBukkit(entry.getKey());
                if (me == null) continue;
                int level = entry.getValue();
                int cap = cfg.enchanting.maxLevels.getOrDefault(me, me.defaultMaxLevel());
                boolean locked = plugin.scarcity().isEnchantLocked(me, cfg);
                if ((locked && !bypass) || cap <= 0 || level > cap
                        || (me == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing)
                        || (me == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair)) {
                    event.setResult(null);
                    return;
                }
            }
        }
    }

    private boolean validateMaceResult(ItemStack result, ItemStack base, MaceRecord baseRecord, MaceRecord secondRecord,
                                       ActiveMacesConfig cfg, boolean bypass) {
        int subtractSecond = 0;
        EnumMap<MaceEnchant, Integer> baseActual = plugin.scarcity().trackedLevels(base);
        // Exclusivity.
        boolean hasWind = result.getEnchantmentLevel(Enchantment.WIND_BURST) > 0;
        boolean hasDamage = result.getEnchantmentLevel(Enchantment.DENSITY) > 0 || result.getEnchantmentLevel(Enchantment.BREACH) > 0;
        if (hasWind && hasDamage && !cfg.enchanting.allowWindBurstWithDamageEnchants) return false;

        for (MaceEnchant me : MaceEnchant.values()) {
            Enchantment bukkit = me.bukkit();
            if (bukkit == null) continue;
            int level = result.getEnchantmentLevel(bukkit);
            if (level <= 0) continue;
            int cap = cfg.enchanting.maxLevels.getOrDefault(me, me.defaultMaxLevel());
            if (cap <= 0 || level > cap) return false;
            boolean baseAlreadyClaimed = baseRecord != null && baseRecord.claims.contains(me);
            boolean baseAlreadyHad = base != null && base.getEnchantmentLevel(bukkit) > 0;
            if (me == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing && !baseAlreadyClaimed) return false;
            if (me == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair && !baseAlreadyClaimed) return false;
            if (baseAlreadyClaimed) continue;
            if (!cfg.enchanting.allowEnchanting) return false;

            // New claim on the result: account for the sacrificed second mace's claims being freed.
            if (!bypass) {
                int quota = cfg.enchanting.quotas.getOrDefault(me, me.defaultQuota());
                if (quota == 0) return false;
                if (quota > 0) {
                    int effectiveClaimed = plugin.scarcity().claimedCount(me);
                    if (secondRecord != null && secondRecord.isActive() && secondRecord.claims.contains(me)) effectiveClaimed--;
                    if (effectiveClaimed >= quota) return false;
                }
            }
            if (me == MaceEnchant.WIND_BURST && !cfg.enchanting.allowWindBurstWithDamageEnchants) {
                if ((baseRecord != null && (baseRecord.claims.contains(MaceEnchant.DENSITY) || baseRecord.claims.contains(MaceEnchant.BREACH)))
                        || baseActual.containsKey(MaceEnchant.DENSITY) || baseActual.containsKey(MaceEnchant.BREACH)) return false;
            }
            if (me.isDamageEnchant() && !cfg.enchanting.allowWindBurstWithDamageEnchants) {
                if ((baseRecord != null && baseRecord.claims.contains(MaceEnchant.WIND_BURST)) || baseActual.containsKey(MaceEnchant.WIND_BURST)) return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Grindstone
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareGrindstone(PrepareGrindstoneEvent event) {
        GrindstoneInventory inventory = event.getInventory();
        ItemStack first = inventory.getItem(0);
        ItemStack second = inventory.getItem(1);
        ActiveMacesConfig cfg = plugin.config().get();
        MaceRecord firstRecord = tracker.recordForStack(first);
        MaceRecord secondRecord = tracker.recordForStack(second);

        if (first != null && first.getType() == Material.MACE && second != null && second.getType() == Material.MACE
                && !cfg.enchanting.allowMaceCombining) {
            event.setResult(null);
            return;
        }
        if (cfg.enchanting.grindstonePolicy != GrindstonePolicy.BLOCK_ON_CLAIMED_MACES) return;
        boolean claimed = (firstRecord != null && firstRecord.isActive() && !firstRecord.claims.isEmpty())
                || (secondRecord != null && secondRecord.isActive() && !secondRecord.claims.isEmpty());
        if (claimed) event.setResult(null);
    }

    // ------------------------------------------------------------------
    // Result-slot click handling: sacrifices and freed grindstone claims
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResultClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (dev.activemaces.storage.StorageRestrictionManager.isPluginGui(top)) return;
        if (event.getRawSlot() != 2) return;
        InventoryType type = top.getType();
        ActiveMacesConfig cfg = plugin.config().get();
        if (type == InventoryType.MERCHANT) {
            if (cfg.enchanting.enforceVillagerTrades && !plugin.scarcity().canBypass(player)
                    && hasLockedTrackedEnchant(event.getCurrentItem(), cfg)) {
                event.setCancelled(true);
                player.sendActionBar(Text.parse(cfg.prefix + "<red>That villager trade is locked by the server enchantment quotas.</red>"));
            }
            return;
        }
        if (type != InventoryType.ANVIL && type != InventoryType.GRINDSTONE) return;
        ItemStack second = top.getItem(1);
        MaceRecord secondRecord = tracker.recordForStack(second);
        final String sacrificeUuid = secondRecord != null && secondRecord.isActive() ? secondRecord.maceUuid : null;
        final Inventory topInventory = top;
        if (sacrificeUuid != null) {
            // Defer the sacrifice check by one tick: if the take actually happened, the second input slot
            // is consumed and the sacrificed mace frees its slot and claims before claim reconciliation runs.
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                MaceRecord current = tracker.record(sacrificeUuid);
                if (current == null || !current.isActive()) return;
                ItemStack remaining = topInventory.getItem(1);
                if (sacrificeUuid.equals(tracker.trackedUuid(remaining))) return; // Take failed; still sitting in the input slot.
                plugin.scarcity().markConsumedInCombination(current, player);
            });
        }
        if (type == InventoryType.GRINDSTONE
                && cfg.enchanting.grindstonePolicy == GrindstonePolicy.ALLOW_AND_FREE_SLOT) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) plugin.scarcity().applyGrindstoneFreedom(player);
            });
        }
    }

    // ------------------------------------------------------------------
    // Villagers and loot
    // ------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerTrade(VillagerAcquireTradeEvent event) {
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.enchanting.enforceVillagerTrades) return;
        MerchantRecipe recipe = event.getRecipe();
        if (recipe == null) return;
        ItemStack result = recipe.getResult();
        if (hasLockedTrackedEnchant(result, cfg)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        ActiveMacesConfig cfg = plugin.config().get();
        List<ItemStack> loot = new ArrayList<>(event.getLoot());
        boolean macesForbidden = cfg.scarcity.maxTotalMaces == 0 || plugin.scarcity().isAscensionLocked();
        for (ItemStack stack : loot) {
            if (stack == null || stack.getType().isAir()) continue;
            if (stack.getType() == Material.MACE && macesForbidden) {
                stack.setAmount(0);
                continue;
            }
            if (!cfg.enchanting.stripLockedEnchantsFromLoot) continue;
            if (stack.getType() != Material.ENCHANTED_BOOK && stack.getType() != Material.BOOK) continue;
            ItemMeta meta = stack.getItemMeta();
            if (meta == null) continue;
            boolean changed = false;
            for (Map.Entry<Enchantment, Integer> entry : new ArrayList<>(meta.getEnchants().entrySet())) {
                MaceEnchant me = MaceEnchant.fromBukkit(entry.getKey());
                if (me == null) continue;
                int cap = cfg.enchanting.maxLevels.getOrDefault(me, me.defaultMaxLevel());
                if (plugin.scarcity().isEnchantLocked(me, cfg) || cap <= 0 || entry.getValue() > cap
                        || (me == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing)
                        || (me == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair)) {
                    meta.removeEnchant(entry.getKey());
                    changed = true;
                }
            }
            if (changed) stack.setItemMeta(meta);
        }
        loot.removeIf(stack -> stack == null || stack.getType().isAir() || stack.getAmount() <= 0);
        if (!loot.isEmpty() || !event.getLoot().isEmpty()) event.setLoot(loot);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private boolean isEnchantRelevant(ItemStack item) {
        if (item == null) return false;
        Material type = item.getType();
        return type == Material.MACE || type == Material.BOOK || type == Material.ENCHANTED_BOOK;
    }

    /**
     * Returns whether an enchantment at the given level may be newly added to this mace/book.
     * subtractSecond frees claims held by a sacrificed second mace (0 for enchanting tables).
     */
    private boolean isNewOrRepeatClaimAllowed(MaceEnchant me, int level, MaceRecord record, Map<MaceEnchant, Integer> actual,
                                              ActiveMacesConfig cfg, int subtractSecond, boolean mace, boolean bypass) {
        if (!cfg.enchanting.allowEnchanting) return false;
        int cap = cfg.enchanting.maxLevels.getOrDefault(me, me.defaultMaxLevel());
        if (cap <= 0 || level <= 0 || level > cap) return false;
        if (me == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing) return false;
        if (me == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair) return false;
        if (record != null && record.claims.contains(me)) return true;
        if (mace && !cfg.enchanting.allowWindBurstWithDamageEnchants) {
            if (me == MaceEnchant.WIND_BURST && (actual.containsKey(MaceEnchant.DENSITY) || actual.containsKey(MaceEnchant.BREACH)
                    || (record != null && (record.claims.contains(MaceEnchant.DENSITY) || record.claims.contains(MaceEnchant.BREACH))))) {
                return false;
            }
            if (me.isDamageEnchant() && (actual.containsKey(MaceEnchant.WIND_BURST)
                    || (record != null && record.claims.contains(MaceEnchant.WIND_BURST)))) {
                return false;
            }
        }
        if (!bypass) {
            int quota = cfg.enchanting.quotas.getOrDefault(me, me.defaultQuota());
            if (quota == 0) return false;
            if (quota > 0 && plugin.scarcity().claimedCount(me) - subtractSecond >= quota) return false;
        }
        return true;
    }

    private boolean hasLockedTrackedEnchant(ItemStack stack, ActiveMacesConfig cfg) {
        if (stack == null || stack.getType().isAir()) return false;
        if (stack.getType() != Material.ENCHANTED_BOOK && stack.getType() != Material.BOOK && stack.getType() != Material.MACE) return false;
        for (Map.Entry<Enchantment, Integer> entry : stack.getEnchantments().entrySet()) {
            MaceEnchant me = MaceEnchant.fromBukkit(entry.getKey());
            if (me == null) continue;
            int cap = cfg.enchanting.maxLevels.getOrDefault(me, me.defaultMaxLevel());
            if (plugin.scarcity().isEnchantLocked(me, cfg) || cap <= 0 || entry.getValue() > cap
                    || (me == MaceEnchant.CURSE_OF_VANISHING && cfg.enchanting.blockCurseOfVanishing)
                    || (me == MaceEnchant.MENDING && !cfg.enchanting.allowMendingRepair)) {
                return true;
            }
        }
        return false;
    }
}
