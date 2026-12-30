package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.PresetService;
import dev.activemaces.data.CustomPreset;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 12 — Presets & System: five built-in presets, custom SQLite presets, SQLite snapshot
 * export and the Player Read-Only Codex toggle.
 */
public final class PresetsSystemMenu extends AbstractDoubleChestMenu {

    public PresetsSystemMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>Presets & System</bold></gradient> <dark_gray>»</dark_gray> <white>Snapshots & Codex</white>");
    }

    @Override
    protected String bannerTitle() {
        return "PRESETS & SYSTEM";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.COMPARATOR;
    }

    @Override
    protected List<String> bannerLore() {
        ActiveMacesConfig cfg = plugin.config().get();
        return List.of(
                "<gray>Built-in presets reset gameplay sections; notifications & Discord stay intact.</gray>",
                "<gray>Custom presets store the entire config snapshot in SQLite.</gray>",
                "<gray>Player Codex GUI: " + (cfg.codex.playerCodexEnabled ? "<green>ENABLED</green>" : "<red>DISABLED</red>") + " <dark_gray>|</dark_gray> <gray>Custom presets: <white>" + plugin.database().listPresets().size() + "</white>"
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
    protected GuiItem contextAction() {
        return null;
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<GuiItem> items = new ArrayList<>();
        PresetService service = plugin.presets();

        for (PresetService.BuiltInPreset preset : service.builtIns()) {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + preset.subtitle() + "</gray>");
            lore.add("");
            for (String line : preset.description()) lore.add("<dark_gray>•</dark_gray> <gray>" + line + "</gray>");
            lore.add("");
            lore.add("<gray>Resets gameplay sections to defaults and applies this ruleset.</gray>");
            lore.add("<gray>Notifications, webhook URL and custom presets are preserved.</gray>");
            lore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Apply preset (2-step confirmation)</gray>");
            items.add(GuiItem.of(ItemBuilder.of(preset.icon())
                    .name("<gradient:#ffcc33:#ff7b00><bold>" + preset.title() + "</bold></gradient>")
                    .lore(lore).glow(true).build(), ctx -> {
                List<String> confirmLines = new ArrayList<>();
                for (String line : preset.description()) confirmLines.add(line);
                confirmLines.add("Gameplay sections reset: Scarcity, Enchanting, Storage, Death, Combat, Balance, Acquisition, Effects.");
                plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                        "Apply " + preset.title(), confirmLines, preset.icon(), "Apply " + preset.title(), player -> {
                    if (service.applyBuiltIn(preset.id(), player.getName())) {
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Applied preset <white>" + preset.title() + "</white>.</green>"));
                        GuiSounds.save(player);
                    } else {
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Preset could not be applied.</red>"));
                        GuiSounds.error(player);
                    }
                }, () -> new PresetsSystemMenu(plugin, viewer)));
            }));
        }

        items.add(GuiItem.of(ItemBuilder.of(Material.WRITABLE_BOOK)
                .name("<gradient:#5eead4:#0d9488><bold>Save Current Config as Custom Preset</bold></gradient>")
                .lore("<gray>Captures every config option, including notifications,</gray>")
                .lore("<gray>webhook URL and templates, into the SQLite custom_presets table.</gray>")
                .lore("<gray>Stored presets: <white>" + plugin.database().listPresets().size() + "</white>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type a preset name</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(), "Enter a name for this custom preset <gray>(letters, digits, spaces, _ and -; max 40 chars)</gray>", input -> {
            String clean = PresetService.cleanName(input);
            if (clean.isEmpty()) return ChatInputManager.InputResult.error("Preset name is empty or contains only invalid characters.");
            service.saveCurrent(clean, ctx.player().getName());
            return ChatInputManager.InputResult.ok("Custom preset '" + clean + "' saved from the current configuration.");
        })));

        for (CustomPreset preset : plugin.database().listPresets()) {
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Custom SQLite snapshot</gray>");
            lore.add("<gray>Created: <white>" + Text.dateTime(preset.createdAt) + "</white>");
            lore.add("<gray>Updated: <white>" + Text.dateTime(preset.updatedAt) + "</white>");
            lore.add("");
            lore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Apply preset (2-step confirmation)</gray>");
            lore.add("<red>Shift + Right-Click <dark_gray>»</dark_gray> <gray>Delete preset</gray>");
            items.add(GuiItem.of(ItemBuilder.of(Material.BOOK)
                    .name("<gradient:#66e0ff:#2f80ed><bold>" + Text.safe(preset.name) + "</bold></gradient>")
                    .lore(lore).build(), ctx -> {
                if (ctx.shiftRight()) {
                    plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                            "Delete Custom Preset", List.of("Delete saved preset <white>" + Text.safe(preset.name) + "</white>.", "The live config.yml is not changed."),
                            Material.BOOK, "Delete Preset", player -> {
                        boolean deleted = service.deleteCustom(preset.name, player.getName());
                        player.sendMessage(Text.parse(plugin.config().get().prefix + (deleted ? "<green>Deleted custom preset '" + Text.safe(preset.name) + "'.</green>" : "<red>Preset could not be deleted.</red>")));
                    }, () -> new PresetsSystemMenu(plugin, viewer)));
                    return;
                }
                plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                        "Apply Custom Preset: " + preset.name,
                        List.of("Apply the full snapshot <white>" + Text.safe(preset.name) + "</white>.", "Includes notifications, webhook URL and templates.", "Current configuration will be replaced."),
                        Material.BOOK, "Apply Preset", player -> {
                    if (service.applyCustom(preset.name, player.getName())) {
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>Applied custom preset <white>" + Text.safe(preset.name) + "</white>.</green>"));
                        GuiSounds.save(player);
                    } else {
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>Custom preset '" + Text.safe(preset.name) + "' could not be loaded.</red>"));
                        GuiSounds.error(player);
                    }
                }, () -> new PresetsSystemMenu(plugin, viewer)));
            }));
        }

        items.add(GuiItem.of(ItemBuilder.of(Material.HOPPER)
                .name("<gradient:#ffcc33:#ff7b00><bold>Export SQLite Snapshot</bold></gradient>")
                .lore("<gray>Creates a consistent hot backup of data.db using</gray>")
                .lore("<gray>SQLite <white>VACUUM INTO</white> in <white>plugins/ActiveMaces/backups/</white>.</gray>")
                .lore("<gray>Contains tracked maces, audit log and custom presets.</gray>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Export snapshot now</gray>")
                .glow(true).build(), ctx -> {
            try {
                File file = service.exportSnapshot(ctx.player().getName());
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>SQLite snapshot exported to <white>" + Text.safe(file.getName()) + "</white> (" + file.length() + " bytes).</green>"));
                GuiSounds.save(ctx.player());
            } catch (Exception exception) {
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<red>Snapshot export failed: " + Text.safe(exception.getMessage()) + "</red>"));
                GuiSounds.error(ctx.player());
            }
        }));

        dev.activemaces.update.UpdateService updates = plugin.updates();
        List<String> updateLore = new ArrayList<>();
        updateLore.add("<gray>Running: <white>v" + updates.currentVersion() + "</white> <dark_gray>|</dark_gray> <gray>Latest known: " + (updates.latestVersion().isBlank() ? "<dark_gray>not checked</dark_gray>" : "<white>v" + updates.latestVersion() + "</white>") + "</gray>");
        updateLore.add(updates.hasStagedUpdate()
                ? "<green>Staged: <white>v" + updates.staged().version + "</white> — installs at the next zero-player window.</green>"
                : "<gray>Auto-checks GitHub Releases, verifies & swaps its own jar,</gray>");
        if (!updates.hasStagedUpdate()) updateLore.add("<gray>then restarts when 0 players are online (or next empty window).</gray>");
        updateLore.add("<gray>Auto update: " + (cfg.autoUpdate.enabled ? "<green>enabled</green>" : "<red>disabled</red>") + " <dark_gray>|</dark_gray> <gray>Mode: <white>" + cfg.autoUpdate.restartMode.label + "</white></gray>");
        updateLore.add("");
        updateLore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open Updates & Auto-Restart</gray>");
        items.add(GuiItem.of(ItemBuilder.of(Material.REDSTONE_LAMP)
                .name("<gradient:#5eead4:#0d9488><bold>Plugin Updates & Auto-Restart</bold></gradient>")
                .lore(updateLore).glow(updates.hasStagedUpdate() || updates.isUpdateAvailable()).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new UpdateMenu(plugin, ctx.player()))));

        items.add(GuiWidgets.toggle(this, "Player Read-Only Codex GUI (/activemaces)", Material.BOOK, cfg.codex.playerCodexEnabled,
                List.of("<gray>ON: non-admins running /activemaces open the read-only", "<gray>Player Mace Codex with active maces, remaining slots,", "<gray>claimed quotas, rules and holder counts.", "<gray>OFF: non-admins without activemaces.admin are denied."),
                value -> plugin.config().update(c -> c.codex.playerCodexEnabled = value)));

        return items;
    }
}
