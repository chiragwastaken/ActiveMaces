package dev.activemaces.gui.framework;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Native chat-input prompt engine. Temporarily closes the 6×9 menu, captures AsyncChatEvent,
 * validates the value and automatically reopens the exact same menu object (and page).
 */
public final class ChatInputManager implements Listener {

    public record InputResult(boolean success, String message) {
        public static InputResult ok(String message) {
            return new InputResult(true, message);
        }

        public static InputResult ok() {
            return new InputResult(true, "");
        }

        public static InputResult error(String message) {
            return new InputResult(false, message);
        }
    }

    private static final class PendingInput {
        final AbstractDoubleChestMenu menu;
        final String prompt;
        final Function<String, InputResult> handler;

        PendingInput(AbstractDoubleChestMenu menu, String prompt, Function<String, InputResult> handler) {
            this.menu = menu;
            this.prompt = prompt;
            this.handler = handler;
        }
    }

    private final ActiveMacesPlugin plugin;
    private final Map<UUID, PendingInput> pending = new ConcurrentHashMap<>();

    public ChatInputManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean hasPending(Player player) {
        return player != null && pending.containsKey(player.getUniqueId());
    }

    public void request(Player player, String promptMiniMessage, Function<String, InputResult> handler) {
        if (player == null) return;
        AbstractDoubleChestMenu menu = plugin.guiManager() == null ? null : plugin.guiManager().getOpenMenu(player);
        PendingInput input = new PendingInput(menu, promptMiniMessage, handler);
        pending.put(player.getUniqueId(), input);
        player.closeInventory();
        sendPrompt(player, input);
    }

    private void sendPrompt(Player player, PendingInput input) {
        Component header = Text.parse("<gradient:#ffcc33:#ff7b00><bold>CHAT INPUT</bold></gradient> <dark_gray>»</dark_gray> <white>" + input.prompt + "</white>");
        Component cancel = Component.text("[Cancel]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/activemaces __cancelinput"))
                .hoverEvent(HoverEvent.showText(Text.parse("<gray>Cancel and return to the menu</gray>")));
        Component footer = Component.text("Type your answer in chat, or ", NamedTextColor.GRAY).append(cancel).append(Component.text(".", NamedTextColor.GRAY));
        player.sendMessage(header);
        player.sendMessage(footer);
        player.playSound(player.getLocation(), "minecraft:block.note_block.pling", SoundCategory.MASTER, 0.6f, 1.6f);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PendingInput input = pending.get(player.getUniqueId());
        if (input == null) return;
        event.setCancelled(true);
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> handleInput(player, message));
    }

    private void handleInput(Player player, String raw) {
        PendingInput input = pending.get(player.getUniqueId());
        if (input == null) return;
        String value = raw == null ? "" : raw.trim();
        if (value.equalsIgnoreCase("cancel")) {
            cancel(player);
            return;
        }
        InputResult result;
        try {
            result = input.handler.apply(value);
        } catch (Exception exception) {
            result = InputResult.error("Invalid input: " + exception.getMessage());
        }
        if (result == null) result = InputResult.ok();
        if (!result.success()) {
            player.sendMessage(Text.parse(plugin.config().get().prefix + "<red>" + Text.safe(result.message()) + "</red>"));
            player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.8f, 0.6f);
            sendPrompt(player, input);
            return;
        }
        pending.remove(player.getUniqueId());
        if (result.message() != null && !result.message().isBlank()) {
            player.sendMessage(Text.parse(plugin.config().get().prefix + "<green>" + Text.safe(result.message()) + "</green>"));
        }
        player.playSound(player.getLocation(), "minecraft:entity.experience_orb.pickup", SoundCategory.MASTER, 0.8f, 1.5f);
        if (input.menu != null && player.isOnline() && plugin.guiManager() != null) {
            plugin.guiManager().open(player, input.menu);
        }
    }

    /** Called by the clickable [Cancel] button through /activemaces __cancelinput. */
    public void cancel(Player player) {
        if (player == null) return;
        PendingInput input = pending.remove(player.getUniqueId());
        if (input == null) return;
        player.sendMessage(Text.parse(plugin.config().get().prefix + "<gray>Input cancelled.</gray>"));
        GuiSounds.click(player);
        if (input.menu != null && player.isOnline() && plugin.guiManager() != null) {
            plugin.guiManager().open(player, input.menu);
        }
    }

    /** Removes a pending prompt without reopening anything (used on quit). */
    public void clearPending(Player player) {
        if (player != null) pending.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
