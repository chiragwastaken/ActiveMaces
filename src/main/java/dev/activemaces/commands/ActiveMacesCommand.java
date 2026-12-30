package dev.activemaces.commands;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.config.PresetService;
import dev.activemaces.data.CustomPreset;
import dev.activemaces.data.LocationType;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.data.MaceState;
import dev.activemaces.gui.menus.MainHubMenu;
import dev.activemaces.gui.menus.PlayerCodexMenu;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /activemaces (/am, /maces, /activemace) with full tab completion.
 */
public final class ActiveMacesCommand implements CommandExecutor, TabCompleter {

    private final ActiveMacesPlugin plugin;

    public ActiveMacesCommand(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    private String prefix() {
        return plugin.config().get().prefix;
    }

    private void msg(CommandSender sender, String miniMessage) {
        sender.sendMessage(Text.parse(prefix() + miniMessage));
    }

    private boolean has(CommandSender sender, String node) {
        return sender.hasPermission("activemaces.admin") || sender.hasPermission(node);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            handleNoArgs(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "gui" -> handleGui(sender);
            case "status" -> handleStatus(sender);
            case "track" -> handleTrack(sender);
            case "list" -> handleList(sender);
            case "dropped" -> handleDropped(sender);
            case "give" -> handleGive(sender, args);
            case "revoke" -> handleRevoke(sender, args);
            case "purge" -> handlePurge(sender);
            case "preset" -> handlePreset(sender, args);
            case "reload" -> handleReload(sender);
            case "update" -> handleUpdate(sender, args);
            case "__cancelinput" -> {
                if (sender instanceof Player player) plugin.chatInput().cancel(player);
            }
            default -> {
                msg(sender, "<red>Unknown subcommand. Usage: /am [gui|status|track|list|dropped|give|revoke|purge|preset|reload|update]</red>");
            }
        }
        return true;
    }

    private void handleNoArgs(CommandSender sender) {
        if (sender instanceof Player player) {
            if (has(sender, "activemaces.admin.gui")) {
                plugin.guiManager().open(player, new MainHubMenu(plugin, player));
            } else if (has(sender, "activemaces.status") && plugin.config().get().codex.playerCodexEnabled) {
                plugin.guiManager().open(player, new PlayerCodexMenu(plugin, player, null));
            } else {
                msg(player, "<red>You do not have access to the Mace Codex.</red>");
            }
        } else {
            sendStatusSummary(sender);
        }
    }

    private void handleGui(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg(sender, "<red>Only players can open the Double-Chest GUI.</red>");
            return;
        }
        if (!has(sender, "activemaces.admin.gui")) {
            msg(sender, "<red>You do not have permission to open the admin dashboard.</red>");
            return;
        }
        plugin.guiManager().open(player, new MainHubMenu(plugin, player));
    }

    private void handleStatus(CommandSender sender) {
        if (!has(sender, "activemaces.status") && !has(sender, "activemaces.admin")) {
            msg(sender, "<red>You do not have permission to view Active Maces status.</red>");
            return;
        }
        sendStatusSummary(sender);
    }

    private void sendStatusSummary(CommandSender sender) {
        ActiveMacesConfig cfg = plugin.config().get();
        ScarcityEngine scarcity = plugin.scarcity();
        int active = plugin.tracker().activeCount();
        int remaining = scarcity.remainingGlobal();
        sender.sendMessage(Text.parse("<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"));
        sender.sendMessage(Text.parse("<gradient:#ffcc33:#ff7b00><bold>ACTIVE MACES STATUS</bold></gradient>"));
        sender.sendMessage(Text.parse("<gray>Active maces: <white>" + active + "</white> <dark_gray>|</dark_gray> <gray>Server cap: <white>" + (cfg.scarcity.maxTotalMaces < 0 ? "Unlimited" : cfg.scarcity.maxTotalMaces) + "</white> <dark_gray>|</dark_gray> <gray>Remaining: " + (remaining < 0 ? "<gold>Unlimited</gold>" : "<green>" + remaining + "</green>") + "</gray>"));
        sender.sendMessage(Text.parse("<gray>Plain: <white>" + scarcity.plainCount() + "</white><gray>/</gray><white>" + (cfg.scarcity.maxUnenchantedMaces < 0 ? "∞" : cfg.scarcity.maxUnenchantedMaces) + "</white> <dark_gray>|</dark_gray> <gray>Per player: <white>" + (cfg.scarcity.maxPerPlayer < 0 ? "∞" : cfg.scarcity.maxPerPlayer) + "</white> <dark_gray>|</dark_gray> <gray>Storage: <white>" + cfg.storage.policy.label + "</white>"));
        for (MaceEnchant enchant : MaceEnchant.values()) {
            int claimed = scarcity.claimedCount(enchant);
            int quota = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
            boolean locked = scarcity.isEnchantLocked(enchant, cfg);
            sender.sendMessage(Text.parse("<gray> • <white>" + enchant.display() + "</white>: <aqua>" + claimed + "</aqua><gray>/</gray>" + (quota < 0 ? "<gold>∞</gold>" : quota == 0 ? "<red>banned</red>" : "<yellow>" + quota + "</yellow>") + " <dark_gray>|</dark_gray> <gray>max " + MaceTracker.roman(cfg.enchanting.maxLevels.getOrDefault(enchant, enchant.defaultMaxLevel())) + "</gray> <dark_gray>|</dark_gray> " + (locked ? "<red>LOCKED</red>" : "<green>OPEN</green>")));
        }
        sender.sendMessage(Text.parse("<gray>Ascension Purge: " + (cfg.scarcity.ascension.enabled ? "<green>enabled</green>" : "<red>disabled</red>") + " <dark_gray>|</dark_gray> <gray>Legendary lock: " + (scarcity.isAscensionLocked() ? "<red><bold>ACTIVE</bold></red>" : "<green>open</green>") + "</gray>"));
        if (sender instanceof Player player && plugin.config().get().codex.playerCodexEnabled) {
            sender.sendMessage(Text.parse("<gray>Run <yellow>/activemaces</yellow> to open the read-only Codex, or <yellow>/am track</yellow> to locate the nearest holder.</gray>"));
        }
    }

    private void handleTrack(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            msg(sender, "<red>Only players can use the locator.</red>");
            return;
        }
        if (!has(sender, "activemaces.track")) {
            msg(sender, "<red>You do not have permission to use /am track.</red>");
            return;
        }
        boolean given = plugin.effectsBounty().giveTrackerCompass(player);
        if (!given) {
            msg(sender, "<red>The locator could not be started.</red>");
        }
    }

    private void handleList(CommandSender sender) {
        if (!has(sender, "activemaces.admin.list")) {
            msg(sender, "<red>You do not have permission to list tracked maces.</red>");
            return;
        }
        List<MaceRecord> active = plugin.tracker().activeRecords();
        if (active.isEmpty()) {
            msg(sender, "<gray>There are no Active Maces right now.</gray>");
            return;
        }
        msg(sender, "<gradient:#ffcc33:#ff7b00><bold>ACTIVE MACES</bold></gradient> <dark_gray>(" + active.size() + ")</dark_gray>");
        for (MaceRecord record : active) {
            String holder = record.holderName == null || record.holderName.isBlank() ? "unheld" : record.holderName;
            if (record.holderUuid != null) {
                try {
                    if (Bukkit.getPlayer(UUID.fromString(record.holderUuid)) == null) holder += " (offline)";
                } catch (Exception ignored) {
                }
            }
            sender.sendMessage(Text.parse("<gray>#" + record.serialNumber + " <white>" + record.tier().label() + "</white> <dark_gray>|</dark_gray> <white>" + Text.safe(holder) + "</white> <dark_gray>|</dark_gray> <yellow>" + record.locationType.name() + "</yellow> <dark_gray>|</dark_gray> <aqua>" + Text.safe(MaceTracker.formatClaims(record)) + "</aqua>"));
        }
    }

    private void handleDropped(CommandSender sender) {
        if (!has(sender, "activemaces.admin.list")) {
            msg(sender, "<red>You do not have permission to list dropped maces.</red>");
            return;
        }
        List<MaceRecord> dropped = new ArrayList<>();
        for (MaceRecord record : plugin.tracker().activeRecords()) {
            if (record.locationType == LocationType.DROPPED) dropped.add(record);
        }
        if (dropped.isEmpty()) {
            msg(sender, "<gray>There are no dropped Active Maces in the world right now.</gray>");
            return;
        }
        msg(sender, "<gradient:#ffcc33:#ff7b00><bold>DROPPED MACES</bold></gradient> <dark_gray>(" + dropped.size() + ")</dark_gray>");
        for (MaceRecord record : dropped) {
            sender.sendMessage(Text.parse("<gray>#" + record.serialNumber + " <white>" + record.tier().label() + "</white> <dark_gray>|</dark_gray> <aqua>" + Text.safe(record.lastWorld == null ? "unknown" : record.lastWorld) + "</aqua> <yellow>" + Text.number(record.lastX) + ", " + Text.number(record.lastY) + ", " + Text.number(record.lastZ) + "</yellow> <dark_gray>|</dark_gray> <gray>claims: " + Text.safe(MaceTracker.formatClaims(record)) + "</gray>"));
        }
    }

    private void handleGive(CommandSender sender, String[] args) {
        if (!has(sender, "activemaces.admin.give")) {
            msg(sender, "<red>You do not have permission to mint maces.</red>");
            return;
        }
        if (args.length < 2) {
            msg(sender, "<red>Usage: /am give <player> [plain|density|breach|wind_burst] [--bypass]</red>");
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            msg(sender, "<red>Player '" + Text.safe(args[1]) + "' is not online. Offline .dat files are never edited.</red>");
            return;
        }
        String spec = "plain";
        boolean bypass = false;
        for (int i = 2; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("--bypass")) bypass = true;
            else if (!args[i].startsWith("--")) spec = args[i];
        }
        String actorName = sender instanceof Player player ? player.getName() : "Console";
        ScarcityEngine.MintResult result = plugin.scarcity().mintMace(target, spec, bypass, actorName);
        if (!result.success()) {
            msg(sender, "<red>Could not mint mace: " + Text.safe(result.error()) + "</red>");
            return;
        }
        MaceRecord record = result.record();
        msg(sender, "<green>Minted <white>" + record.tier().label() + " Mace #" + record.serialNumber + "</white> for <white>" + target.getName() + "</white>" + (bypass ? " <gold>(bypass)</gold>" : "") + ".</green>");
    }

    private void handleRevoke(CommandSender sender, String[] args) {
        if (!has(sender, "activemaces.admin.revoke")) {
            msg(sender, "<red>You do not have permission to revoke maces.</red>");
            return;
        }
        if (args.length < 2) {
            msg(sender, "<red>Usage: /am revoke <serial|uuid|player></red>");
            return;
        }
        String query = args[1].trim();
        String actor = sender instanceof Player player ? player.getName() : "Console";
        MaceRecord single = null;
        String digits = query.startsWith("#") ? query.substring(1) : query;
        if (digits.matches("\\d+")) {
            try {
                MaceRecord loaded = plugin.database().findMaceBySerial(Integer.parseInt(digits));
                // Always mutate the live tracker cache instance, never a detached database copy.
                if (loaded != null) single = plugin.tracker().record(loaded.maceUuid);
            } catch (NumberFormatException ignored) {
            }
        }
        if (single == null) {
            try {
                UUID uuid = UUID.fromString(query);
                single = plugin.tracker().record(uuid.toString());
                if (single == null) {
                    MaceRecord loaded = plugin.database().findMace(uuid.toString());
                    if (loaded != null) {
                        single = loaded;
                        plugin.tracker().putRecord(loaded);
                    }
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (single != null) {
            if (!single.isActive()) {
                msg(sender, "<yellow>Mace #" + single.serialNumber + " is already " + single.state.name() + ".</yellow>");
                return;
            }
            int removed = plugin.scarcity().revokeMace(single, MaceState.REVOKED, "command_revoke", actor, false, false);
            msg(sender, "<green>Revoked Mace #" + single.serialNumber + " (" + single.tier().label() + "). Removed " + removed + " loaded copy/copies; slot and claims freed.</green>");
            return;
        }

        // Player name: revoke every active mace owned by that player (online or offline, lazily).
        Player online = Bukkit.getPlayerExact(query);
        String uuid = online == null ? null : online.getUniqueId().toString();
        List<MaceRecord> targets = new ArrayList<>();
        for (MaceRecord record : plugin.tracker().activeRecords()) {
            boolean match = (uuid != null && uuid.equals(record.holderUuid))
                    || (record.holderName != null && record.holderName.equalsIgnoreCase(query));
            if (match) targets.add(record);
        }
        if (targets.isEmpty()) {
            msg(sender, "<red>No mace found for serial, UUID or player '" + Text.safe(query) + "'.</red>");
            return;
        }
        int totalRemoved = 0;
        for (MaceRecord record : targets) {
            totalRemoved += plugin.scarcity().revokeMace(record, MaceState.REVOKED, "command_revoke_player", actor, false, false);
        }
        msg(sender, "<green>Revoked <white>" + targets.size() + "</white> mace(s) from <white>" + Text.safe(query) + "</white>; removed " + totalRemoved + " loaded copy/copies. Slots and claims freed.</green>");
    }

    private void handlePurge(CommandSender sender) {
        if (!has(sender, "activemaces.admin.purge")) {
            msg(sender, "<red>You do not have permission to trigger the Ascension Purge.</red>");
            return;
        }
        String actor = sender instanceof Player player ? player.getName() : "Console";
        Player actorPlayer = sender instanceof Player player ? player : null;
        int purged = plugin.scarcity().performAscensionPurge(true, actor, actorPlayer);
        if (purged == 0) {
            msg(sender, "<yellow>No lesser maces were eligible for the Ascension Purge.</yellow>");
        } else {
            msg(sender, "<green>Manual Ascension Purge shattered <white>" + purged + "</white> lesser mace(s).</green>");
        }
    }

    private void handlePreset(CommandSender sender, String[] args) {
        if (!has(sender, "activemaces.admin.preset")) {
            msg(sender, "<red>You do not have permission to apply presets.</red>");
            return;
        }
        if (args.length < 2) {
            msg(sender, "<red>Usage: /am preset <name>. Built-ins: " + builtInList() + "</red>");
            return;
        }
        String name = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)).trim();
        String actor = sender instanceof Player player ? player.getName() : "Console";
        PresetService.BuiltInPreset builtIn = plugin.presets().builtInByName(name);
        if (builtIn != null) {
            boolean applied = plugin.presets().applyBuiltIn(builtIn.id(), actor);
            msg(sender, applied ? "<green>Applied built-in preset <white>" + builtIn.title() + "</white>.</green>" : "<red>Preset could not be applied.</red>");
            return;
        }
        for (CustomPreset preset : plugin.database().listPresets()) {
            if (preset.name.equalsIgnoreCase(name)) {
                boolean applied = plugin.presets().applyCustom(preset.name, actor);
                msg(sender, applied ? "<green>Applied custom preset <white>" + Text.safe(preset.name) + "</white>.</green>" : "<red>Custom preset could not be applied.</red>");
                return;
            }
        }
        msg(sender, "<red>Unknown preset '" + Text.safe(name) + "'. Built-ins: " + builtInList() + "; custom presets: " + customPresetList() + "</red>");
    }

    private void handleUpdate(CommandSender sender, String[] args) {
        if (!has(sender, "activemaces.admin.update")) {
            msg(sender, "<red>You do not have permission to manage plugin updates.</red>");
            return;
        }
        String action = args.length < 2 ? "status" : args[1].toLowerCase(Locale.ROOT);
        switch (action) {
            case "status" -> {
                msg(sender, "<gradient:#5eead4:#0d9488><bold>AUTO UPDATE STATUS</bold></gradient>");
                for (String line : plugin.updates().statusLines()) sender.sendMessage(Text.parse(line));
                sender.sendMessage(Text.parse("<gray>Commands: <white>/am update check</white> <dark_gray>|</dark_gray> <white>/am update apply [--force]</white> <dark_gray>|</dark_gray> <white>/am update cancel</white> <dark_gray>|</dark_gray> <white>/am update gui</white></gray>"));
            }
            case "check" -> {
                if (plugin.updates().isChecking()) {
                    msg(sender, "<yellow>An update check is already running.</yellow>");
                    return;
                }
                msg(sender, "<gray>Checking the release feed asynchronously…</gray>");
                plugin.updates().checkNow(sender, true);
            }
            case "apply", "install" -> {
                boolean force = false;
                for (int i = 2; i < args.length; i++) if (args[i].equalsIgnoreCase("--force")) force = true;
                plugin.updates().requestApply(sender, force);
            }
            case "cancel" -> plugin.updates().cancelStaged(sender);
            case "gui" -> {
                if (sender instanceof Player player) plugin.guiManager().open(player, new dev.activemaces.gui.menus.UpdateMenu(plugin, player));
                else msg(sender, "<red>Only players can open the Update GUI.</red>");
            }
            default -> msg(sender, "<red>Usage: /am update [status|check|apply [--force]|cancel|gui]</red>");
        }
    }

    private void handleReload(CommandSender sender) {
        if (!has(sender, "activemaces.admin.reload")) {
            msg(sender, "<red>You do not have permission to reload Active Maces.</red>");
            return;
        }
        plugin.reloadFromDisk();
        String actor = sender instanceof Player player ? player.getName() : "Console";
        plugin.database().addAudit("CONFIG_RELOADED", actor, null, "config.yml reloaded from disk via command");
        msg(sender, "<green>config.yml reloaded and applied live. Recipe, GUIs, effects and hooks refreshed.</green>");
    }

    private String builtInList() {
        List<String> ids = new ArrayList<>();
        for (PresetService.BuiltInPreset preset : plugin.presets().builtIns()) ids.add(preset.id());
        return String.join(", ", ids);
    }

    private String customPresetList() {
        List<String> names = new ArrayList<>();
        for (CustomPreset preset : plugin.database().listPresets()) names.add(preset.name);
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>();
            subs.add("status");
            subs.add("track");
            if (has(sender, "activemaces.admin.gui")) subs.add("gui");
            if (has(sender, "activemaces.admin.list")) {
                subs.add("list");
                subs.add("dropped");
            }
            if (has(sender, "activemaces.admin.give")) subs.add("give");
            if (has(sender, "activemaces.admin.revoke")) subs.add("revoke");
            if (has(sender, "activemaces.admin.purge")) subs.add("purge");
            if (has(sender, "activemaces.admin.preset")) subs.add("preset");
            if (has(sender, "activemaces.admin.reload")) subs.add("reload");
            if (has(sender, "activemaces.admin.update")) subs.add("update");
            for (String sub : subs) if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(sub);
            return out;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("give")) {
            if (args.length == 2) {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player.getName().toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(player.getName());
                }
            } else if (args.length == 3) {
                for (String spec : List.of("plain", "density", "breach", "wind_burst", "--bypass")) {
                    if (spec.startsWith(args[2].toLowerCase(Locale.ROOT))) out.add(spec);
                }
            } else if (args.length == 4 && "--bypass".startsWith(args[3].toLowerCase(Locale.ROOT))) {
                out.add("--bypass");
            }
            return out;
        }
        if (sub.equals("revoke") && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (MaceRecord record : plugin.tracker().activeRecords()) {
                String serial = "#" + record.serialNumber;
                if (serial.startsWith(prefix) || Integer.toString(record.serialNumber).startsWith(prefix)) out.add(serial);
                if (record.holderName != null && record.holderName.toLowerCase(Locale.ROOT).startsWith(prefix) && !out.contains(record.holderName)) out.add(record.holderName);
            }
            return out;
        }
        if (sub.equals("update")) {
            if (args.length == 2) {
                for (String option : List.of("status", "check", "apply", "cancel", "gui")) {
                    if (option.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(option);
                }
            } else if (args.length == 3 && args[1].equalsIgnoreCase("apply") && "--force".startsWith(args[2].toLowerCase(Locale.ROOT))) {
                out.add("--force");
            }
            return out;
        }
        if (sub.equals("preset") && args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            for (PresetService.BuiltInPreset preset : plugin.presets().builtIns()) {
                if (preset.id().startsWith(prefix)) out.add(preset.id());
            }
            for (CustomPreset preset : plugin.database().listPresets()) {
                if (preset.name.toLowerCase(Locale.ROOT).startsWith(prefix)) out.add(preset.name);
            }
            return out;
        }
        return out;
    }
}
