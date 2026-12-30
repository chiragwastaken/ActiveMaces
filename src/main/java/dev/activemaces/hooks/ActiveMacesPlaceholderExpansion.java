package dev.activemaces.hooks;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.MaceEnchant;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.scarcity.ScarcityEngine;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;

/**
 * PlaceholderAPI expansion: activemaces.
 */
public final class ActiveMacesPlaceholderExpansion extends PlaceholderExpansion {

    private final ActiveMacesPlugin plugin;

    public ActiveMacesPlaceholderExpansion(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "activemaces";
    }

    @Override
    public @NotNull String getAuthor() {
        return "chiragwastaken";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase(Locale.ROOT);
        ActiveMacesConfig cfg = plugin.config().get();
        ScarcityEngine scarcity = plugin.scarcity();
        if (scarcity == null) return "";
        return switch (key) {
            case "active" -> Integer.toString(plugin.tracker().activeCount());
            case "max" -> cfg.scarcity.maxTotalMaces < 0 ? "unlimited" : Integer.toString(cfg.scarcity.maxTotalMaces);
            case "remaining" -> {
                int remaining = scarcity.remainingGlobal();
                yield remaining < 0 ? "unlimited" : Integer.toString(remaining);
            }
            case "density_claimed" -> Integer.toString(scarcity.claimedCount(MaceEnchant.DENSITY));
            case "density_max" -> quota(cfg, MaceEnchant.DENSITY);
            case "breach_claimed" -> Integer.toString(scarcity.claimedCount(MaceEnchant.BREACH));
            case "breach_max" -> quota(cfg, MaceEnchant.BREACH);
            case "windburst_claimed" -> Integer.toString(scarcity.claimedCount(MaceEnchant.WIND_BURST));
            case "windburst_max" -> quota(cfg, MaceEnchant.WIND_BURST);
            case "holder_density" -> firstHolder(MaceEnchant.DENSITY);
            case "holder_breach" -> firstHolder(MaceEnchant.BREACH);
            case "purge_triggered" -> Boolean.toString(scarcity.isAscensionLocked());
            case "player_carrying" -> {
                Player online = player == null ? null : player.getPlayer();
                yield Boolean.toString(online != null && plugin.tracker().isCarryingActiveMace(online));
            }
            case "storage_mode" -> cfg.storage.policy.name();
            case "plain_active" -> Integer.toString(scarcity.plainCount());
            case "plain_max" -> cfg.scarcity.maxUnenchantedMaces < 0 ? "unlimited" : Integer.toString(cfg.scarcity.maxUnenchantedMaces);
            case "update_current" -> plugin.updates() == null ? "" : plugin.updates().currentVersion();
            case "update_latest" -> plugin.updates() == null || plugin.updates().latestVersion().isBlank() ? "unknown" : plugin.updates().latestVersion();
            case "update_staged" -> plugin.updates() == null || !plugin.updates().hasStagedUpdate() ? "false" : plugin.updates().staged().version;
            case "update_available" -> Boolean.toString(plugin.updates() != null && (plugin.updates().hasStagedUpdate() || plugin.updates().isUpdateAvailable()));
            default -> null;
        };
    }

    private static String quota(ActiveMacesConfig cfg, MaceEnchant enchant) {
        int value = cfg.enchanting.quotas.getOrDefault(enchant, enchant.defaultQuota());
        return value < 0 ? "unlimited" : Integer.toString(value);
    }

    private String firstHolder(MaceEnchant enchant) {
        for (MaceRecord record : plugin.tracker().activeRecords()) {
            if (record.claims.contains(enchant)) {
                return record.holderName == null || record.holderName.isBlank() ? "None" : record.holderName;
            }
        }
        return "None";
    }
}
