package dev.activemaces.gui.framework;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.gui.menus.AuditLogMenu;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Universal 6-row × 9-column Double-Chest menu. Slots 0-8 are the styled header, slots 9-44
 * frame a 4×7 inner content grid and slots 45-53 are the persistent navigation/action footer.
 */
public abstract class AbstractDoubleChestMenu implements InventoryHolder {

    public static final int SIZE = 54;
    public static final int[] INNER_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
    };
    public static final int[] SIDE_BORDER_SLOTS = {9, 17, 18, 26, 27, 35, 36, 44};
    public static final int[] HEADER_SLOTS = {0, 1, 2, 3, 5, 6, 7, 8};
    public static final int CONTENT_PER_PAGE = 28;

    protected final ActiveMacesPlugin plugin;
    protected final Player viewer;
    private final Inventory inventory;
    private int page;

    protected AbstractDoubleChestMenu(ActiveMacesPlugin plugin, Player viewer, String title) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, SIZE, Text.parse(title));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public ActiveMacesPlugin plugin() {
        return plugin;
    }

    public Player viewer() {
        return viewer;
    }

    public int page() {
        return page;
    }

    public void setPage(int page) {
        this.page = Math.max(0, page);
    }

    // ------------------------------------------------------------------
    // Subclass API
    // ------------------------------------------------------------------

    /** Header banner title (MiniMessage). */
    protected abstract String bannerTitle();

    /** Content items for the current state. Paginated automatically, 28 per page. */
    protected abstract List<GuiItem> content();

    protected Material bannerMaterial() {
        return Material.NETHER_STAR;
    }

    protected List<String> bannerLore() {
        return new ArrayList<>();
    }

    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return null;
    }

    /** Config section reset by the footer context action. Null hides the reset action. */
    protected String resetSectionId() {
        return null;
    }

    /** Performs the actual category reset. Override when a category spans multiple config sections. */
    protected void resetCategory() {
        String section = resetSectionId();
        if (section != null) plugin.config().resetSection(section);
    }

    /** Override to replace footer slot 47 (for example with a filter or page toggle). */
    protected GuiItem contextAction() {
        String section = resetSectionId();
        if (section == null) return null;
        String pretty = section.substring(0, 1).toUpperCase() + section.substring(1);
        return GuiItem.of(ItemBuilder.of(Material.LAVA_BUCKET)
                .name("<red><bold>Reset " + pretty + " to Defaults</bold></red>")
                .lore("<gray>Restore every setting in this category</gray>")
                .lore("<gray>to its built-in default value.</gray>")
                .blank()
                .lore("<yellow>Shift + Left-Click <dark_gray>»</dark_gray> <red>Confirm reset</red>")
                .build(), ctx -> {
            if (!ctx.shiftLeft()) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<yellow>Shift + Left-Click to reset the <white>" + pretty + "</white> category to defaults.</yellow>"));
                GuiSounds.click(ctx.player());
                return;
            }
            AbstractDoubleChestMenu parent = this;
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Reset " + pretty, List.of(
                    "Reset every <white>" + pretty + "</white> option to its built-in default.",
                    "Tracked maces, audit history and custom presets are never deleted."),
                    Material.LAVA_BUCKET, "Reset " + pretty + " to Defaults", player -> {
                resetCategory();
                plugin.afterConfigReload("reset:" + section);
                player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>" + pretty + " reset to defaults.</green>"));
                GuiSounds.save(player);
            }, () -> parent));
        });
    }

    /** Override for a different footer slot 51 shortcut. */
    protected GuiItem quickShortcut() {
        return GuiItem.of(ItemBuilder.of(Material.KNOWLEDGE_BOOK)
                .name("<gradient:#ffcc33:#ff7b00><bold>Audit Log</bold></gradient>")
                .lore("<gray>Browse recent tracked-mace history.</gray>")
                .blank()
                .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open Audit Log</gray>")
                .build(), ctx -> plugin.guiManager().open(ctx.player(), new AuditLogMenu(plugin, ctx.player(), 0)));
    }

    protected boolean canSaveReload() {
        return true;
    }

    /** Extra pages beyond those implied by content() (used by the two-page recipe editor). */
    protected int customPageCount() {
        return 0;
    }

    /** True when the menu places clickable icons outside the default 4×7 slice order. */
    protected boolean customLayoutActive() {
        return false;
    }

    /** Default placement slices content() into the 4×7 inner grid. */
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        int offset = page * CONTENT_PER_PAGE;
        for (int index = 0; index < CONTENT_PER_PAGE; index++) {
            int contentIndex = offset + index;
            if (contentIndex >= content.size()) break;
            GuiItem item = content.get(contentIndex);
            if (item != null && item.icon() != null) items[INNER_SLOTS[index]] = item.icon().clone();
        }
    }

    /** Called for allowed drag handling (default: none). */
    public boolean handleDrag(InventoryDragEvent event) {
        return false;
    }

    public void onClose(Player player) {
    }

    public void onOpen(Player player) {
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    public final void render() {
        List<GuiItem> content = content();
        if (content == null) content = List.of();
        int pages = Math.max(1, Math.max(customPageCount(), (int) Math.ceil(content.size() / (double) CONTENT_PER_PAGE)));
        if (page >= pages) page = pages - 1;
        if (page < 0) page = 0;

        ItemStack[] items = new ItemStack[SIZE];
        for (int slot : SIDE_BORDER_SLOTS) items[slot] = borderPane(Material.GRAY_STAINED_GLASS_PANE);
        for (int slot : HEADER_SLOTS) items[slot] = borderPane(Material.BLACK_STAINED_GLASS_PANE);

        items[4] = buildBanner();
        placeContent(items, content, page, pages);
        buildFooter(items, content, pages);
        inventory.setContents(items);
    }

    public final void refresh() {
        if (!plugin.isEnabled()) return;
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin, this::refresh);
            return;
        }
        render();
        if (viewer != null && viewer.isOnline() && viewer.getOpenInventory().getTopInventory().getHolder() == this) {
            viewer.updateInventory();
        }
    }

    private ItemStack borderPane(Material material) {
        return ItemBuilder.of(material).name(" ").hideTooltip(true).build();
    }

    private ItemStack buildBanner() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Server status: <green>" + plugin.tracker().activeCount() + "</green><gray>/</gray>" + (cfg.scarcity.maxTotalMaces < 0 ? "<gold>∞</gold>" : "<yellow>" + cfg.scarcity.maxTotalMaces + "</yellow>") + " <gray>maces active</gray>");
        lore.add("<gray>Claimed: <aqua>Density " + plugin.scarcity().claimedCount(MaceEnchant.DENSITY) + "</aqua> <dark_gray>|</dark_gray> <red>Breach " + plugin.scarcity().claimedCount(MaceEnchant.BREACH) + "</red> <dark_gray>|</dark_gray> <light_purple>Wind Burst " + plugin.scarcity().claimedCount(MaceEnchant.WIND_BURST) + "</light_purple>");
        lore.add("<gray>Storage: <white>" + cfg.storage.policy.label + "</white> <dark_gray>|</dark_gray> <gray>Ascension lock: " + (plugin.scarcity().isAscensionLocked() ? "<red>ACTIVE</red>" : "<green>open</green>") + "</gray>");
        lore.add("");
        lore.addAll(bannerLore());
        if (!lore.isEmpty() && !lore.get(lore.size() - 1).isEmpty()) lore.add("");
        lore.add("<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━");
        lore.add("<dark_gray>Left-Click <gray>toggle / cycle / increase");
        lore.add("<dark_gray>Right-Click <gray>cycle back / decrease");
        lore.add("<dark_gray>Shift-Click <gray>fast steps (+5 / +1.0)");
        lore.add("<dark_gray>Q <gray>reset default / -1 unlimited");
        lore.add("<dark_gray>Middle-Click <gray>type an exact value in chat");
        lore.add("<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━");
        return ItemBuilder.of(bannerMaterial())
                .name("<gradient:#ffcc33:#ff7b00><bold>" + bannerTitle() + "</bold></gradient>")
                .lore(lore).glow(true).build();
    }

    private void buildFooter(ItemStack[] items, List<GuiItem> content, int pages) {
        // 45 — Back / Codex preview
        items[45] = ItemBuilder.of(Material.ARROW)
                .name("<yellow><bold>Back</bold></yellow>")
                .lore("<gray>Return to the parent menu.</gray>")
                .lore(backSupplier() == null && this instanceof dev.activemaces.gui.menus.MainHubMenu ? "<gray>Preview the read-only Player Codex.</gray>" : "")
                .build();

        // 46 — Main Hub
        items[46] = ItemBuilder.of(Material.NETHER_STAR)
                .name("<gradient:#ffcc33:#ff7b00><bold>Main Hub</bold></gradient>")
                .lore("<gray>Jump straight to the dashboard.</gray>")
                .build();

        // 47 — Context action
        GuiItem context = contextAction();
        if (context != null && context.icon() != null) {
            items[47] = context.icon().clone();
        } else {
            items[47] = ItemBuilder.of(Material.GRAY_STAINED_GLASS_PANE).name(" ").hideTooltip(true).build();
        }

        // 48 — Previous page
        if (page > 0) {
            items[48] = ItemBuilder.of(Material.SPECTRAL_ARROW).name("<yellow><bold>Previous Page</bold></yellow>")
                    .lore("<gray>Page " + page + " of " + pages + "</gray>").build();
        } else {
            items[48] = ItemBuilder.of(Material.GRAY_DYE).name("<dark_gray>Previous Page</dark_gray>")
                    .lore(pages > 1 ? "<dark_gray>You are on the first page.</dark_gray>" : "<dark_gray>Everything fits on one page.</dark_gray>").build();
        }

        // 49 — Page / live status
        items[49] = buildStatusItem(pages);

        // 50 — Next page
        if (page + 1 < pages) {
            items[50] = ItemBuilder.of(Material.SPECTRAL_ARROW).name("<yellow><bold>Next Page</bold></yellow>")
                    .lore("<gray>Page " + (page + 2) + " of " + pages + "</gray>").build();
        } else {
            items[50] = ItemBuilder.of(Material.GRAY_DYE).name("<dark_gray>Next Page</dark_gray>")
                    .lore(pages > 1 ? "<dark_gray>You are on the last page.</dark_gray>" : "<dark_gray>Everything fits on one page.</dark_gray>").build();
        }

        // 51 — Quick shortcut
        GuiItem shortcut = quickShortcut();
        items[51] = shortcut == null ? borderPane(Material.GRAY_STAINED_GLASS_PANE) : shortcut.icon().clone();

        // 52 — Save & Reload
        if (canSaveReload()) {
            items[52] = ItemBuilder.of(Material.EMERALD)
                    .name("<green><bold>Save & Reload</bold></green>")
                    .lore("<gray>Every GUI edit is already applied live</gray>")
                    .lore("<gray>and saved automatically after 0.75s.</gray>")
                    .blank()
                    .lore("<green>Left-Click <dark_gray>»</dark_gray> <white>Force-save config.yml now</white>")
                    .lore("<yellow>Shift + Right-Click <dark_gray>»</dark_gray> <white>Reload config.yml from disk</white>")
                    .build();
        } else {
            items[52] = ItemBuilder.of(Material.GRAY_DYE)
                    .name("<gray><bold>Read-Only View</bold></gray>")
                    .lore("<gray>Only administrators can change settings.</gray>")
                    .build();
        }

        // 53 — Close
        items[53] = ItemBuilder.of(Material.BARRIER)
                .name("<red><bold>Close</bold></red>")
                .lore("<gray>Close the menu.</gray>")
                .build();

        // Click handling is performed by slot in handleClick(); no closures stored on items.
    }

    private ItemStack buildStatusItem(int pages) {
        ActiveMacesConfig cfg = plugin.config().get();
        boolean multi = pages > 1;
        ScarcityEngine scarcity = plugin.scarcity();
        List<String> lore = new ArrayList<>();
        if (multi) {
            lore.add("<gray>Page <yellow>" + (page + 1) + "</yellow><gray>/</gray><yellow>" + pages + "</yellow>");
            lore.add("");
        }
        lore.add("<gray>Active maces: <white>" + plugin.tracker().activeCount() + "</white> <dark_gray>|</dark_gray> <gray>Remaining: " + (scarcity.remainingGlobal() < 0 ? "<gold>∞</gold>" : "<green>" + scarcity.remainingGlobal() + "</green>") + "</gray>");
        lore.add("<gray>Plain: <white>" + scarcity.plainCount() + "</white><gray>/</gray><white>" + (cfg.scarcity.maxUnenchantedMaces < 0 ? "∞" : cfg.scarcity.maxUnenchantedMaces) + "</white> <dark_gray>|</dark_gray> <gray>Per player: <white>" + (cfg.scarcity.maxPerPlayer < 0 ? "∞" : cfg.scarcity.maxPerPlayer) + "</white>");
        lore.add("<gray>Storage: <white>" + cfg.storage.policy.label + "</white> <dark_gray>|</dark_gray> <gray>Purge lock: " + (scarcity.isAscensionLocked() ? "<red>ON</red>" : "<green>OFF</green>") + "</gray>");
        lore.add("<gray>Density <aqua>" + scarcity.claimedCount(MaceEnchant.DENSITY) + "</aqua><gray>/</gray>" + quotaText(cfg, MaceEnchant.DENSITY) + " <dark_gray>|</dark_gray> <gray>Breach <red>" + scarcity.claimedCount(MaceEnchant.BREACH) + "</red><gray>/</gray>" + quotaText(cfg, MaceEnchant.BREACH) + " <dark_gray>|</dark_gray> <gray>Wind <light_purple>" + scarcity.claimedCount(MaceEnchant.WIND_BURST) + "</light_purple><gray>/</gray>" + quotaText(cfg, MaceEnchant.WIND_BURST));
        return ItemBuilder.of(multi ? Material.BOOK : Material.COMPASS)
                .name(multi ? "<gradient:#ffcc33:#ff7b00><bold>Page " + (page + 1) + " / " + pages + "</bold></gradient>" : "<aqua><bold>Live Status</bold></aqua>")
                .lore(lore).build();
    }

    private static String quotaText(ActiveMacesConfig cfg, MaceEnchant enchant) {
        int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
        if (quota < 0) return "<gold>∞</gold>";
        if (quota == 0) return "<red>banned</red>";
        return "<yellow>" + quota + "</yellow>";
    }

    // ------------------------------------------------------------------
    // Click dispatch
    // ------------------------------------------------------------------

    public final void handleClick(ClickContext ctx) {
        int slot = ctx.slot();
        if (slot < 0 || slot >= SIZE) return;

        if (slot == 45) {
            Supplier<AbstractDoubleChestMenu> back = backSupplier();
            if (back != null) {
                AbstractDoubleChestMenu parent = back.get();
                if (parent != null) {
                    plugin.guiManager().open(ctx.player(), parent);
                    return;
                }
            }
            ctx.player().closeInventory();
            return;
        }
        if (slot == 46) {
            if (this instanceof dev.activemaces.gui.menus.MainHubMenu) {
                GuiSounds.click(ctx.player());
                refresh();
            } else if (ctx.player().hasPermission("activemaces.admin")) {
                plugin.guiManager().open(ctx.player(), new dev.activemaces.gui.menus.MainHubMenu(plugin, ctx.player()));
            } else {
                ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<red>The admin dashboard is restricted to administrators.</red>"));
                GuiSounds.error(ctx.player());
            }
            return;
        }
        if (slot == 47) {
            GuiItem context = contextAction();
            if (context != null && context.action() != null) context.action().accept(ctx);
            return;
        }
        if (slot == 48) {
            if (page > 0) {
                page--;
                GuiSounds.click(ctx.player());
                refresh();
            }
            return;
        }
        if (slot == 50) {
            int pages = Math.max(1, Math.max(customPageCount(), (int) Math.ceil(content().size() / (double) CONTENT_PER_PAGE)));
            if (page + 1 < pages) {
                page++;
                GuiSounds.click(ctx.player());
                refresh();
            }
            return;
        }
        if (slot == 51) {
            GuiItem shortcut = quickShortcut();
            if (shortcut != null && shortcut.action() != null) shortcut.action().accept(ctx);
            return;
        }
        if (slot == 52) {
            if (!canSaveReload()) return;
            if (ctx.shiftRight()) {
                plugin.reloadFromDisk();
                plugin.afterConfigReload("gui reload");
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>config.yml reloaded from disk and applied live.</green>"));
                GuiSounds.save(ctx.player());
                refresh();
            } else {
                plugin.config().flushNow();
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>config.yml saved to disk.</green>"));
                GuiSounds.save(ctx.player());
            }
            return;
        }
        if (slot == 53) {
            ctx.player().closeInventory();
            return;
        }

        // Content slots
        List<GuiItem> content = content();
        int pages = Math.max(1, Math.max(customPageCount(), (int) Math.ceil(content.size() / (double) CONTENT_PER_PAGE)));
        if (customLayoutActive()) {
            handleCustomContentClick(ctx, content, pages);
            return;
        }
        int innerIndex = innerIndexOf(slot);
        if (innerIndex < 0) return;
        int contentIndex = page * CONTENT_PER_PAGE + innerIndex;
        if (contentIndex < 0 || contentIndex >= content.size()) return;
        GuiItem item = content.get(contentIndex);
        if (item != null && item.action() != null) {
            item.action().accept(ctx);
        }
    }

    /** Hook for menus that place content outside the default slice (recipe editor, confirmation modal). */
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        int innerIndex = innerIndexOf(ctx.slot());
        if (innerIndex < 0) return;
        int contentIndex = page * CONTENT_PER_PAGE + innerIndex;
        if (contentIndex >= 0 && contentIndex < content.size()) {
            GuiItem item = content.get(contentIndex);
            if (item != null && item.action() != null) item.action().accept(ctx);
        }
    }

    public static int innerIndexOf(int slot) {
        for (int i = 0; i < INNER_SLOTS.length; i++) {
            if (INNER_SLOTS[i] == slot) return i;
        }
        return -1;
    }
}
