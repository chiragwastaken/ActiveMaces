package dev.activemaces.effects;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ActiveMacesConfig.EventSettings;
import dev.activemaces.config.ConfigManager;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.util.DiscordWebhookService;
import dev.activemaces.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.SoundCategory;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Renders and delivers every configurable notification channel: chat, title, sound, cosmetic
 * lightning and Discord webhook.
 */
public final class NotificationService {

    private final ActiveMacesPlugin plugin;

    public NotificationService(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public Map<String, String> basePlaceholders() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("prefix", plugin.config().get().prefix);
        map.put("server", Bukkit.getServer().getName());
        map.put("online", Integer.toString(Bukkit.getOnlinePlayers().size()));
        return map;
    }

    public void dispatch(NotificationEvent event, Map<String, String> placeholders) {
        dispatch(event, placeholders, null);
    }

    public void dispatch(NotificationEvent event, Map<String, String> placeholders, Location location) {
        ActiveMacesConfig cfg = plugin.config().get();
        if (event == NotificationEvent.HOLDER_JOIN_LEAVE && !cfg.effects.announceHolderJoinLeave) return;
        List<Player> audience = new ArrayList<>();
        if (event == NotificationEvent.DUPE_ALERT) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.hasPermission("activemaces.admin")) audience.add(player);
            }
        } else {
            audience.addAll(Bukkit.getOnlinePlayers());
        }
        deliver(event, placeholders, audience, location, true);
    }

    public void dispatchTo(NotificationEvent event, Map<String, String> placeholders, Collection<? extends Player> audience, Location location) {
        deliver(event, placeholders, new ArrayList<>(audience), location, false);
    }

    private void deliver(NotificationEvent event, Map<String, String> supplied, List<Player> audience, Location location, boolean announceConsole) {
        ActiveMacesConfig cfg = plugin.config().get();
        EventSettings settings = ConfigManager.eventSettings(cfg.notifications, event);

        Map<String, String> raw = basePlaceholders();
        if (supplied != null) raw.putAll(supplied);
        Map<String, String> safe = new LinkedHashMap<>();
        // {prefix} is trusted MiniMessage from config.yml; every event value is untrusted and escaped.
        raw.forEach((key, value) -> safe.put(key, key.equals("prefix") ? value : Text.safe(value)));

        String chatRendered = Text.apply(settings.chatTemplate, safe);
        String titleRendered = Text.apply(settings.titleTemplate, safe);
        String summary = Text.plain(Text.apply(settings.chatTemplate, raw));
        if (summary.length() > 300) summary = summary.substring(0, 297) + "...";
        safe.put("summary", Text.safe(summary));
        raw.put("summary", summary);
        String discordRendered = Text.apply(settings.discordTemplate, safe);
        String soundKey = soundFor(event);

        if (announceConsole && settings.chat && !chatRendered.isBlank()) {
            plugin.getLogger().info("[Notify:" + event.name() + "] " + Text.plain(chatRendered));
        }

        for (Player player : audience) {
            if (player == null || !player.isOnline()) continue;
            String playerChat = plugin.hooks() == null ? chatRendered : plugin.hooks().applyPlaceholderApi(player, chatRendered);
            String playerTitle = plugin.hooks() == null ? titleRendered : plugin.hooks().applyPlaceholderApi(player, titleRendered);
            if (settings.chat && !playerChat.isBlank()) {
                player.sendMessage(Text.parse(playerChat));
            }
            if (settings.title && !playerTitle.isBlank()) {
                Component title = Text.parse(playerTitle);
                player.showTitle(Title.title(title, Component.empty(), Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(3), Duration.ofMillis(500))));
            }
            if (settings.sound) {
                player.playSound(player.getLocation(), soundKey, SoundCategory.MASTER, 1.0f, 1.0f);
            }
        }

        if (settings.lightning && location != null && location.getWorld() != null) {
            try {
                location.getWorld().strikeLightningEffect(location);
            } catch (Exception ignored) {
                // Cosmetic only; never let a world border / unloaded chunk break the notification.
            }
        }

        if (settings.discord) {
            DiscordWebhookService webhook = plugin.webhook();
            if (webhook != null && DiscordWebhookService.isValidWebhookUrl(cfg.notifications.discordWebhookUrl)) {
                webhook.sendNotification(discordRendered);
            }
        }
    }

    /** Broadcasts an arbitrary MiniMessage template to every online player. */
    public void broadcastTemplate(String template, Map<String, String> placeholders) {
        Map<String, String> raw = basePlaceholders();
        if (placeholders != null) raw.putAll(placeholders);
        Map<String, String> safe = new LinkedHashMap<>();
        raw.forEach((key, value) -> safe.put(key, key.equals("prefix") ? value : Text.safe(value)));
        String rendered = Text.apply(template, safe);
        for (Player player : Bukkit.getOnlinePlayers()) {
            String text = plugin.hooks() == null ? rendered : plugin.hooks().applyPlaceholderApi(player, rendered);
            player.sendMessage(Text.parse(text));
        }
        plugin.getLogger().info("[Broadcast] " + Text.plain(rendered));
    }

    public void sendToSender(CommandSender sender, String miniMessage) {
        sender.sendMessage(Text.parse(plugin.config().get().prefix + miniMessage));
    }

    private static String soundFor(NotificationEvent event) {
        return switch (event) {
            case FORGED -> "minecraft:block.anvil.use";
            case ENCHANT_CLAIMED -> "minecraft:block.enchantment_table.use";
            case ASCENSION_PURGE -> "minecraft:entity.lightning_bolt.thunder";
            case DESTROYED -> "minecraft:entity.item.break";
            case STOLEN_ON_KILL -> "minecraft:entity.player.attack.crit";
            case HOLDER_JOIN_LEAVE -> "minecraft:block.note_block.chime";
            case EXPIRED -> "minecraft:block.glass.break";
            case DUPE_ALERT -> "minecraft:entity.warden.sonic_boom";
            case BOUNTY_CLAIMED -> "minecraft:entity.player.levelup";
        };
    }
}
