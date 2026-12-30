package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.data.AuditEntry;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ClickContext;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Paginated browser for the SQLite audit_log table.
 */
public final class AuditLogMenu extends AbstractDoubleChestMenu {

    private static final int PAGE_SIZE = 28;

    public AuditLogMenu(ActiveMacesPlugin plugin, Player viewer) {
        this(plugin, viewer, 0);
    }

    public AuditLogMenu(ActiveMacesPlugin plugin, Player viewer, int page) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>Audit Log</bold></gradient> <dark_gray>»</dark_gray> <white>SQLite History</white>");
        setPage(page);
    }

    @Override
    protected String bannerTitle() {
        return "AUDIT LOG BROWSER";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.KNOWLEDGE_BOOK;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of(
                "<gray>Every tracked-mace event is persisted in SQLite audit_log.</gray>",
                "<gray>Automatic Ascension Purges, revocations, destroys,</gray>",
                "<gray>dupe detection, claims, rituals and admin actions are listed here.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new RegistryMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return null;
    }

    @Override
    protected GuiItem contextAction() {
        return null;
    }

    @Override
    protected GuiItem quickShortcut() {
        return GuiItem.of(ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>Open Registry</bold></gradient>")
                .lore("<gray>Jump to the Active & Dropped Maces Registry.</gray>")
                .build(), ctx -> plugin.guiManager().open(ctx.player(), new RegistryMenu(plugin, ctx.player())));
    }

    @Override
    protected int customPageCount() {
        return Math.max(1, (int) Math.ceil(plugin.database().countAudit() / (double) PAGE_SIZE));
    }

    @Override
    protected boolean customLayoutActive() {
        return true;
    }

    @Override
    protected List<GuiItem> content() {
        List<AuditEntry> entries = plugin.database().listAudit(PAGE_SIZE, page() * PAGE_SIZE);
        List<GuiItem> items = new ArrayList<>();
        for (AuditEntry entry : entries) {
            items.add(GuiItem.of(entryIcon(entry), ctx -> {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<gray>Audit #" + entry.id + " <dark_gray>|</dark_gray> <yellow>" + Text.safe(entry.eventType) + "</yellow> <dark_gray>|</dark_gray> <white>" + Text.safe(entry.details) + "</white></gray>"));
            }));
        }
        if (items.isEmpty()) {
            String text = plugin.database().countAudit() == 0
                    ? "No audit entries yet. Forge, claim, purge or revoke a mace to populate the log."
                    : "No entries on this page.";
            items.add(GuiItem.display(ItemBuilder.of(Material.PAPER).name("<gray><bold>Audit log is empty</bold></gray>").lore("<gray>" + text + "</gray>").build()));
        }
        return items;
    }

    private ItemStack entryIcon(AuditEntry entry) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Time: <white>" + Text.dateTime(entry.timestamp) + "</white>");
        lore.add("<gray>Actor: <white>" + Text.safe(entry.actor == null ? "SYSTEM" : entry.actor) + "</white>");
        lore.add("<gray>Mace UUID: <white>" + (entry.maceUuid == null || entry.maceUuid.isBlank() ? "—" : entry.maceUuid.substring(0, Math.min(8, entry.maceUuid.length())) + "…") + "</white>");
        lore.add("");
        lore.add("<gray>Details:</gray>");
        for (String line : wrap(entry.details == null ? "" : entry.details, 42, 5)) {
            lore.add("<white>" + Text.safe(line) + "</white>");
        }
        lore.add("");
        lore.add("<dark_gray>Left-Click to echo full details to chat.</dark_gray>");
        return ItemBuilder.of(iconFor(entry.eventType))
                .name("<yellow><bold>" + Text.safe(entry.eventType) + "</bold></yellow> <dark_gray>#" + entry.id + "</dark_gray>")
                .lore(lore).build();
    }

    private static Material iconFor(String eventType) {
        if (eventType == null) return Material.PAPER;
        return switch (eventType) {
            case "DUPE_DETECTED" -> Material.SHIELD;
            case "ASCENSION_PURGE" -> Material.NETHER_STAR;
            case "MACE_DESTROYED", "MACE_CONSUMED_IN_COMBINATION" -> Material.TNT;
            case "MACE_REVOKED", "MACE_EXPIRED", "LAZY_REVOKE_SWEPT" -> Material.BARRIER;
            case "ENCHANT_CLAIMED", "ENCHANTS_STRIPPED", "GRINDSTONE_CLAIMS_RELEASED" -> Material.ENCHANTED_BOOK;
            case "BOUNTY_CLAIMED" -> Material.GOLD_INGOT;
            case "PRESET_APPLIED", "PRESET_SAVED", "SNAPSHOT_EXPORTED" -> Material.COMPARATOR;
            case "UPDATE_STAGED", "UPDATE_EMPTY_WINDOW", "UPDATE_RESTART_SCHEDULED", "UPDATE_RESTART_DEFERRED", "UPDATE_STAGED_CANCELLED", "UPDATE_MANUAL_APPLY_QUEUED" -> Material.REDSTONE_LAMP;
            case "UPDATE_INSTALLING", "UPDATE_INSTALL_SCHEDULED", "UPDATE_INSTALLED", "UPDATE_APPLIED", "UPDATE_FORCE_APPLY" -> Material.REPEATER;
            case "UPDATE_FAILED" -> Material.BARRIER;
            case "RITUAL_STARTED", "RITUAL_COMPLETED", "RITUAL_CANCELLED" -> Material.BEACON;
            case "VOID_SPITE_TRANSFER", "VOID_SPITE_BOUNCE", "VOID_BOUNCE" -> Material.ENDER_PEARL;
            default -> Material.PAPER;
        };
    }

    private static List<String> wrap(String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        if (text == null) return lines;
        String remaining = text;
        while (!remaining.isEmpty() && lines.size() < maxLines) {
            if (remaining.length() <= width) {
                lines.add(remaining);
                break;
            }
            int cut = remaining.lastIndexOf(' ', width);
            if (cut <= 0) cut = width;
            lines.add(remaining.substring(0, cut));
            remaining = remaining.substring(Math.min(remaining.length(), cut + 1));
        }
        if (!remaining.isEmpty() && !lines.isEmpty()) {
            String last = lines.get(lines.size() - 1);
            lines.set(lines.size() - 1, last.substring(0, Math.max(0, last.length() - 3)) + "...");
        }
        return lines;
    }

    @Override
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        for (int i = 0; i < PAGE_SIZE && i < content.size(); i++) {
            GuiItem item = content.get(i);
            if (item != null && item.icon() != null) items[INNER_SLOTS[i]] = item.icon().clone();
        }
    }

    @Override
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        int index = innerIndexOf(ctx.slot());
        if (index >= 0 && index < content.size()) {
            GuiItem item = content.get(index);
            if (item != null && item.action() != null) item.action().accept(ctx);
        }
    }
}
