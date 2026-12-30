package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.RestartMode;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.update.UpdateService;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Update & Auto-Restart control panel: GitHub release checks, staged update status, restart mode,
 * empty-server window settings, maintenance window, feed/repository editors and manual apply/cancel.
 */
public final class UpdateMenu extends AbstractDoubleChestMenu {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    public UpdateMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#5eead4:#0d9488><bold>Updates</bold></gradient> <dark_gray>»</dark_gray> <white>Auto-Update & Empty-Server Restart</white>");
    }

    @Override
    protected String bannerTitle() {
        return "AUTO UPDATE & EMPTY-SERVER RESTART";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.REDSTONE_LAMP;
    }

    @Override
    protected List<String> bannerLore() {
        UpdateService updates = plugin.updates();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Current: <white>v" + updates.currentVersion() + "</white> <dark_gray>|</dark_gray> <gray>Latest known: " + (updates.latestVersion().isBlank() ? "<dark_gray>not checked</dark_gray>" : "<white>v" + updates.latestVersion() + "</white>") + "</gray>");
        if (updates.hasStagedUpdate()) {
            lore.add("<green>Staged: <white>v" + updates.staged().version + "</white> — will install when 0 players are online.</green>");
        } else {
            lore.add("<gray>No staged update. A newer GitHub Release is downloaded and verified automatically.</gray>");
        }
        return lore;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new PresetsSystemMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "update";
    }

    private void configChanged() {
        plugin.updates().onConfigChanged();
        refresh();
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig.AutoUpdate cfg = plugin.config().get().autoUpdate;
        UpdateService updates = plugin.updates();
        List<GuiItem> items = new ArrayList<>();

        List<String> statusLore = new ArrayList<>(updates.statusLines());
        statusLore.add("");
        statusLore.add("<dark_gray>Detected launch: <gray>" + Text.safe(UpdateService.truncate(updates.autoDetectedLaunchDescription(), 70)) + "</gray></dark_gray>");
        items.add(GuiItem.display(ItemBuilder.of(updates.hasStagedUpdate() ? Material.LIME_DYE : Material.COMPASS)
                .name("<gradient:#5eead4:#0d9488><bold>Update Status</bold></gradient>")
                .lore(statusLore).glow(updates.hasStagedUpdate()).build()));

        items.add(GuiWidgets.toggle(this, "Auto Update Enabled", Material.REDSTONE_LAMP, cfg.enabled,
                List.of("<gray>Master switch for scheduled GitHub Release checks,", "<gray>downloads, verification and automatic installs.", "<gray>Manual Check Now still works when disabled (no download)."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.enabled = value);
                    configChanged();
                }));

        items.add(GuiWidgets.toggle(this, "Auto Install & Restart When Empty", Material.CLOCK, cfg.autoInstall,
                List.of("<gray>ON: staged updates are applied automatically as soon", "<gray>as the server has 0 players for the configured window.", "<gray>OFF: downloads stage only; apply manually with /am update apply."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.autoInstall = value);
                    configChanged();
                }));

        items.add(GuiWidgets.number(this, "Check Interval", Material.CLOCK, cfg.checkIntervalMinutes,
                1, 60, 360, 1, 10080, false, false, " min", "Unlimited", "1 minute",
                List.of("<gray>How often the plugin checks the release feed.", "<gray>360 minutes = every 6 hours."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.checkIntervalMinutes = (int) value);
                    configChanged();
                }));

        items.add(GuiWidgets.number(this, "Initial Check Delay", Material.COMPASS, cfg.initialDelaySeconds,
                1, 30, 30, 0, 3600, false, false, "s", "Unlimited", "Immediate",
                List.of("<gray>Delay after startup before the first scheduled check."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.initialDelaySeconds = (int) value);
                    configChanged();
                }));

        List<String> modes = Arrays.stream(RestartMode.values()).map(mode -> mode.label).toList();
        items.add(GuiWidgets.cycle(this, "Restart Mode", Material.COMPARATOR, modes, cfg.restartMode.ordinal(),
                List.of("<gray>" + cfg.restartMode.description),
                index -> {
                    plugin.config().update(c -> c.autoUpdate.restartMode = RestartMode.values()[index]);
                    configChanged();
                }));

        items.add(GuiWidgets.number(this, "Empty-Server Confirm Window", Material.HOPPER, cfg.emptyConfirmSeconds,
                1, 5, 10, 0, 300, false, false, "s", "Unlimited", "Instant",
                List.of("<gray>With an update staged, the server must stay at 0 players", "<gray>for this many seconds before the restart countdown starts.", "<gray>If a player joins, the countdown cancels and waits again."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.emptyConfirmSeconds = (int) value);
                    configChanged();
                }));

        items.add(GuiWidgets.number(this, "Empty-Server Poll Interval", Material.REPEATER, cfg.emptyPollSeconds,
                1, 5, 2, 1, 60, false, false, "s", "Unlimited", "1 second",
                List.of("<gray>How often online count is sampled while waiting", "<gray>for the perfect zero-player restart window."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.emptyPollSeconds = (int) value);
                    configChanged();
                }));

        items.add(GuiWidgets.number(this, "Restart Countdown Delay", Material.REDSTONE_TORCH, cfg.restartDelaySeconds,
                1, 10, 10, 0, 600, false, false, "s", "Unlimited", "Immediate",
                List.of("<gray>Extra delay after the empty window is confirmed", "<gray>before the restart/swap is executed."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.restartDelaySeconds = (int) value);
                    configChanged();
                }));

        items.add(GuiWidgets.toggle(this, "Maintenance Window Restriction", Material.CLOCK, cfg.maintenanceWindowEnabled,
                List.of("<gray>When ON, automatic empty-server restarts only run", "<gray>between the start and end times below (local time).", "<gray>Overnight windows like 23:00 → 06:00 are supported.", "<gray>Forced restarts and manual --force ignore this window."),
                value -> {
                    plugin.config().update(c -> c.autoUpdate.maintenanceWindowEnabled = value);
                    configChanged();
                }));

        items.add(timeEditor("Maintenance Window Start", Material.DAYLIGHT_DETECTOR, cfg.maintenanceWindowStart,
                "Enter the maintenance window start time in 24-hour <white>HH:mm</white> format",
                value -> plugin.config().update(c -> c.autoUpdate.maintenanceWindowStart = value)));

        items.add(timeEditor("Maintenance Window End", Material.CLOCK, cfg.maintenanceWindowEnd,
                "Enter the maintenance window end time in 24-hour <white>HH:mm</white> format",
                value -> plugin.config().update(c -> c.autoUpdate.maintenanceWindowEnd = value)));

        items.add(GuiItem.of(ItemBuilder.of(Material.COMMAND_BLOCK)
                .name("<white><bold>Restart Command</bold></white> <dark_gray>»</dark_gray> " + (cfg.restartCommand == null || cfg.restartCommand.isBlank() ? "<gray>Auto-detect</gray>" : "<aqua>" + Text.safe(UpdateService.truncate(cfg.restartCommand, 48)) + "</aqua>"))
                .lore("<gray>Launch command used after the jar swap.", "<gray>Leave blank / type <white>auto</white> to auto-detect the current JVM", "<gray>launch line. Used by COMMAND mode and preferred by AUTO.")
                .lore("<gray>Examples: <white>java -Xmx4G -jar paper.jar nogui</white>", "<white>./start.sh</white>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit restart command in chat</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(),
                "Enter the restart command <gray>(or <white>auto</white> / <white>clear</white> to auto-detect)</gray>", input -> {
                    String value = input.trim();
                    if (value.equalsIgnoreCase("auto") || value.equalsIgnoreCase("clear") || value.equalsIgnoreCase("none")) value = "";
                    String finalValue = value;
                    plugin.config().update(c -> c.autoUpdate.restartCommand = finalValue);
                    plugin.updates().onConfigChanged();
                    return ChatInputManager.InputResult.ok(value.isBlank() ? "Restart command cleared — auto-detect enabled." : "Restart command saved.");
                })));

        items.add(GuiItem.of(ItemBuilder.of(Material.BOOK)
                .name("<white><bold>Release Repository</bold></white> <dark_gray>»</dark_gray> <aqua>" + Text.safe(cfg.repository) + "</aqua>")
                .lore("<gray>GitHub repository in <white>owner/repo</white> form.", "<gray>The latest stable GitHub Release and its ActiveMaces jar", "<gray>asset are downloaded and verified (size + SHA-256 + plugin.yml).")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit repository</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(),
                "Enter the GitHub repository in <white>owner/repo</white> form", input -> {
                    String value = input.trim();
                    if (!value.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) return ChatInputManager.InputResult.error("Repository must be in owner/repo form.");
                    plugin.config().update(c -> c.autoUpdate.repository = value);
                    plugin.updates().onConfigChanged();
                    return ChatInputManager.InputResult.ok("Update repository set to " + value + ".");
                })));

        items.add(GuiItem.of(ItemBuilder.of(Material.ENDER_EYE)
                .name("<white><bold>Release Feed URL Override</bold></white> <dark_gray>»</dark_gray> " + (cfg.feedUrl == null || cfg.feedUrl.isBlank() ? "<gray>GitHub API (default)</gray>" : "<aqua>" + Text.safe(UpdateService.truncate(cfg.feedUrl, 46)) + "</aqua>"))
                .lore("<gray>Advanced: full URL returning a GitHub-release-shaped JSON object.", "<gray>Useful for mirrors, proxies or local update feeds.", "<gray>Leave blank to use the GitHub repository above.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit feed URL in chat</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(),
                "Enter a release feed URL <gray>(or type <white>clear</white> to use GitHub)</gray>", input -> {
                    String value = input.trim();
                    if (value.equalsIgnoreCase("clear") || value.equalsIgnoreCase("default") || value.equalsIgnoreCase("none")) value = "";
                    if (!value.isEmpty() && !(value.startsWith("https://") || value.startsWith("http://"))) {
                        return ChatInputManager.InputResult.error("Feed URL must start with https:// or http:// (or type clear).");
                    }
                    String finalValue = value;
                    plugin.config().update(c -> c.autoUpdate.feedUrl = finalValue);
                    plugin.updates().onConfigChanged();
                    return ChatInputManager.InputResult.ok(value.isEmpty() ? "Feed URL cleared — using GitHub repository." : "Release feed URL saved.");
                })));

        items.add(GuiItem.of(ItemBuilder.of(Material.REDSTONE_LAMP)
                .name("<gradient:#5eead4:#0d9488><bold>Check for Updates Now</bold></gradient>")
                .lore("<gray>Runs an asynchronous GitHub Release check immediately.", "<gray>If a newer version exists it is downloaded, SHA-256 verified,", "<gray>plugin.yml validated and staged for self-install.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Check now</gray>")
                .glow(true).build(), ctx -> {
            plugin.updates().checkNow(ctx.player(), true);
            GuiSounds.click(ctx.player());
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.LIME_DYE)
                .name("<green><bold>Apply Staged Update (Wait for Empty)</bold></green>")
                .lore("<gray>Queues the staged update for the next zero-player window.", "<gray>If players are online, it waits for the next empty window.", "<gray>Respects the maintenance window when auto mode is active.")
                .lore(updates.hasStagedUpdate() ? "<green>Staged: v" + updates.staged().version + "</green>" : "<red>No staged update yet.</red>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Queue install at next empty window</gray>")
                .glow(updates.hasStagedUpdate()).build(), ctx -> {
            if (plugin.updates().requestApply(ctx.player(), false)) GuiSounds.save(ctx.player());
            else GuiSounds.error(ctx.player());
            refresh();
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.TNT)
                .name("<dark_red><bold>Force Apply & Restart Now</bold></dark_red>")
                .lore("<gray>Installs the staged update immediately with a 5-second", "<gray>restart countdown, even while players are online.", "<gray>Players will disconnect and reconnect after the restart.")
                .lore(updates.hasStagedUpdate() ? "<green>Staged: v" + updates.staged().version + "</green>" : "<red>No staged update yet.</red>")
                .blank().lore("<red>Requires 2-step confirmation.</red>")
                .build(), ctx -> {
            if (!updates.hasStagedUpdate()) {
                ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<red>No staged update to install.</red>"));
                GuiSounds.error(ctx.player());
                return;
            }
            UpdateService.StagedUpdate staged = updates.staged();
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Force Update Restart",
                    List.of("Replace the plugin jar with <white>v" + staged.version + "</white> now.", "Everyone online will be disconnected in 5 seconds.", "The server will restart automatically (depending on restart mode).", "This bypasses the empty-server window."),
                    Material.TNT, "Force Restart Now", player -> {
                        plugin.updates().requestApply(player, true);
                    }, () -> new UpdateMenu(plugin, viewer)));
        }));

        items.add(GuiItem.of(ItemBuilder.of(Material.BARRIER)
                .name("<red><bold>Cancel Staged Update</bold></red>")
                .lore("<gray>Deletes the downloaded pending jar and cancels any", "<gray>queued empty-server restart countdown.")
                .lore(updates.hasStagedUpdate() ? "<yellow>Staged: v" + updates.staged().version + "</yellow>" : "<dark_gray>Nothing staged.</dark_gray>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open confirmation</gray>")
                .build(), ctx -> {
            if (!updates.hasStagedUpdate()) {
                ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<yellow>No staged update to cancel.</yellow>"));
                GuiSounds.click(ctx.player());
                return;
            }
            String version = updates.staged().version;
            plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                    "Cancel Staged Update v" + version,
                    List.of("Remove the staged <white>v" + version + "</white> jar and marker.", "The running plugin is not changed."),
                    Material.BARRIER, "Cancel Staged Update", player -> {
                        plugin.updates().cancelStaged(player);
                    }, () -> new UpdateMenu(plugin, viewer)));
        }));

        items.add(GuiItem.display(ItemBuilder.of(Material.SPYGLASS)
                .name("<aqua><bold>Auto-Detected Launch Command</bold></aqua>")
                .lore("<gray>Used by AUTO mode when Restart Command is blank.", "<gray>Windows/Linux helper waits for this JVM to exit,", "<gray>swaps the plugin jar, then launches the server again.")
                .lore("")
                .lore("<white>" + Text.safe(UpdateService.truncate(updates.autoDetectedLaunchDescription(), 86)) + "</white>")
                .lore("")
                .lore("<dark_gray>On panels/systemd/containers choose SUPERVISOR so the", "<dark_gray>platform performs the restart after the clean stop.</dark_gray>")
                .build()));

        return items;
    }

    private GuiItem timeEditor(String label, Material icon, String current, String prompt, java.util.function.Consumer<String> setter) {
        return GuiItem.of(ItemBuilder.of(icon)
                .name("<white><bold>" + label + "</bold></white> <dark_gray>»</dark_gray> <aqua>" + Text.safe(current) + "</aqua>")
                .lore("<gray>Local server time in 24-hour <white>HH:mm</white> format.", "<gray>Overnight ranges like 23:00 → 06:00 are supported.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type a new time</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(), prompt, input -> {
            String value = input.trim();
            if (!value.matches("([01]?\\d|2[0-3]):[0-5]\\d")) return ChatInputManager.InputResult.error("Time must be in 24-hour HH:mm format (for example 04:00 or 23:30).");
            String[] parts = value.split(":");
            String normalized = String.format(Locale.ROOT, "%02d:%02d", Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
            LocalTime.parse(normalized, HH_MM);
            setter.accept(normalized);
            plugin.updates().onConfigChanged();
            return ChatInputManager.InputResult.ok(label + " set to " + normalized + ".");
        }));
    }
}
