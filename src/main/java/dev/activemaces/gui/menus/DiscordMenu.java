package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.DiscordWebhookService;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Native Discord webhook configuration: URL editor, username/avatar, and Send Test Webhook button.
 */
public final class DiscordMenu extends AbstractDoubleChestMenu {

    public DiscordMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#5865f2:#99aab5><bold>Discord Webhook</bold></gradient> <dark_gray>»</dark_gray> <white>Async Alerts</white>");
    }

    @Override
    protected String bannerTitle() {
        return "DISCORD WEBHOOK DELIVERY";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.REDSTONE_LAMP;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of(
                "<gray>Uses Java 21 java.net.http.HttpClient asynchronously.</gray>",
                "<gray>Only Discord webhook URLs over HTTPS are accepted.</gray>",
                "<gray>Per-event Discord forwarding is toggled on each event card.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new NotificationsMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "notifications";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Notifications n = cfg.notifications;
        boolean configured = DiscordWebhookService.isValidWebhookUrl(n.discordWebhookUrl);
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiItem.display(ItemBuilder.of(Material.REDSTONE_LAMP)
                .name("<gradient:#5865f2:#99aab5><bold>Webhook Status</bold></gradient> <dark_gray>»</dark_gray> " + (configured ? "<green>READY</green>" : "<red>NOT CONFIGURED</red>"))
                .lore("<gray>URL: " + (configured ? "<green>valid Discord webhook</green>" : "<red>" + (n.discordWebhookUrl == null || n.discordWebhookUrl.isBlank() ? "empty" : "invalid") + "</red>"))
                .lore("<gray>Target: <white>" + Text.safe(shortenWebhook(n.discordWebhookUrl)) + "</white>")
                .lore("<gray>Username: <white>" + Text.safe(n.discordUsername) + "</white>")
                .lore("<gray>Avatar URL: " + (n.discordAvatarUrl == null || n.discordAvatarUrl.isBlank() ? "<dark_gray>none</dark_gray>" : "<white>" + Text.safe(shorten(n.discordAvatarUrl, 46)) + "</white>"))
                .lore("<gray>Deliveries are sent off the main thread; failures are logged.", "<gray>Event templates support Markdown and {summary}.")
                .glow(configured).build()));

        items.add(textEditor("Set Webhook URL", Material.REDSTONE_LAMP, n.discordWebhookUrl,
                List.of("<gray>Paste a Discord channel webhook URL.", "<gray>Format: <white>https://discord.com/api/webhooks/ID/TOKEN</white>", "<gray>Type <white>clear</white> to remove the webhook."),
                "Enter the Discord webhook URL <gray>(or type <white>clear</white> to remove it)</gray>",
                input -> {
                    String value = input.trim();
                    if (value.equalsIgnoreCase("clear") || value.equalsIgnoreCase("none")) {
                        plugin.config().update(c -> c.notifications.discordWebhookUrl = "");
                        return ChatInputManager.InputResult.ok("Discord webhook URL cleared.");
                    }
                    if (!DiscordWebhookService.isValidWebhookUrl(value)) {
                        return ChatInputManager.InputResult.error("That is not a valid https://discord.com/api/webhooks/... URL.");
                    }
                    plugin.config().update(c -> c.notifications.discordWebhookUrl = value);
                    return ChatInputManager.InputResult.ok("Discord webhook URL saved.");
                }));

        items.add(textEditor("Webhook Username", Material.NAME_TAG, n.discordUsername,
                List.of("<gray>Display name used for webhook messages (max 80 chars)."),
                "Enter the webhook display username",
                input -> {
                    String value = input.trim();
                    if (value.isEmpty() || value.length() > 80) return ChatInputManager.InputResult.error("Username must be 1-80 characters.");
                    plugin.config().update(c -> c.notifications.discordUsername = value);
                    return ChatInputManager.InputResult.ok("Webhook username updated.");
                }));

        items.add(textEditor("Webhook Avatar URL", Material.PLAYER_HEAD, n.discordAvatarUrl,
                List.of("<gray>Optional https:// image URL for the webhook avatar.", "<gray>Type <white>clear</white> to remove the avatar."),
                "Enter an optional webhook avatar image URL <gray>(or type <white>clear</white>)</gray>",
                input -> {
                    String value = input.trim();
                    if (value.equalsIgnoreCase("clear") || value.equalsIgnoreCase("none")) {
                        plugin.config().update(c -> c.notifications.discordAvatarUrl = "");
                        return ChatInputManager.InputResult.ok("Webhook avatar cleared.");
                    }
                    try {
                        URI uri = URI.create(value);
                        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())) || uri.getHost() == null || value.length() > 512) {
                            return ChatInputManager.InputResult.error("Avatar URL must be a valid http(s) URL up to 512 characters.");
                        }
                    } catch (Exception exception) {
                        return ChatInputManager.InputResult.error("Avatar URL is not a valid URL.");
                    }
                    plugin.config().update(c -> c.notifications.discordAvatarUrl = value);
                    return ChatInputManager.InputResult.ok("Webhook avatar URL updated.");
                }));

        items.add(GuiItem.of(ItemBuilder.of(Material.PAPER)
                .name("<gradient:#57f287:#00b894><bold>Send Test Webhook</bold></gradient>")
                .lore("<gray>Sends a test message using the saved URL and username.", "<gray>The request runs asynchronously; the result is reported in chat.")
                .lore("<gray>Requires a valid saved webhook URL.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Send test message now</gray>")
                .glow(configured).build(), ctx -> sendTest(ctx.player())));

        return items;
    }

    private void sendTest(Player player) {
        String url = plugin.config().get().notifications.discordWebhookUrl;
        if (!DiscordWebhookService.isValidWebhookUrl(url)) {
            player.sendActionBar(Text.parse(plugin.config().get().prefix + "<red>Save a valid Discord webhook URL before sending a test.</red>"));
            GuiSounds.error(player);
            return;
        }
        String template = "<gradient:#ffcc33:#ff7b00><bold>ActiveMaces</bold></gradient> <gray>»</gray> <green>Webhook test successful!</green> <gray>Alerts are wired correctly on</gray> <white>" + Text.safe(Bukkit.getServer().getName()) + "</white> <dark_gray>•</dark_gray> <gray>" + Instant.now() + "</gray>";
        plugin.webhook().sendTest(player, url, template);
        player.sendMessage(Text.parse(plugin.config().get().prefix + "<gray>Sending webhook test asynchronously…</gray>"));
        GuiSounds.click(player);
    }

    private GuiItem textEditor(String label, Material icon, String current, List<String> lore, String prompt, java.util.function.Function<String, ChatInputManager.InputResult> handler) {
        List<String> lines = new ArrayList<>(lore);
        lines.add("");
        String display = current == null || current.isBlank() ? "<dark_gray>(not set)</dark_gray>" : "<white>" + Text.safe(shortenWebhook(current)) + "</white>";
        lines.add("<gray>Current: " + display);
        lines.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit in chat</gray>");
        return GuiItem.of(ItemBuilder.of(icon).name("<white><bold>" + label + "</bold></white>").lore(lines).build(),
                ctx -> plugin.chatInput().request(ctx.player(), prompt, handler));
    }

    private static String shortenWebhook(String url) {
        if (url == null || url.isBlank()) return "(not set)";
        if (url.length() <= 58) return url;
        return url.substring(0, 30) + "…" + url.substring(url.length() - 14);
    }

    private static String shorten(String input, int max) {
        if (input == null) return "";
        return input.length() <= max ? input : input.substring(0, max - 3) + "...";
    }
}
