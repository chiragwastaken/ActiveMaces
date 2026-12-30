package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.data.LocationType;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ClickContext;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Menu 11 — Active & Dropped Maces Registry (+ persistent filter tabs and Audit Log card).
 */
public final class RegistryMenu extends AbstractDoubleChestMenu {

    public enum Filter {
        ACTIVE("Active", Material.MACE),
        DROPPED("Dropped in World", Material.ITEM_FRAME),
        REVOKED("Revoked / Expired", Material.BARRIER),
        DESTROYED("Destroyed", Material.TNT),
        ALL("All Records", Material.CHEST);

        public final String label;
        public final Material icon;

        Filter(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    private static final int[] TAB_SLOTS = {10, 11, 12, 13, 14, 15};
    private static final int AUDIT_SLOT = 15;
    private static final int[] RECORD_SLOTS = {16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};
    private static final int RECORDS_PER_PAGE = 22;

    private Filter filter;

    public RegistryMenu(ActiveMacesPlugin plugin, Player viewer) {
        this(plugin, viewer, Filter.ACTIVE);
    }

    public RegistryMenu(ActiveMacesPlugin plugin, Player viewer, Filter filter) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>Registry</bold></gradient> <dark_gray>»</dark_gray> <white>Active & Dropped Maces</white>");
        this.filter = filter == null ? Filter.ACTIVE : filter;
    }

    @Override
    protected String bannerTitle() {
        return "TRACKED MACES REGISTRY";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.MACE;
    }

    @Override
    protected List<String> bannerLore() {
        int active = 0, dropped = 0;
        for (MaceRecord record : plugin.tracker().allRecords()) {
            if (record.isActive() && record.locationType == LocationType.DROPPED) dropped++;
            else if (record.isActive()) active++;
        }
        return List.of(
                "<gray>Filter: <white>" + filter.label + "</white> <dark_gray>|</dark_gray> <gray>Active: <green>" + active + "</green> <dark_gray>|</dark_gray> <gray>Dropped: <yellow>" + dropped + "</yellow>",
                "<gray>Left-Click <white>teleport</white> <dark_gray>|</dark_gray> <gray>Right-Click <white>inspect</white> <dark_gray>|</dark_gray> <gray>Shift+Right <red>revoke</red>",
                "<gray>Persistent tabs live on the top row; page with the footer arrows.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return null;
    }

    @Override
    protected boolean customLayoutActive() {
        return true;
    }

    @Override
    protected int customPageCount() {
        return Math.max(1, (int) Math.ceil(matching().size() / (double) RECORDS_PER_PAGE));
    }

    @Override
    protected GuiItem contextAction() {
        return GuiItem.of(ItemBuilder.of(Material.HOPPER)
                .name("<gradient:#ffcc33:#ff7b00><bold>Cycle Registry Filter</bold></gradient> <dark_gray>»</dark_gray> <white>" + filter.label + "</white>")
                .lore("<gray>Current filter: <white>" + filter.label + "</white> <dark_gray>|</dark_gray> <gray>Matching: <white>" + matching().size() + "</white>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Next filter</gray> <dark_gray>|</dark_gray> <yellow>Right-Click <dark_gray>»</dark_gray> <gray>Previous filter</gray>")
                .build(), ctx -> {
            Filter[] values = Filter.values();
            int next = ctx.right() ? (filter.ordinal() - 1 + values.length) % values.length : (filter.ordinal() + 1) % values.length;
            filter = values[next];
            setPage(0);
            GuiSounds.click(ctx.player());
            refresh();
        });
    }

    @Override
    protected GuiItem quickShortcut() {
        return GuiItem.of(ItemBuilder.of(Material.ITEM_FRAME)
                .name("<yellow><bold>Dropped Maces</bold></yellow>")
                .lore("<gray>Jump straight to maces currently lying in the world.</gray>")
                .build(), ctx -> {
            filter = Filter.DROPPED;
            setPage(0);
            GuiSounds.click(ctx.player());
            refresh();
        });
    }

    private List<MaceRecord> matching() {
        List<MaceRecord> result = new ArrayList<>();
        for (MaceRecord record : plugin.tracker().allRecords()) {
            boolean include = switch (filter) {
                case ACTIVE -> record.isActive() && record.locationType != LocationType.DROPPED;
                case DROPPED -> record.isActive() && record.locationType == LocationType.DROPPED;
                case REVOKED -> record.state == MaceState.REVOKED || record.state == MaceState.EXPIRED;
                case DESTROYED -> record.state == MaceState.DESTROYED;
                case ALL -> true;
            };
            if (include) result.add(record);
        }
        return result;
    }

    @Override
    protected List<GuiItem> content() {
        List<GuiItem> items = new ArrayList<>();
        for (MaceRecord record : matching()) {
            items.add(GuiItem.of(recordIcon(record), ctx -> {
            }));
        }
        return items;
    }

    private ItemStack recordIcon(MaceRecord record) {
        boolean online = false;
        if (record.holderUuid != null) {
            try {
                online = Bukkit.getPlayer(UUID.fromString(record.holderUuid)) != null;
            } catch (Exception ignored) {
            }
        }
        String holder = record.holderName == null || record.holderName.isBlank() ? "None" : record.holderName;
        String holderStatus = record.holderUuid == null ? "<dark_gray>no holder</dark_gray>" : (online ? "<green>online</green>" : "<red>offline</red>");
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Serial: <white>#" + record.serialNumber + "</white> <dark_gray>|</dark_gray> <gray>UUID: <white>" + record.shortUuid() + "…</white>");
        lore.add("<gray>State: <white>" + record.state.name() + "</white> <dark_gray>|</dark_gray> <gray>Location: <white>" + record.locationType.name() + "</white>");
        lore.add("<gray>Holder: <white>" + Text.safe(holder) + "</white> (" + holderStatus + "<gray>)</gray>");
        lore.add("<gray>Claims: <aqua>" + Text.safe(MaceTracker.formatClaims(record)) + "</aqua>");
        lore.add("<gray>World: <aqua>" + (record.lastWorld == null ? "unknown" : Text.safe(record.lastWorld)) + "</aqua> <gray>@</gray> <yellow>" + Text.number(record.lastX) + ", " + Text.number(record.lastY) + ", " + Text.number(record.lastZ) + "</yellow>");
        lore.add("<gray>PvP kills: <white>" + record.kills + "</white> <dark_gray>|</dark_gray> <gray>Kill-streak: <gold>" + record.killStreak + "</gold> <dark_gray>|</dark_gray> <gray>Best smash: <yellow>" + Text.number(record.maxSmashDamage) + " HP</yellow>");
        lore.add("<gray>Forger: <white>" + Text.safe(record.forgerName == null ? "Unknown" : record.forgerName) + "</white> <dark_gray>|</dark_gray> <gray>Last seen: <white>" + Text.dateTime(record.lastSeenAt) + "</white>");
        lore.add("<gray>Expiry: " + expiryText(record) + "</gray>");
        if (record.pendingStrip) lore.add("<yellow>Pending lazy strip on next holder scan.</yellow>");
        if (record.expiryDropPending) lore.add("<yellow>Expiry drop pending holder login.</yellow>");
        lore.add("");
        lore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Teleport to holder / coordinates</gray>");
        lore.add("<yellow>Right-Click <dark_gray>»</dark_gray> <gray>Open Mace Inspector</gray>");
        lore.add("<red>Shift + Right-Click <dark_gray>»</dark_gray> <gray>Confirm revoke & free slot</gray>");
        return ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>" + record.tier().label() + " Mace #" + record.serialNumber + "</bold></gradient> <dark_gray>[</dark_gray><white>" + record.state.name() + "</white><dark_gray>]</dark_gray>")
                .lore(lore).glow(record.isActive()).build();
    }

    private String expiryText(MaceRecord record) {
        if (!record.isActive()) return "<dark_gray>not applicable</dark_gray>";
        ActiveMacesConfig cfg = plugin.config().get();
        if (record.locationType == LocationType.DROPPED) {
            int despawn = cfg.death.droppedMaceDespawnSeconds;
            if (despawn < 0) return "<green>Never despawns</green>";
            long remaining = despawn * 1000L - (System.currentTimeMillis() - record.lastSeenAt);
            if (remaining <= 0) return "<red>Despawn imminent</red>";
            return "<yellow>" + Text.duration(remaining) + "</yellow> <gray>until despawn</gray>";
        }
        int hours = cfg.death.inactivityExpiryHours;
        if (hours <= 0) return "<green>Inactivity expiry off</green>";
        long remaining = record.lastSeenAt + hours * 3600_000L - System.currentTimeMillis();
        if (remaining <= 0) return "<red>Expired (sweep pending)</red>";
        return "<yellow>" + Text.duration(remaining) + "</yellow> <gray>inactivity countdown</gray>";
    }

    @Override
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        // Persistent tabs.
        Filter[] filters = Filter.values();
        for (int i = 0; i < 5; i++) {
            Filter f = filters[i];
            boolean active = f == filter;
            long count = countFor(f);
            items[TAB_SLOTS[i]] = ItemBuilder.of(f.icon)
                    .name((active ? "<green><bold>▸ " : "<white><bold>") + f.label + (active ? " (ACTIVE)" : "") + "</bold></" + (active ? "green" : "white") + ">")
                    .lore("<gray>Show: <white>" + f.label + "</white> <dark_gray>|</dark_gray> <gray>Records: <white>" + count + "</white>")
                    .lore(active ? "<green>Current tab.</green>" : "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Switch tab</gray>")
                    .glow(active).build();
        }
        items[AUDIT_SLOT] = ItemBuilder.of(Material.KNOWLEDGE_BOOK)
                .name("<gradient:#ffcc33:#ff7b00><bold>View Audit Log</bold></gradient>")
                .lore("<gray>Entries: <white>" + plugin.database().countAudit() + "</white>")
                .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Browse audit history</gray>").build();

        // Paged records in the remaining 22 inner slots.
        int offset = page * RECORDS_PER_PAGE;
        for (int i = 0; i < RECORD_SLOTS.length; i++) {
            int index = offset + i;
            if (index >= content.size()) break;
            GuiItem item = content.get(index);
            if (item != null && item.icon() != null) items[RECORD_SLOTS[i]] = item.icon().clone();
        }
        if (content.isEmpty()) {
            items[RECORD_SLOTS[3]] = ItemBuilder.of(Material.PAPER)
                    .name("<gray><bold>No maces match this filter</bold></gray>")
                    .lore("<gray>Try another tab or mint a mace with</gray> <white>/am give &lt;player&gt; plain</white><gray>.</gray>")
                    .build();
        }
    }

    private long countFor(Filter f) {
        long count = 0;
        for (MaceRecord record : plugin.tracker().allRecords()) {
            boolean include = switch (f) {
                case ACTIVE -> record.isActive() && record.locationType != LocationType.DROPPED;
                case DROPPED -> record.isActive() && record.locationType == LocationType.DROPPED;
                case REVOKED -> record.state == MaceState.REVOKED || record.state == MaceState.EXPIRED;
                case DESTROYED -> record.state == MaceState.DESTROYED;
                case ALL -> true;
            };
            if (include) count++;
        }
        return count;
    }

    @Override
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        int slot = ctx.slot();
        for (int i = 0; i < 5; i++) {
            if (slot == TAB_SLOTS[i]) {
                filter = Filter.values()[i];
                setPage(0);
                GuiSounds.click(ctx.player());
                refresh();
                return;
            }
        }
        if (slot == AUDIT_SLOT) {
            plugin.guiManager().open(ctx.player(), new AuditLogMenu(plugin, ctx.player(), 0));
            return;
        }
        int recordIndex = -1;
        for (int i = 0; i < RECORD_SLOTS.length; i++) {
            if (RECORD_SLOTS[i] == slot) {
                recordIndex = i;
                break;
            }
        }
        if (recordIndex < 0) return;
        List<MaceRecord> matches = matching();
        int index = page() * RECORDS_PER_PAGE + recordIndex;
        if (index < 0 || index >= matches.size()) return;
        MaceRecord record = matches.get(index);
        final Filter returnFilter = filter;
        final int returnPage = page();

        if (ctx.shiftRight()) {
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Revoke Mace #" + record.serialNumber,
                    List.of("Mark <white>" + record.tier().label() + " Mace #" + record.serialNumber + "</white> as <red>REVOKED</red>.",
                            "Every loaded copy is deleted immediately; offline copies are withheld lazily on next scan.",
                            "Its global slot and all claimed enchant quotas reopen instantly.",
                            "Audit entry <white>MACE_REVOKED</white> is recorded."),
                    Material.MACE, "Revoke & Free Slot", player -> {
                        if (!record.isActive()) {
                            player.sendMessage(Text.parse(plugin.config().get().prefix + "<yellow>Mace #" + record.serialNumber + " is already " + record.state.name() + ".</yellow>"));
                            return;
                        }
                        int removed = plugin.scarcity().revokeMace(record, MaceState.REVOKED, "admin_revoke", player.getName(), false, false);
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Revoked Mace #" + record.serialNumber + " — removed " + removed + " loaded copy/copies. Slot and claims freed.</green>"));
                        GuiSounds.save(player);
                    }, () -> new RegistryMenu(plugin, viewer, returnFilter)));
            return;
        }

        if (ctx.right()) {
            plugin.guiManager().open(ctx.player(), new MaceInspectorMenu(plugin, ctx.player(), record.maceUuid,
                    () -> new RegistryMenu(plugin, viewer, returnFilter)));
            return;
        }

        if (ctx.left()) {
            Location target = teleportTarget(record);
            if (target == null) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<red>No loaded world location is available for Mace #" + record.serialNumber + ".</red>"));
                GuiSounds.error(ctx.player());
                return;
            }
            ctx.player().closeInventory();
            boolean success = ctx.player().teleport(target);
            if (success) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>Teleported to " + Text.safe(record.lastWorld) + " <white>" + target.getBlockX() + ", " + target.getBlockY() + ", " + target.getBlockZ() + "</white>.</green>"));
                GuiSounds.save(ctx.player());
            } else {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<red>Teleport failed (is the destination safe / allowed?).</red>"));
                GuiSounds.error(ctx.player());
            }
        }
    }

    private Location teleportTarget(MaceRecord record) {
        if (record.holderUuid != null) {
            try {
                Player holder = Bukkit.getPlayer(UUID.fromString(record.holderUuid));
                if (holder != null) return holder.getLocation();
            } catch (Exception ignored) {
            }
        }
        return MaceTracker.locationOf(record);
    }
}
