package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.data.AuditEntry;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Mace Inspector: full record, recent per-mace history, strip enchants, change owner, mint
 * replacement, teleport and revoke.
 */
public final class MaceInspectorMenu extends AbstractDoubleChestMenu {

    private final String maceUuid;
    private final Supplier<AbstractDoubleChestMenu> parent;

    public MaceInspectorMenu(ActiveMacesPlugin plugin, Player viewer, String maceUuid, Supplier<AbstractDoubleChestMenu> parent) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>Mace Inspector</bold></gradient> <dark_gray>»</dark_gray> <white>Record & Actions</white>");
        this.maceUuid = maceUuid;
        this.parent = parent;
    }

    private MaceRecord record() {
        return plugin.tracker().record(maceUuid);
    }

    @Override
    protected String bannerTitle() {
        MaceRecord record = record();
        return record == null ? "MACE INSPECTOR" : "MACE INSPECTOR #" + record.serialNumber;
    }

    @Override
    protected Material bannerMaterial() {
        return Material.MACE;
    }

    @Override
    protected List<String> bannerLore() {
        MaceRecord record = record();
        if (record == null) return List.of("<red>This mace record no longer exists.</red>");
        return List.of(
                "<gray>Serial <white>#" + record.serialNumber + "</white> <dark_gray>|</dark_gray> <gray>UUID <white>" + record.shortUuid() + "…</white></gray>",
                "<gray>State <white>" + record.state.name() + "</white> <dark_gray>|</dark_gray> <gray>Location <white>" + record.locationType.name() + "</white></gray>",
                "<gray>Strip, transfer, mint or revoke without touching offline .dat files.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return parent;
    }

    @Override
    protected String resetSectionId() {
        return null;
    }

    @Override
    protected GuiItem contextAction() {
        return GuiItem.of(ItemBuilder.of(Material.COMPASS)
                .name("<aqua><bold>Teleport to Mace / Holder</bold></aqua>")
                .lore("<gray>Teleport to the holder if online, otherwise</gray>", "<gray>to the last recorded world coordinates.</gray>")
                .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Teleport now</gray>")
                .build(), ctx -> {
            MaceRecord record = record();
            if (record == null) {
                GuiSounds.error(ctx.player());
                return;
            }
            Location target = teleportTarget(record);
            if (target == null) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<red>No loaded world location is available for this mace.</red>"));
                GuiSounds.error(ctx.player());
                return;
            }
            ctx.player().closeInventory();
            if (ctx.player().teleport(target)) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>Teleported to <white>" + target.getBlockX() + ", " + target.getBlockY() + ", " + target.getBlockZ() + "</white>.</green>"));
            } else {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<red>Teleport failed.</red>"));
            }
        });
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

    @Override
    protected List<GuiItem> content() {
        MaceRecord record = record();
        List<GuiItem> items = new ArrayList<>();
        if (record == null) {
            items.add(GuiItem.display(ItemBuilder.of(Material.BARRIER).name("<red><bold>Record not found</bold></red>").lore("<gray>It may have been removed from data.db.</gray>").build()));
            return items;
        }
        boolean online = false;
        if (record.holderUuid != null) {
            try {
                online = Bukkit.getPlayer(UUID.fromString(record.holderUuid)) != null;
            } catch (Exception ignored) {
            }
        }
        List<String> history = new ArrayList<>();
        List<AuditEntry> entries = plugin.database().listAuditForMace(record.maceUuid, 8);
        for (AuditEntry entry : entries) {
            history.add("<dark_gray>" + Text.dateTime(entry.timestamp) + "</dark_gray> <yellow>" + Text.safe(entry.eventType) + "</yellow> <gray>by</gray> <white>" + Text.safe(entry.actor) + "</white>");
        }
        if (history.isEmpty()) history.add("<dark_gray>No audit entries for this mace yet.</dark_gray>");
        List<String> infoLore = new ArrayList<>();
        infoLore.add("<gray>State: <white>" + record.state.name() + "</white> <dark_gray>|</dark_gray> <gray>Location: <white>" + record.locationType.name() + "</white>");
        infoLore.add("<gray>Holder: <white>" + Text.safe(record.holderName == null ? "None" : record.holderName) + "</white> " + (record.holderUuid == null ? "<dark_gray>(unheld)</dark_gray>" : online ? "<green>(online)</green>" : "<red>(offline)</red>"));
        infoLore.add("<gray>Claims: <aqua>" + Text.safe(MaceTracker.formatClaims(record)) + "</aqua>");
        infoLore.add("<gray>Kills: <white>" + record.kills + "</white> <dark_gray>|</dark_gray> <gray>Streak: <gold>" + record.killStreak + "</gold> <dark_gray>|</dark_gray> <gray>Best smash: <yellow>" + Text.number(record.maxSmashDamage) + " HP</yellow>");
        infoLore.add("<gray>Forger: <white>" + Text.safe(record.forgerName == null ? "Unknown" : record.forgerName) + "</white> <dark_gray>|</dark_gray> <gray>Created: <white>" + Text.dateTime(record.createdAt) + "</white>");
        infoLore.add("<gray>Last seen: <white>" + Text.dateTime(record.lastSeenAt) + "</white>");
        infoLore.add("<gray>Last position: <aqua>" + (record.lastWorld == null ? "unknown" : Text.safe(record.lastWorld)) + "</aqua> <yellow>" + Text.number(record.lastX) + ", " + Text.number(record.lastY) + ", " + Text.number(record.lastZ) + "</yellow>");
        infoLore.add("<gray>World/Inventory: <white>UUID " + record.maceUuid + "</white>");
        infoLore.add("");
        infoLore.add("<gold><bold>Recent History</bold></gold>");
        infoLore.addAll(history);
        items.add(GuiItem.display(ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>" + record.tier().label() + " Mace #" + record.serialNumber + "</bold></gradient>")
                .lore(infoLore).glow(record.isActive()).build()));

        boolean active = record.isActive();

        items.add(GuiItem.of(ItemBuilder.of(Material.ENCHANTED_BOOK)
                .name("<gradient:#66e0ff:#2f80ed><bold>Strip Enchantments</bold></gradient>")
                .lore("<gray>Clears all claimed quotas for this mace immediately.", "<gray>Online copies are stripped at once; offline copies", "<gray>are stripped lazily on the holder's next scan.")
                .lore("<gray>Does not destroy the mace or change its owner.")
                .blank().lore(active ? "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open confirmation</gray>" : "<red>Mace is not active.</red>")
                .build(), ctx -> {
            if (!active) {
                GuiSounds.error(ctx.player());
                return;
            }
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Strip Mace #" + record.serialNumber + " Enchants",
                    List.of("Clear all " + record.claims.size() + " claim(s) and free their enchantment quotas.", "The mace remains " + record.state.name() + " with the same serial."),
                    Material.ENCHANTED_BOOK, "Strip Enchantments", player -> {
                        boolean stripped = plugin.scarcity().stripMaceEnchants(record, player);
                        player.sendMessage(Text.parse(plugin.config().get().prefix + (stripped ? "<green>Cleared claims on Mace #" + record.serialNumber + ". Physical enchants will be stripped lazily/now.</green>" : "<red>That mace is no longer active.</red>")));
                        GuiSounds.save(player);
                    }, () -> new MaceInspectorMenu(plugin, viewer, maceUuid, parent)));
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.NAME_TAG)
                .name("<gradient:#5eead4:#0d9488><bold>Change Owner</bold></gradient>")
                .lore("<gray>Transfer the physical mace to an online player.", "<gray>Requires the mace to be in a loaded location", "<gray>(online inventory, dropped item, loaded container/frame/stand).")
                .lore("<gray>The original holder's copy is removed; offline .dat files", "<gray>are never edited. Claims and serial are preserved.")
                .blank().lore(active ? "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type the new owner's name</gray>" : "<red>Mace is not active.</red>")
                .build(), ctx -> {
            if (!active) {
                GuiSounds.error(ctx.player());
                return;
            }
            plugin.chatInput().request(ctx.player(), "Enter the <white>online player name</white> who should receive Mace #" + record.serialNumber, input -> {
                Player target = Bukkit.getPlayerExact(input.trim());
                if (target == null) return ChatInputManager.InputResult.error("Player '" + input.trim() + "' is not online.");
                String error = plugin.scarcity().changeOwner(record, target, ctx.player());
                if (error != null) return ChatInputManager.InputResult.error(error);
                return ChatInputManager.InputResult.ok("Mace #" + record.serialNumber + " transferred to " + target.getName() + ".");
            });
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.ANVIL)
                .name("<gradient:#ffe066:#ff9f1a><bold>Mint Replacement</bold></gradient>")
                .lore("<gray>Mints a brand-new tracked mace with the same tier", "<gray>and enchant claims, bypassing caps and quotas.", "<gray>Target: online holder if present, otherwise you.", "<gray>The original record is left untouched.")
                .blank().lore(active ? "<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open confirmation</gray>" : "<red>Mace is not active.</red>")
                .build(), ctx -> {
            if (!active) {
                GuiSounds.error(ctx.player());
                return;
            }
            Player target = plugin.scarcity().onlineHolder(record);
            Player recipient = target != null ? target : ctx.player();
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Mint Replacement Mace",
                    List.of("Mint a new mace copying claims <white>" + Text.safe(MaceTracker.formatClaims(record)) + "</white>.", "Recipient: <white>" + recipient.getName() + "</white>. This bypasses caps and quotas.", "The original Mace #" + record.serialNumber + " stays unchanged."),
                    Material.ANVIL, "Mint Replacement", player -> {
                        ScarcityEngine.MintResult result = plugin.scarcity().mintReplacement(recipient, record, player.getName());
                        if (!result.success()) {
                            player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Replacement mint failed: " + Text.safe(result.error()) + "</red>"));
                            GuiSounds.error(player);
                        } else {
                            player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Minted replacement Mace #" + result.record().serialNumber + " for " + recipient.getName() + ".</green>"));
                            GuiSounds.save(player);
                        }
                    }, () -> new MaceInspectorMenu(plugin, viewer, maceUuid, parent)));
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.BARRIER)
                .name("<dark_red><bold>Revoke & Free Slot</bold></dark_red>")
                .lore("<gray>Mark this mace REVOKED, delete loaded copies,", "<gray>free its global slot and release every claimed quota.", "<gray>Offline copies vanish lazily on the next scan.")
                .blank().lore(active ? "<yellow>Left-Click <dark_gray>»</dark_gray> <red>Open confirmation</red>" : "<red>Mace is not active.</red>")
                .build(), ctx -> {
            if (!active) {
                GuiSounds.error(ctx.player());
                return;
            }
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Revoke Mace #" + record.serialNumber,
                    List.of("Mark <white>" + record.tier().label() + " Mace #" + record.serialNumber + "</white> as <red>REVOKED</red>.", "Loaded copies are deleted now; offline copies are withheld lazily.", "Global slot and all claimed quotas reopen immediately."),
                    Material.BARRIER, "Revoke & Free Slot", player -> {
                        int removed = plugin.scarcity().revokeMace(record, MaceState.REVOKED, "admin_revoke", player.getName(), false, false);
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Revoked Mace #" + record.serialNumber + " — removed " + removed + " loaded copy/copies. Slot and claims freed.</green>"));
                        GuiSounds.save(player);
                    }, parent));
        }));

        return items;
    }
}
