package dev.activemaces.util;

import com.google.gson.JsonObject;
import dev.activemaces.ActiveMacesPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Native Java 21 Discord webhook client. Sends asynchronously and never blocks the server thread.
 */
public final class DiscordWebhookService {

    private final ActiveMacesPlugin plugin;
    private final HttpClient httpClient;
    private final ExecutorService executor;

    public DiscordWebhookService(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        AtomicInteger counter = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "ActiveMaces-Webhook-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(6))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .executor(executor)
                .build();
    }

    public static boolean isValidWebhookUrl(String url) {
        if (url == null || url.isBlank()) return false;
        try {
            URI uri = URI.create(url.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
            if (!(host.equals("discord.com") || host.endsWith(".discord.com") || host.equals("discordapp.com") || host.endsWith(".discordapp.com"))) {
                return false;
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            return path.contains("/api/webhooks/") || path.contains("/api/v10/webhooks/");
        } catch (Exception exception) {
            return false;
        }
    }

    /** Sends a notification to the configured webhook. MiniMessage tags are stripped for Discord. */
    public void sendNotification(String renderedMiniMessage) {
        String url = plugin.config().get().notifications.discordWebhookUrl;
        if (!isValidWebhookUrl(url)) return;
        String content = Text.plain(renderedMiniMessage == null ? "" : renderedMiniMessage).replace("\\<", "<");
        post(url, content);
    }

    public CompletableFuture<Integer> post(String url, String content) {
        try {
            String username = plugin.config().get().notifications.discordUsername;
            String avatar = plugin.config().get().notifications.discordAvatarUrl;
            JsonObject payload = new JsonObject();
            payload.addProperty("content", truncate(content, 1950));
            payload.addProperty("username", username == null || username.isBlank() ? "Active Maces" : username);
            if (avatar != null && !avatar.isBlank() && (avatar.startsWith("https://") || avatar.startsWith("http://"))) {
                payload.addProperty("avatar_url", avatar);
            }
            JsonObject allowed = new JsonObject();
            allowed.add("parse", new com.google.gson.JsonArray());
            payload.add("allowed_mentions", allowed);

            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "ActiveMaces/1.0 (Paper)")
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                    .build();
            return httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                    .thenApply(HttpResponse::statusCode)
                    .whenComplete((status, throwable) -> {
                        if (throwable != null) {
                            plugin.getLogger().warning("Discord webhook request failed: " + throwable.getMessage());
                        } else if (status < 200 || status >= 300) {
                            plugin.getLogger().warning("Discord webhook returned HTTP " + status + ".");
                        }
                    });
        } catch (Exception exception) {
            plugin.getLogger().warning("Discord webhook could not be sent: " + exception.getMessage());
            CompletableFuture<Integer> failed = new CompletableFuture<>();
            failed.complete(-1);
            return failed;
        }
    }

    public void sendTest(Player player, String url, String renderedTemplate) {
        String content = Text.plain(renderedTemplate).replace("\\<", "<");
        post(url, content).whenComplete((status, throwable) -> {
            String message;
            if (throwable != null) {
                message = Text.legacy(plugin.config().get().prefix + "<red>Webhook test failed: " + Text.safe(throwable.getMessage()) + "</red>");
            } else if (status >= 200 && status < 300) {
                message = Text.legacy(plugin.config().get().prefix + "<green>Webhook test delivered (HTTP " + status + ").</green>");
            } else {
                message = Text.legacy(plugin.config().get().prefix + "<red>Webhook test failed (HTTP " + status + ").</red>");
            }
            if (!plugin.isEnabled()) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) player.sendMessage(message);
            });
        });
    }

    public void shutdown() {
        executor.shutdownNow();
    }

    private static String truncate(String input, int max) {
        if (input == null) return "";
        return input.length() <= max ? input : input.substring(0, max - 3) + "...";
    }
}
