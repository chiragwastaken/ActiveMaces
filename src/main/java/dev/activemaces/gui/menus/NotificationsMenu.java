package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigManager;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.DiscordWebhookService;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 10 — Broadcasts, Aesthetics & Discord hub. Event cards open dedicated per-event editors.
 */
public final class NotificationsMenu extends AbstractDoubleChestMenu {

    public NotificationsMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#feca57:#ff6b6b><bold>Notifications</bold></gradient> <dark_gray>»</dark_gray> <white>Broadcasts, Aesthetics & Discord</white>");
    }

    @Override
    protected String bannerTitle() {
        return "BROADCASTS, AESTHETICS & DISCORD";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.BELL;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "notifications";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Notifications n = cfg.notifications;
        List<GuiItem> items = new ArrayList<>();

        for (NotificationEvent event : NotificationEvent.values()) {
            ActiveMacesConfig.EventSettings s = ConfigManager.eventSettings(n, event);
            items.add(GuiItem.of(ItemBuilder.of(eventIcon(event))
                    .name("<gradient:#feca57:#ff6b6b><bold>" + event.label() + "</bold></gradient>")
                    .lore("<gray>" + event.description() + "</gray>")
                    .lore("<gray>Audit type: <white>" + event.auditType() + "</white>")
                    .blank()
                    .lore("<gray>Chat " + dot(s.chat) + " <dark_gray>|</dark_gray> <gray>Title " + dot(s.title) + " <dark_gray>|</dark_gray> <gray>Sound " + dot(s.sound))
                    .lore("<gray>Lightning " + dot(s.lightning) + " <dark_gray>|</dark_gray> <gray>Discord " + dot(s.discord))
                    .blank()
                    .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit toggles & MiniMessage templates</gray>")
                    .glow(s.chat || s.title || s.discord).build(),
                    ctx -> plugin.guiManager().open(ctx.player(), new NotificationEventMenu(plugin, ctx.player(), event))));
        }

        items.add(GuiItem.of(ItemBuilder.of(Material.ARMOR_STAND)
                .name("<gradient:#feca57:#ff6b6b><bold>Item Name, Lore, Badges & Smash FX</bold></gradient>")
                .lore("<gray>Custom MiniMessage display name and live stat lore.</gray>")
                .lore("<gray>Tier badges, CustomModelData and smash particles,</gray>")
                .lore("<gray>smash sound, pitch and lethal-smash lightning.</gray>")
                .lore("<gray>Stat lore: " + dot(n.showStatLore) + " <dark_gray>|</dark_gray> <gray>Smash particles: " + dot(n.smashParticleEnabled) + " <dark_gray>|</dark_gray> <gray>Lethal lightning: " + dot(n.lethalSmashLightning))
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open aesthetics & FX editor</gray>")
                .glow(n.showStatLore).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new AppearanceMenu(plugin, ctx.player()))));

        boolean configured = DiscordWebhookService.isValidWebhookUrl(n.discordWebhookUrl);
        items.add(GuiItem.of(ItemBuilder.of(Material.REDSTONE_LAMP)
                .name("<gradient:#5865f2:#99aab5><bold>Discord Webhook</bold></gradient> <dark_gray>»</dark_gray> " + (configured ? "<green>Configured</green>" : "<red>Not set</red>"))
                .lore("<gray>Async Java 21 HttpClient webhook delivery.</gray>")
                .lore("<gray>Username: <white>" + dev.activemaces.util.Text.safe(n.discordUsername) + "</white>")
                .lore("<gray>URL: " + (configured ? "<green>valid Discord webhook URL</green>" : "<red>empty or invalid</red>"))
                .lore("<gray>Events forwarding to Discord: <white>" + countDiscord(n) + "</white>/9")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit webhook and send a test</gray>")
                .glow(configured).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new DiscordMenu(plugin, ctx.player()))));

        items.add(GuiItem.of(ItemBuilder.of(Material.NAME_TAG)
                .name("<gradient:#feca57:#ff6b6b><bold>Global Message Prefix</bold></gradient>")
                .lore("<gray>The MiniMessage prefix available as <white>{prefix}</white> in every", "<gray>notification, command response and broadcast template.</gray>")
                .lore("<gray>Current: <white>" + dev.activemaces.util.Text.safe(n == null ? "" : cfg.prefix) + "</white>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit the prefix in chat</gray>")
                .glow(true).build(),
                ctx -> plugin.chatInput().request(ctx.player(),
                        "Enter the global MiniMessage prefix <gray>(for example <white>&lt;gradient:#ffcc33:#ff7b00&gt;&lt;bold&gt;ActiveMaces&lt;/bold&gt;&lt;/gradient&gt; &lt;dark_gray&gt;»&lt;/dark_gray&gt; </white>)</gray>",
                        input -> {
                            if (input.isBlank()) return dev.activemaces.gui.framework.ChatInputManager.InputResult.error("Prefix cannot be empty.");
                            String value = input.endsWith(" ") ? input : input + " ";
                            plugin.config().update(c -> c.prefix = value);
                            return dev.activemaces.gui.framework.ChatInputManager.InputResult.ok("Global message prefix updated.");
                        })));

        return items;
    }

    private static int countDiscord(ActiveMacesConfig.Notifications n) {
        int count = 0;
        for (NotificationEvent event : NotificationEvent.values()) {
            if (ConfigManager.eventSettings(n, event).discord) count++;
        }
        return count;
    }

    private static String dot(boolean value) {
        return value ? "<green>●</green>" : "<red>○</red>";
    }

    public static Material eventIcon(NotificationEvent event) {
        return switch (event) {
            case FORGED -> Material.ANVIL;
            case ENCHANT_CLAIMED -> Material.ENCHANTED_BOOK;
            case ASCENSION_PURGE -> Material.NETHER_STAR;
            case DESTROYED -> Material.TNT;
            case STOLEN_ON_KILL -> Material.IRON_SWORD;
            case HOLDER_JOIN_LEAVE -> Material.BELL;
            case EXPIRED -> Material.CLOCK;
            case DUPE_ALERT -> Material.SHIELD;
            case BOUNTY_CLAIMED -> Material.GOLD_INGOT;
        };
    }
}
