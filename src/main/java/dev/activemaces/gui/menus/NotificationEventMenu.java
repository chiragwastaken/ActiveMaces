package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ActiveMacesConfig.EventSettings;
import dev.activemaces.config.ConfigManager;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.ConfirmModalMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Per-event editor: Chat / Title / Sound / Lightning / Discord toggles and editable MiniMessage templates.
 */
public final class NotificationEventMenu extends AbstractDoubleChestMenu {

    private final NotificationEvent event;

    public NotificationEventMenu(ActiveMacesPlugin plugin, Player viewer, NotificationEvent event) {
        super(plugin, viewer, "<gradient:#feca57:#ff6b6b><bold>" + event.label() + "</bold></gradient> <dark_gray>»</dark_gray> <white>Event Notifications</white>");
        this.event = event;
    }

    @Override
    protected String bannerTitle() {
        return event.label().toUpperCase() + " NOTIFICATIONS";
    }

    @Override
    protected Material bannerMaterial() {
        return NotificationsMenu.eventIcon(event);
    }

    @Override
    protected List<String> bannerLore() {
        return List.of("<gray>" + event.description() + "</gray>", "<gray>Audit type: <white>" + event.auditType() + "</white></gray>");
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new NotificationsMenu(plugin, viewer);
    }

    private EventSettings settings(ActiveMacesConfig cfg) {
        return ConfigManager.eventSettings(cfg.notifications, event);
    }

    private void update(Consumer<EventSettings> mutator) {
        plugin.config().update(cfg -> mutator.accept(settings(cfg)));
    }

    @Override
    protected GuiItem contextAction() {
        return GuiItem.of(ItemBuilder.of(Material.LAVA_BUCKET)
                .name("<red><bold>Reset This Event to Defaults</bold></red>")
                .lore("<gray>Restore the five toggles and three templates", "<gray>for <white>" + event.label() + "</white> only.")
                .blank().lore("<yellow>Shift + Left-Click <dark_gray>»</dark_gray> <red>Confirm reset</red>").build(),
                ctx -> {
                    if (!ctx.shiftLeft()) {
                        ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<yellow>Shift + Left-Click to reset " + event.label() + " notifications.</yellow>"));
                        return;
                    }
                    plugin.guiManager().open(ctx.player(), new ConfirmModalMenu(plugin, ctx.player(),
                            "Reset " + event.label() + " Notifications",
                            List.of("Restore toggles and templates for <white>" + event.label() + "</white> to defaults.", "Other events are untouched."),
                            NotificationsMenu.eventIcon(event), "Reset Event", player -> {
                        plugin.config().update(cfg -> {
                            EventSettings target = settings(cfg);
                            EventSettings defaults = ActiveMacesConfig.Notifications.defaults(event);
                            target.chat = defaults.chat;
                            target.title = defaults.title;
                            target.sound = defaults.sound;
                            target.lightning = defaults.lightning;
                            target.discord = defaults.discord;
                            target.chatTemplate = defaults.chatTemplate;
                            target.titleTemplate = defaults.titleTemplate;
                            target.discordTemplate = defaults.discordTemplate;
                        });
                        player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>" + event.label() + " notifications reset to defaults.</green>"));
                    }, () -> this));
                });
    }

    @Override
    protected List<GuiItem> content() {
        EventSettings s = settings(plugin.config().get());
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.toggle(this, "Chat Broadcast", Material.PAPER, s.chat,
                List.of("<gray>Send the chat template to the event audience.", event == NotificationEvent.DUPE_ALERT ? "<gray>Dupe alerts are sent to online administrators and console." : "<gray>Sent to every online player and logged to console."),
                value -> update(x -> x.chat = value)));
        items.add(GuiWidgets.toggle(this, "Title / Subtitle Broadcast", Material.NAME_TAG, s.title,
                List.of("<gray>Show the title template on screen for 3 seconds."),
                value -> update(x -> x.title = value)));
        items.add(GuiWidgets.toggle(this, "Sound Cue", Material.NOTE_BLOCK, s.sound,
                List.of("<gray>Play the event's signature sound to the audience."),
                value -> update(x -> x.sound = value)));
        items.add(GuiWidgets.toggle(this, "Cosmetic Lightning", Material.LIGHTNING_ROD, s.lightning,
                List.of("<gray>Strike harmless lightning at the event location", "<gray>when one is available (for example Forged, Purge, Bounty)."),
                value -> update(x -> x.lightning = value)));
        items.add(GuiWidgets.toggle(this, "Discord Webhook Forward", Material.REDSTONE_LAMP, s.discord,
                List.of("<gray>Forward this event to the configured Discord webhook.", "<gray>Uses the Discord template below."),
                value -> update(x -> x.discord = value)));

        items.add(templateEditor("Chat Template", Material.WRITABLE_BOOK, s.chatTemplate,
                List.of("<gray>MiniMessage template for chat.", "<gray>Common placeholders: {prefix} {summary} {player} {tier} {serial}", "<gray>Event-specific placeholders are filled automatically."),
                "Enter the chat MiniMessage template for " + event.label() + " <gray>(use {prefix}, {summary}, {player}, {serial}…)</gray>",
                input -> update(x -> x.chatTemplate = input), "Chat template"));

        items.add(templateEditor("Title Template", Material.NAME_TAG, s.titleTemplate,
                List.of("<gray>MiniMessage template shown as the on-screen title.", "<gray>Use a gradient and short bold text for impact."),
                "Enter the title MiniMessage template for " + event.label(),
                input -> update(x -> x.titleTemplate = input), "Title template"));

        items.add(templateEditor("Discord Template", Material.REDSTONE_LAMP, s.discordTemplate,
                List.of("<gray>Message template for Discord (Markdown allowed).", "<gray>MiniMessage tags are stripped automatically.", "<gray>{summary} is a ready-made plain-text summary."),
                "Enter the Discord message template for " + event.label() + " <gray>({summary} is replaced with a plain summary)</gray>",
                input -> update(x -> x.discordTemplate = input), "Discord template"));

        items.add(GuiItem.display(ItemBuilder.of(Material.BOOK)
                .name("<aqua><bold>Event Reference</bold></aqua>")
                .lore("<gray>Event: <white>" + event.name() + "</white>")
                .lore("<gray>Audit type: <white>" + event.auditType() + "</white>")
                .lore("<gray>Audience: " + (event == NotificationEvent.DUPE_ALERT ? "<red>Online OPs + console</red>" : "<white>All online players</white>"))
                .lore("")
                .lore("<gray>All templates support {prefix}, {summary}, {server}, {online}.", "<gray>Values are escaped to prevent MiniMessage injection.")
                .build()));
        return items;
    }

    private GuiItem templateEditor(String label, Material icon, String current, List<String> lore, String prompt, Consumer<String> setter, String what) {
        List<String> lines = new ArrayList<>(lore);
        lines.add("");
        String preview = current == null ? "" : current;
        if (preview.length() > 60) preview = preview.substring(0, 57) + "...";
        lines.add("<gray>Current: <white>" + Text.safe(preview) + "</white>");
        lines.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit in chat</gray>");
        return GuiItem.of(ItemBuilder.of(icon).name("<white><bold>" + label + "</bold></white>").lore(lines).build(),
                ctx -> plugin.chatInput().request(ctx.player(), prompt, input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error(what + " cannot be empty.");
                    setter.accept(input);
                    return ChatInputManager.InputResult.ok(what + " for " + event.label() + " updated.");
                }));
    }
}
