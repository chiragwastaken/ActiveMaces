package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.StoragePolicy;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.storage.ContainerKind;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Menu 4 — Storage Modes, Anti-Hoarding & Blocked Commands (paginated).
 */
public final class StorageMenu extends AbstractDoubleChestMenu {

    public StorageMenu(ActiveMacesPlugin plugin, Player viewer, int page) {
        super(plugin, viewer, "<gradient:#b388ff:#7c4dff><bold>Storage</bold></gradient> <dark_gray>»</dark_gray> <white>Anti-Hoarding & Command Blocks</white>");
        setPage(page);
    }

    @Override
    protected String bannerTitle() {
        return "STORAGE MODES, ANTI-HOARDING & COMMAND BLOCKS";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.ENDER_CHEST;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "storage";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Storage s = cfg.storage;
        List<GuiItem> items = new ArrayList<>();

        // Five one-click Storage Policy selectors.
        for (StoragePolicy policy : StoragePolicy.values()) {
            boolean active = s.policy == policy;
            Material icon = switch (policy) {
                case INVENTORY_ONLY -> Material.MACE;
                case ENDER_CHEST_ONLY -> Material.ENDER_CHEST;
                case WORLD_CHESTS_ONLY -> Material.CHEST;
                case UNRESTRICTED -> Material.SHULKER_BOX;
                case CUSTOM -> Material.COMPARATOR;
            };
            items.add(GuiItem.of(ItemBuilder.of(icon)
                    .name((active ? "<green><bold>▸ " : "<white><bold>") + policy.label + (active ? " (ACTIVE)" : "") + "</bold></" + (active ? "green" : "white") + ">")
                    .lore("<gray>" + policy.description + "</gray>")
                    .lore("<dark_gray>Mode: <white>" + policy.name() + "</white>")
                    .blank()
                    .lore(active ? "<green>Currently selected.</green>" : "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Apply this policy preset</gray>")
                    .glow(active).build(), ctx -> {
                if (active) {
                    GuiSounds.click(ctx.player());
                    return;
                }
                plugin.config().applyStoragePolicy(policy);
                GuiSounds.toggle(ctx.player(), true);
                ctx.player().sendActionBar(dev.activemaces.util.Text.parse(plugin.config().get().prefix + "<green>Storage policy set to <white>" + policy.label + "</white>.</green>"));
                refresh();
            }));
        }

        // Granular storage toggles.
        addContainerToggle(items, s, "Ender Chests", Material.ENDER_CHEST, s.allowEnderChests,
                List.of("<gray>Personal Ender Chest storage."), (st, v) -> st.allowEnderChests = v);
        addContainerToggle(items, "Shulker Boxes", safe("PURPLE_SHULKER_BOX", "CHEST"), s.allowShulkerBoxes,
                List.of("<gray>Placing or opening Shulker Boxes with maces.", "<gray>Also blocks moving Shulkers that contain a Mace."), (st, v) -> st.allowShulkerBoxes = v);
        addContainerToggle(items, "Bundles", Material.BUNDLE, s.allowBundles,
                List.of("<gray>1.21.2+ bundle click/insert and bundle use.", "<gray>Blocks carrying a Mace in a Bundle."), (st, v) -> st.allowBundles = v);
        addContainerToggle(items, "Normal Chests", Material.CHEST, s.allowChests,
                List.of("<gray>Standard single and double chests."), (st, v) -> st.allowChests = v);
        addContainerToggle(items, "Trapped Chests", Material.TRAPPED_CHEST, s.allowTrappedChests,
                List.of("<gray>Trapped chests used as storage."), (st, v) -> st.allowTrappedChests = v);
        addContainerToggle(items, "Barrels", Material.BARREL, s.allowBarrels,
                List.of("<gray>Barrel storage."), (st, v) -> st.allowBarrels = v);
        addContainerToggle(items, "Hoppers", Material.HOPPER, s.allowHoppers,
                List.of("<gray>Hopper pull/push movement of maces."), (st, v) -> st.allowHoppers = v);
        addContainerToggle(items, "Droppers & Dispensers", Material.DROPPER, s.allowDroppersDispensers,
                List.of("<gray>Dropper/dispenser movement and insertion."), (st, v) -> st.allowDroppersDispensers = v);
        addContainerToggle(items, "Auto-Crafters", Material.CRAFTER, s.allowAutoCrafters,
                List.of("<gray>Crafter blocks: Heavy Core insertion, mace movement", "<gray>and automated mace crafting are blocked when OFF."), (st, v) -> st.allowAutoCrafters = v);
        addContainerToggle(items, "Item Frames & Glow Item Frames", Material.ITEM_FRAME, s.allowItemFrames,
                List.of("<gray>Placing a mace into frames or interacting", "<gray>with frames while carrying one."), (st, v) -> st.allowItemFrames = v);
        addContainerToggle(items, "Armor Stands", Material.ARMOR_STAND, s.allowArmorStands,
                List.of("<gray>Storing maces as armor-stand equipment."), (st, v) -> st.allowArmorStands = v);
        addContainerToggle(items, "Decorated Pots", Material.DECORATED_POT, s.allowDecoratedPots,
                List.of("<gray>Decorated pot storage (1.20.3+)."), (st, v) -> st.allowDecoratedPots = v);
        addContainerToggle(items, "Wooden Shelves (1.21.9+ / 26.x)", safe("OAK_SHELF", "BOOKSHELF"), s.allowWoodenShelves,
                List.of("<gray>Forward-compatible shelf guard for 1.21.9+ / 26.x", "<gray>blocks whose material ends in <white>_SHELF</white>."), (st, v) -> st.allowWoodenShelves = v);
        addContainerToggle(items, "Copper Chests (1.21.9+ / 26.x)", safe("COPPER_CHEST", "CHEST"), s.allowCopperChests,
                List.of("<gray>Forward-compatible copper chest guard for", "<gray>1.21.9+ / 26.x (all oxidation/waxed variants)."), (st, v) -> st.allowCopperChests = v);
        addContainerToggle(items, "Chest & Hopper Minecarts", safe("CHEST_MINECART", "MINECART"), s.allowMinecarts,
                List.of("<gray>Storage minecarts and hopper minecarts."), (st, v) -> st.allowMinecarts = v);
        addContainerToggle(items, "Chest Boats", safe("OAK_CHEST_BOAT", "OAK_BOAT"), s.allowChestBoats,
                List.of("<gray>Chest boats / rafts (1.21.2+)."), (st, v) -> st.allowChestBoats = v);
        addContainerToggle(items, "Donkey / Mule / Llama Chests", Material.CHEST, s.allowDonkeyMuleLlama,
                List.of("<gray>Caravan chest inventories on donkeys, mules,", "<gray>llamas and trader llamas."), (st, v) -> st.allowDonkeyMuleLlama = v);

        // Workstation whitelist.
        items.add(workstationToggle("Workstation: Anvil", Material.ANVIL, s.allowAnvilWorkstation, value -> plugin.config().update(c -> c.storage.allowAnvilWorkstation = value),
                List.of("<gray>Allow opening anvils while carrying a mace.", "<gray>Required for repairs and enchant combining.")));
        items.add(workstationToggle("Workstation: Enchanting Table", Material.ENCHANTING_TABLE, s.allowEnchantingTableWorkstation, value -> plugin.config().update(c -> c.storage.allowEnchantingTableWorkstation = value),
                List.of("<gray>Allow opening enchanting tables while carrying a mace.")));
        items.add(workstationToggle("Workstation: Grindstone", Material.GRINDSTONE, s.allowGrindstoneWorkstation, value -> plugin.config().update(c -> c.storage.allowGrindstoneWorkstation = value),
                List.of("<gray>Allow opening grindstones while carrying a mace.")));
        items.add(workstationToggle("Workstation: Smithing Table", Material.SMITHING_TABLE, s.allowSmithingTableWorkstation, value -> plugin.config().update(c -> c.storage.allowSmithingTableWorkstation = value),
                List.of("<gray>Allow opening smithing tables while carrying a mace.")));

        // Mob pickup blocks.
        items.add(workstationToggle("Mob Pickup: Zombies", Material.ZOMBIE_HEAD, s.allowZombiePickup, value -> plugin.config().update(c -> c.storage.allowZombiePickup = value),
                List.of("<gray>OFF blocks zombies, husks, drowned, zombie villagers", "<gray>and zombified piglins from picking up dropped maces.")));
        items.add(workstationToggle("Mob Pickup: Piglins", safe("PIGLIN_HEAD", "PLAYER_HEAD"), s.allowPiglinPickup, value -> plugin.config().update(c -> c.storage.allowPiglinPickup = value),
                List.of("<gray>OFF blocks piglins and piglin brutes", "<gray>from picking up dropped maces.")));
        items.add(workstationToggle("Mob Pickup: Foxes", Material.SWEET_BERRIES, s.allowFoxPickup, value -> plugin.config().update(c -> c.storage.allowFoxPickup = value),
                List.of("<gray>OFF blocks foxes from picking up dropped maces.")));
        items.add(workstationToggle("Mob Pickup: Allays", Material.AMETHYST_SHARD, s.allowAllayPickup, value -> plugin.config().update(c -> c.storage.allowAllayPickup = value),
                List.of("<gray>OFF blocks allays from collecting dropped maces.")));
        items.add(workstationToggle("Mob Pickup: Copper Golems (1.21.9+)", safe("COPPER_GOLEM_SPAWN_EGG", "COPPER_INGOT"), s.allowCopperGolemPickup, value -> plugin.config().update(c -> c.storage.allowCopperGolemPickup = value),
                List.of("<gray>Forward-compatible guard for Copper Golems", "<gray>in 1.21.9+ / 26.x. OFF blocks pickup.")));

        // Blocked commands manager card.
        List<String> commandLore = new ArrayList<>();
        commandLore.add("<gray>Commands blocked while a player carries an Active Mace.");
        commandLore.add("<gray>Prevents third-party vault/auction stashing and combat teleports.");
        commandLore.add("");
        List<String> blocked = s.blockedCommandsWhileCarrying;
        for (int i = 0; i < Math.min(10, blocked.size()); i++) commandLore.add("<dark_gray>•</dark_gray> <yellow>" + dev.activemaces.util.Text.safe(blocked.get(i)) + "</yellow>");
        if (blocked.size() > 10) commandLore.add("<dark_gray>… and " + (blocked.size() - 10) + " more</dark_gray>");
        if (blocked.isEmpty()) commandLore.add("<red>No commands blocked.</red>");
        commandLore.add("");
        commandLore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open Blocked Commands Manager</gray>");
        items.add(GuiItem.of(ItemBuilder.of(Material.COMMAND_BLOCK)
                .name("<gradient:#ff6b6b:#c92a2a><bold>Blocked Commands While Carrying</bold></gradient> <dark_gray>(" + blocked.size() + ")</dark_gray>")
                .lore(commandLore).glow(!blocked.isEmpty()).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new ListEditorMenu(plugin, ctx.player(), ListEditorMenu.ListKind.BLOCKED_COMMANDS, () -> new StorageMenu(plugin, viewer, page())))));

        return items;
    }

    private void addContainerToggle(List<GuiItem> items, ActiveMacesConfig.Storage s, String label, Material icon, boolean current,
                                    List<String> lore, java.util.function.BiConsumer<ActiveMacesConfig.Storage, Boolean> setter) {
        addContainerToggle(items, label, icon, current, lore, setter);
    }

    private void addContainerToggle(List<GuiItem> items, String label, Material icon, boolean current,
                                    List<String> lore, java.util.function.BiConsumer<ActiveMacesConfig.Storage, Boolean> setter) {
        List<String> allLore = new ArrayList<>(lore);
        allLore.add("<gray>Policy becomes <white>CUSTOM</white> when edited.</gray>");
        items.add(GuiWidgets.toggle(this, "Allow " + label, icon, current, allLore, value -> {
            plugin.config().update(c -> {
                setter.accept(c.storage, value);
                c.storage.policy = StoragePolicy.CUSTOM;
            });
        }));
    }

    private GuiItem workstationToggle(String label, Material icon, boolean current, Consumer<Boolean> setter, List<String> lore) {
        return GuiWidgets.toggle(this, label, icon, current, lore, setter);
    }

    public static Material safe(String preferred, String fallback) {
        Material material = Material.matchMaterial(preferred);
        if (material != null) return material;
        Material fallbackMaterial = Material.matchMaterial(fallback);
        return fallbackMaterial == null ? Material.STONE : fallbackMaterial;
    }

    public static String kindName(ContainerKind kind) {
        return kind.label();
    }
}
