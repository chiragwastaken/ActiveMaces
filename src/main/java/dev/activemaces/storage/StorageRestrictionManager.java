package dev.activemaces.storage;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.DragType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.BundleMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Enforces storage modes, nested-container rules, workstation whitelists, mob pickup blocks,
 * auto-crafter guards and blocked commands while carrying a mace.
 */
public final class StorageRestrictionManager {

    private final ActiveMacesPlugin plugin;
    private final MaceTracker tracker;

    public StorageRestrictionManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.tracker = plugin.tracker();
    }

    // ------------------------------------------------------------------
    // Classification
    // ------------------------------------------------------------------

    public static boolean isPluginGui(Inventory inventory) {
        if (inventory == null) return false;
        InventoryHolder holder = inventory.getHolder();
        return holder != null && holder.getClass().getName().startsWith("dev.activemaces.gui.");
    }

    public ContainerKind classifyBlock(Block block) {
        return block == null ? ContainerKind.NONE : classifyMaterial(block.getType());
    }

    public ContainerKind classifyMaterial(Material material) {
        if (material == null) return ContainerKind.NONE;
        String name = material.name();
        if (name.equals("ENDER_CHEST")) return ContainerKind.ENDER_CHEST;
        if (name.endsWith("SHULKER_BOX")) return ContainerKind.SHULKER_BOX;
        if (name.contains("COPPER_CHEST")) return ContainerKind.COPPER_CHEST;
        if (name.equals("TRAPPED_CHEST")) return ContainerKind.TRAPPED_CHEST;
        if (name.equals("CHEST")) return ContainerKind.CHEST;
        if (name.equals("BARREL")) return ContainerKind.BARREL;
        if (name.equals("HOPPER")) return ContainerKind.HOPPER;
        if (name.equals("DROPPER") || name.equals("DISPENSER")) return ContainerKind.DROPPER_DISPENSER;
        if (name.equals("CRAFTER")) return ContainerKind.AUTO_CRAFTER;
        if (name.equals("DECORATED_POT")) return ContainerKind.DECORATED_POT;
        if (name.equals("SHELF") || name.endsWith("_SHELF")) return ContainerKind.WOODEN_SHELF;
        if (name.equals("ANVIL") || name.equals("CHIPPED_ANVIL") || name.equals("DAMAGED_ANVIL")) return ContainerKind.ANVIL;
        if (name.equals("ENCHANTING_TABLE")) return ContainerKind.ENCHANTING_TABLE;
        if (name.equals("GRINDSTONE")) return ContainerKind.GRINDSTONE;
        if (name.equals("SMITHING_TABLE")) return ContainerKind.SMITHING_TABLE;
        return ContainerKind.NONE;
    }

    private ContainerKind classifyHolder(InventoryHolder holder) {
        if (holder instanceof DoubleChest doubleChest) {
            return classifyBlock(doubleChest.getLocation().getBlock());
        }
        if (holder instanceof BlockInventoryHolder blockHolder) {
            return classifyBlock(blockHolder.getBlock());
        }
        if (holder instanceof Entity entity) {
            return classifyEntity(entity);
        }
        return ContainerKind.NONE;
    }

    public ContainerKind classifyEntity(Entity entity) {
        if (entity == null) return ContainerKind.NONE;
        if (entity instanceof ItemFrame) return ContainerKind.ITEM_FRAME;
        if (entity instanceof ArmorStand) return ContainerKind.ARMOR_STAND;
        if (entity instanceof ChestedHorse horse && horse.isCarryingChest()) return ContainerKind.DONKEY_MULE_LLAMA;
        String type = entity.getType().name();
        if (type.contains("CHEST_BOAT") || type.contains("CHEST_RAFT")) return ContainerKind.CHEST_BOAT;
        if (type.contains("MINECART")) return ContainerKind.MINECART;
        return ContainerKind.NONE;
    }

    public ContainerKind classifyInventory(Inventory inventory) {
        if (inventory == null) return ContainerKind.NONE;
        InventoryType type = inventory.getType();
        InventoryHolder holder = inventory.getHolder();
        if (type == InventoryType.ENDER_CHEST) return ContainerKind.ENDER_CHEST;
        if (type == InventoryType.SHULKER_BOX) return ContainerKind.SHULKER_BOX;
        if (type == InventoryType.BARREL) return ContainerKind.BARREL;
        if (type == InventoryType.HOPPER) return ContainerKind.HOPPER;
        if (type == InventoryType.DROPPER || type == InventoryType.DISPENSER) return ContainerKind.DROPPER_DISPENSER;
        if (type == InventoryType.CRAFTER) return ContainerKind.AUTO_CRAFTER;
        if (type == InventoryType.ANVIL) return ContainerKind.ANVIL;
        if (type == InventoryType.ENCHANTING) return ContainerKind.ENCHANTING_TABLE;
        if (type == InventoryType.GRINDSTONE) return ContainerKind.GRINDSTONE;
        if (type == InventoryType.SMITHING) return ContainerKind.SMITHING_TABLE;
        if (type == InventoryType.CHEST) {
            ContainerKind byHolder = classifyHolder(holder);
            if (byHolder != ContainerKind.NONE) return byHolder;
            if (inventory.getLocation() != null && inventory.getLocation().getWorld() != null) {
                ContainerKind byLocation = classifyBlock(inventory.getLocation().getBlock());
                if (byLocation != ContainerKind.NONE) return byLocation;
            }
            return ContainerKind.CHEST;
        }
        if (holder != null) {
            ContainerKind byHolder = classifyHolder(holder);
            if (byHolder != ContainerKind.NONE) return byHolder;
        }
        return ContainerKind.NONE;
    }

    /** True only for real world/entity storage inventories (excludes workstations and player inventories). */
    public boolean isStorageInventory(Inventory inventory) {
        return classifyInventory(inventory).isStorage();
    }

    // ------------------------------------------------------------------
    // Effective toggles
    // ------------------------------------------------------------------

    public boolean isAllowed(ContainerKind kind) {
        ActiveMacesConfig.Storage s = plugin.config().get().storage;
        return switch (kind) {
            case ENDER_CHEST -> s.allowEnderChests;
            case SHULKER_BOX -> s.allowShulkerBoxes;
            case BUNDLE -> s.allowBundles;
            case CHEST -> s.allowChests;
            case TRAPPED_CHEST -> s.allowTrappedChests;
            case COPPER_CHEST -> s.allowCopperChests;
            case BARREL -> s.allowBarrels;
            case HOPPER -> s.allowHoppers;
            case DROPPER_DISPENSER -> s.allowDroppersDispensers;
            case AUTO_CRAFTER -> s.allowAutoCrafters;
            case ITEM_FRAME -> s.allowItemFrames;
            case ARMOR_STAND -> s.allowArmorStands;
            case DECORATED_POT -> s.allowDecoratedPots;
            case WOODEN_SHELF -> s.allowWoodenShelves;
            case MINECART -> s.allowMinecarts;
            case CHEST_BOAT -> s.allowChestBoats;
            case DONKEY_MULE_LLAMA -> s.allowDonkeyMuleLlama;
            case ANVIL -> s.allowAnvilWorkstation;
            case ENCHANTING_TABLE -> s.allowEnchantingTableWorkstation;
            case GRINDSTONE -> s.allowGrindstoneWorkstation;
            case SMITHING_TABLE -> s.allowSmithingTableWorkstation;
            case NONE -> true;
        };
    }

    public boolean isRestricted(Player player, ContainerKind kind) {
        if (kind == null || !kind.isContainerOrStorage()) return false;
        if (isAllowed(kind)) return false;
        return !isBypassed(player);
    }

    private boolean isBypassed(Player player) {
        return plugin.scarcity() != null && plugin.scarcity().canBypass(player);
    }

    public boolean carryingActiveMace(Player player) {
        return tracker.isCarryingActiveMace(player);
    }

    // ------------------------------------------------------------------
    // Nested containers (Shulker boxes / bundles)
    // ------------------------------------------------------------------

    public boolean shulkerContainsMace(ItemStack stack) {
        if (stack == null || stack.getType() == Material.AIR) return false;
        String name = stack.getType().name();
        if (!name.endsWith("SHULKER_BOX")) return false;
        ItemMeta meta = stack.getItemMeta();
        if (!(meta instanceof BlockStateMeta blockStateMeta)) return false;
        try {
            BlockState state = blockStateMeta.getBlockState();
            if (state instanceof ShulkerBox shulkerBox) {
                for (ItemStack content : shulkerBox.getInventory().getContents()) {
                    if (content == null) continue;
                    if (tracker.isTrackedMace(content) || shulkerContainsMace(content) || bundleContainsMace(content)) return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public boolean bundleContainsMace(ItemStack stack) {
        if (!isBundle(stack)) return false;
        ItemMeta meta = stack.getItemMeta();
        if (!(meta instanceof BundleMeta bundleMeta)) return false;
        try {
            for (ItemStack content : bundleMeta.getItems()) {
                if (content == null) continue;
                if (tracker.isTrackedMace(content) || shulkerContainsMace(content) || bundleContainsMace(content)) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private boolean isShulker(ItemStack stack) {
        return stack != null && stack.getType().name().endsWith("SHULKER_BOX");
    }

    private boolean isBundle(ItemStack stack) {
        if (stack == null) return false;
        String name = stack.getType().name();
        // Covers the classic BUNDLE plus all 16 colored bundles added in 1.21.4+ (WHITE_BUNDLE, ...).
        return name.equals("BUNDLE") || name.endsWith("_BUNDLE");
    }

    /** A container item that would smuggle a mace through a disallowed nested-container rule. */
    public boolean isForbiddenNestedGoods(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return false;
        ActiveMacesConfig.Storage s = plugin.config().get().storage;
        if (!s.allowShulkerBoxes && shulkerContainsMace(stack)) return true;
        return !s.allowBundles && bundleContainsMace(stack);
    }

    public boolean isRestrictedGoods(ItemStack stack) {
        return tracker.isTrackedMace(stack) || isForbiddenNestedGoods(stack);
    }

    public boolean carriesForbiddenNestedGoods(Player player) {
        ActiveMacesConfig.Storage s = plugin.config().get().storage;
        if (s.allowShulkerBoxes && s.allowBundles) return false;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (isForbiddenNestedGoods(stack)) return true;
        }
        ItemStack cursor = player.getItemOnCursor();
        return isForbiddenNestedGoods(cursor);
    }

    public boolean carryingRestrictedGoods(Player player) {
        return carryingActiveMace(player) || carriesForbiddenNestedGoods(player);
    }

    // ------------------------------------------------------------------
    // Feedback
    // ------------------------------------------------------------------

    public void deny(Player player, String message) {
        if (player == null) return;
        player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>" + Text.safe(message) + "</red>"));
        player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.65f, 0.6f);
    }

    // ------------------------------------------------------------------
    // Event handlers
    // ------------------------------------------------------------------

    /** Returns false when opening the inventory must be cancelled. */
    public boolean canOpen(Player player, Inventory top) {
        if (player == null || top == null || isPluginGui(top)) return true;
        ContainerKind kind = classifyInventory(top);
        if (!kind.isContainerOrStorage()) return true;
        if (!isRestricted(player, kind)) return true;
        if (!carryingRestrictedGoods(player)) return true;
        deny(player, kind.label() + " storage is blocked while you carry an Active Mace (" + plugin.config().get().storage.policy.label + ").");
        return false;
    }

    public void handleOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!canOpen(player, event.getInventory())) event.setCancelled(true);
    }

    public void handleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (isPluginGui(top)) return;
        ActiveMacesConfig.Storage st = plugin.config().get().storage;
        if (isBypassed(player)) return;

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        ContainerKind topKind = classifyInventory(top);
        boolean topRestricted = topKind.isContainerOrStorage() && !isAllowed(topKind);

        // Nested container guards (apply in every inventory so shulkers/bundles cannot be picked up or used to stash).
        if (!st.allowShulkerBoxes && (shulkerContainsMace(current) || shulkerContainsMace(cursor))) {
            event.setCancelled(true);
            deny(player, "Shulker boxes containing a Mace cannot be picked up or placed while Shulker storage is blocked.");
            return;
        }
        if (!st.allowBundles) {
            if (bundleContainsMace(current) || bundleContainsMace(cursor)) {
                event.setCancelled(true);
                deny(player, "Bundles containing a Mace are blocked.");
                return;
            }
            boolean bundleInvolved = isBundle(current) || isBundle(cursor);
            boolean maceInvolved = carryingActiveMace(player) || tracker.isTrackedMace(current) || tracker.isTrackedMace(cursor);
            if (bundleInvolved && maceInvolved) {
                event.setCancelled(true);
                deny(player, "Bundles are blocked while carrying an Active Mace.");
                return;
            }
        }

        int topSize = top.getSize();
        int rawSlot = event.getRawSlot();
        boolean clickedTop = rawSlot >= 0 && rawSlot < topSize;
        boolean clickedBottom = rawSlot >= topSize;
        ClickType click = event.getClick();

        // Per-player cap when taking a tracked mace out of any storage container into the player inventory.
        if (clickedTop && topKind.isStorage() && tracker.isTrackedMace(current) && !canTakeMace(player, current)) {
            event.setCancelled(true);
            deny(player, "You already hold the maximum number of Active Maces allowed per player.");
            return;
        }

        // Auto-crafter Heavy Core guard: block inserting Heavy Cores into a disabled crafter.
        if (!st.allowAutoCrafters) {
            boolean heavyCursor = cursor.getType() == Material.HEAVY_CORE;
            boolean heavyHotbar = click == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                    && player.getInventory().getItem(event.getHotbarButton()) != null
                    && player.getInventory().getItem(event.getHotbarButton()).getType() == Material.HEAVY_CORE;
            boolean heavyOffhand = click == ClickType.SWAP_OFFHAND && player.getInventory().getItemInOffHand().getType() == Material.HEAVY_CORE;
            if (topKind == ContainerKind.AUTO_CRAFTER && clickedTop && (heavyCursor || heavyHotbar || heavyOffhand)) {
                event.setCancelled(true);
                deny(player, "Heavy Cores cannot be inserted into an Auto-Crafter while Auto-Crafter storage is blocked.");
                return;
            }
            if (topKind == ContainerKind.AUTO_CRAFTER && clickedBottom
                    && (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR)
                    && (current.getType() == Material.HEAVY_CORE || heavyCursor)) {
                event.setCancelled(true);
                deny(player, "Heavy Cores cannot be inserted into an Auto-Crafter while Auto-Crafter storage is blocked.");
                return;
            }
        }

        if (!topRestricted) return;

        boolean carryingRestricted = carryingRestrictedGoods(player);

        if (clickedTop) {
            if (event.isShiftClick()) {
                // Top -> player inventory: taking out. Global guards already ran; allow if cap permits.
                return;
            }
            if (click == ClickType.NUMBER_KEY) {
                int hotbarButton = event.getHotbarButton();
                ItemStack hotbar = hotbarButton >= 0 ? player.getInventory().getItem(hotbarButton) : null;
                if (isRestrictedGoods(hotbar) || carryingRestricted) {
                    event.setCancelled(true);
                    deny(player, "You cannot store an Active Mace in a blocked container.");
                }
                return;
            }
            if (click == ClickType.SWAP_OFFHAND) {
                ItemStack offhand = player.getInventory().getItemInOffHand();
                if (isRestrictedGoods(offhand) || carryingRestricted) {
                    event.setCancelled(true);
                    deny(player, "You cannot store an Active Mace in a blocked container.");
                }
                return;
            }
            if (cursor.getType() != Material.AIR) {
                if (isRestrictedGoods(cursor) || carryingRestricted) {
                    event.setCancelled(true);
                    deny(player, "You cannot store an Active Mace in a blocked container.");
                    return;
                }
            }
            // Plain click with empty/non-mace cursor: swapping/picking up. If the player already carries
            // restricted goods, block further container interaction until the mace is taken out.
            if (carryingRestricted) {
                event.setCancelled(true);
                deny(player, "You cannot use a blocked container while carrying an Active Mace.");
                return;
            }
            if (isRestrictedGoods(current) && !event.isShiftClick()) {
                // Taking a mace out is allowed only through pickup/swap clicks (not placing another item into the top).
                return;
            }
            return;
        }

        if (clickedBottom) {
            if (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                if (carryingRestricted || isRestrictedGoods(current) || isRestrictedGoods(cursor)) {
                    event.setCancelled(true);
                    deny(player, "You cannot move an Active Mace into a blocked container.");
                }
            }
        }
    }

    private boolean canTakeMace(Player player, ItemStack stack) {
        if (isBypassed(player)) return true;
        MaceRecord record = tracker.recordForStack(stack);
        if (record == null) return true;
        if (player.getUniqueId().toString().equals(record.holderUuid)) return true;
        int max = plugin.config().get().scarcity.maxPerPlayer;
        if (max < 0) return true;
        return tracker.countActiveOwnedBy(player.getUniqueId()) < max;
    }

    public void handleDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        Inventory top = event.getView().getTopInventory();
        if (isPluginGui(top)) return;
        if (isBypassed(player)) return;
        ActiveMacesConfig.Storage st = plugin.config().get().storage;
        ItemStack cursor = event.getOldCursor();
        ContainerKind topKind = classifyInventory(top);
        boolean topRestricted = topKind.isContainerOrStorage() && !isAllowed(topKind);

        if (!st.allowShulkerBoxes && shulkerContainsMace(cursor)) {
            event.setCancelled(true);
            deny(player, "Shulker boxes containing a Mace cannot be moved while Shulker storage is blocked.");
            return;
        }
        if (!st.allowBundles && (isBundle(cursor) || bundleContainsMace(cursor)) && (carryingActiveMace(player) || bundleContainsMace(cursor))) {
            event.setCancelled(true);
            deny(player, "Bundles are blocked while carrying an Active Mace.");
            return;
        }
        if (!topRestricted) return;
        boolean touchesTop = false;
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot >= 0 && rawSlot < top.getSize()) {
                touchesTop = true;
                break;
            }
        }
        if (touchesTop && topKind == ContainerKind.AUTO_CRAFTER && !st.allowAutoCrafters && cursor.getType() == Material.HEAVY_CORE) {
            event.setCancelled(true);
            deny(player, "Heavy Cores cannot be inserted into an Auto-Crafter while Auto-Crafter storage is blocked.");
            return;
        }
        if (touchesTop && (carryingRestrictedGoods(player) || isRestrictedGoods(cursor))) {
            event.setCancelled(true);
            deny(player, "You cannot store an Active Mace in a blocked container.");
        }
    }

    public void handleMoveItem(InventoryMoveItemEvent event) {
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) return;
        Inventory source = event.getSource();
        Inventory destination = event.getDestination();
        ContainerKind sourceKind = classifyInventory(source);
        ContainerKind destinationKind = classifyInventory(destination);

        boolean maceGoods = isRestrictedGoods(item);
        boolean heavyCore = item.getType() == Material.HEAVY_CORE;

        // Nested containers holding a Mace are frozen while their storage type is blocked.
        if (isForbiddenNestedGoods(item)) {
            event.setCancelled(true);
            return;
        }

        // Auto-crafter protections: no mace movement and no Heavy Core insertion while blocked.
        if (destinationKind == ContainerKind.AUTO_CRAFTER) {
            boolean allowCrafter = plugin.config().get().storage.allowAutoCrafters;
            if (!allowCrafter && (maceGoods || heavyCore)) {
                event.setCancelled(true);
                return;
            }
        }
        if (sourceKind == ContainerKind.AUTO_CRAFTER && maceGoods && !plugin.config().get().storage.allowAutoCrafters) {
            event.setCancelled(true);
            return;
        }
        if (!maceGoods) return;
        if (sourceKind.isStorage() && !isAllowed(sourceKind)) {
            event.setCancelled(true);
            return;
        }
        if (destinationKind.isStorage() && !isAllowed(destinationKind)) {
            event.setCancelled(true);
        }
    }

    /** Returns true when the crafted result was registered (or was not a mace). */
    public boolean handleCrafter(CrafterCraftEvent event) {
        if (event.getResult() == null || event.getResult().getType() != Material.MACE) return true;
        ActiveMacesConfig cfg = plugin.config().get();
        if (!cfg.storage.allowAutoCrafters) {
            event.setCancelled(true);
            return false;
        }
        String worldName = event.getBlock().getWorld().getName();
        for (String disabled : cfg.combat.disabledCraftingWorlds) {
            if (disabled != null && disabled.equalsIgnoreCase(worldName)) {
                event.setCancelled(true);
                return false;
            }
        }
        if (cfg.acquisition.forgingRitual.enabled) {
            event.setCancelled(true);
            return false;
        }
        ItemStack registered = plugin.scarcity().registerAutomatedCrafterMace(event.getResult());
        if (registered == null) {
            event.setCancelled(true);
            return false;
        }
        event.setResult(registered);
        return true;
    }

    public void handleInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (isBypassed(player)) return;
        ActiveMacesConfig.Storage st = plugin.config().get().storage;

        if (event.getAction().name().startsWith("RIGHT_CLICK") && event.getClickedBlock() != null) {
            ContainerKind kind = classifyBlock(event.getClickedBlock());
            if (kind.isContainerOrStorage() && !isAllowed(kind) && carryingRestrictedGoods(player)) {
                event.setCancelled(true);
                deny(player, kind.label() + " storage is blocked while you carry an Active Mace.");
                return;
            }
        }

        // 1.21.2+ bundle right-click insertion (and legacy bundle use): block while carrying a mace.
        if (!st.allowBundles && carryingActiveMace(player) && event.getAction().name().startsWith("RIGHT_CLICK")) {
            EquipmentSlot hand = event.getHand();
            ItemStack used = hand == null ? null : (hand == EquipmentSlot.OFF_HAND
                    ? player.getInventory().getItemInOffHand()
                    : player.getInventory().getItemInMainHand());
            if (isBundle(used) || bundleContainsMace(used)) {
                event.setCancelled(true);
                deny(player, "Bundles are blocked while carrying an Active Mace.");
            }
        }
    }

    public void handleInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (isBypassed(player)) return;
        ContainerKind kind = classifyEntity(event.getRightClicked());
        if (!kind.isStorage()) return;
        if (isAllowed(kind)) return;
        if (carryingRestrictedGoods(player)) {
            event.setCancelled(true);
            deny(player, kind.label() + " storage is blocked while you carry an Active Mace.");
        }
    }

    public void handleBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (isBypassed(player)) return;
        if (!plugin.config().get().storage.allowShulkerBoxes && shulkerContainsMace(event.getItemInHand())) {
            event.setCancelled(true);
            deny(player, "Placing a Shulker Box that contains a Mace is blocked.");
        }
    }

    public void handleMobPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player) return;
        if (!tracker.isTrackedMace(event.getItem().getItemStack())) return;
        if (isMobPickupAllowed(event.getEntity())) return;
        event.setCancelled(true);
    }

    public boolean isMobPickupAllowed(Entity entity) {
        ActiveMacesConfig.Storage st = plugin.config().get().storage;
        String type = entity.getType().name();
        // Check undead piglins as zombies first; ZOMBIFIED_PIGLIN contains PIGLIN too.
        if (type.equals("ZOMBIE") || type.equals("HUSK") || type.equals("DROWNED") || type.equals("ZOMBIE_VILLAGER")
                || type.equals("ZOMBIFIED_PIGLIN") || type.equals("GIANT")) {
            return st.allowZombiePickup;
        }
        if (type.contains("PIGLIN")) return st.allowPiglinPickup;
        if (type.equals("FOX")) return st.allowFoxPickup;
        if (type.equals("ALLAY")) return st.allowAllayPickup;
        if (type.equals("COPPER_GOLEM")) return st.allowCopperGolemPickup;
        return false;
    }

    public void handleCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (isBypassed(player)) return;
        if (!carryingActiveMace(player)) return;
        String raw = event.getMessage();
        if (raw == null || raw.isBlank()) return;
        String first = raw.trim().split("\\s+")[0];
        String token = normalizeCommand(first);
        if (token.isEmpty()) return;
        if (token.equals("activemaces") || token.equals("am") || token.equals("maces") || token.equals("activemace")) return;
        Set<String> blocked = new HashSet<>();
        for (String entry : plugin.config().get().storage.blockedCommandsWhileCarrying) {
            String normalized = normalizeCommand(entry);
            if (!normalized.isEmpty()) blocked.add(normalized);
        }
        if (blocked.contains(token)) {
            event.setCancelled(true);
            deny(player, "You cannot use /" + token + " while carrying an Active Mace.");
        }
    }

    public static String normalizeCommand(String raw) {
        if (raw == null) return "";
        String value = raw.trim().toLowerCase(Locale.ROOT);
        while (value.startsWith("/")) value = value.substring(1);
        int space = value.indexOf(' ');
        if (space >= 0) value = value.substring(0, space);
        int colon = value.indexOf(':');
        if (colon >= 0) value = value.substring(colon + 1);
        return value;
    }

    // ------------------------------------------------------------------
    // Utility for other systems
    // ------------------------------------------------------------------

    public boolean isCreative(Player player) {
        return player != null && player.getGameMode() == GameMode.CREATIVE;
    }
}
