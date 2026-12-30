package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.storage.StorageRestrictionManager;
import dev.activemaces.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Reusable paginated string-list manager used for blocked commands, disabled worlds and the
 * WorldGuard region blacklist. Entries are added via Chat Input and removed with Left-Click.
 */
public final class ListEditorMenu extends AbstractDoubleChestMenu {

    public enum ListKind {
        BLOCKED_COMMANDS("Blocked Commands", "Commands blocked while carrying an Active Mace", Material.COMMAND_BLOCK),
        DISABLED_COMBAT_WORLDS("Disabled Combat Worlds", "Worlds where Active Mace combat is disabled", Material.GRASS_BLOCK),
        DISABLED_CRAFTING_WORLDS("Disabled Crafting Worlds", "Worlds where mace crafting is disabled", Material.CRAFTING_TABLE),
        WG_BLACKLIST_REGIONS("WorldGuard Blacklist", "Region IDs where mace combat is blocked", Material.FILLED_MAP);

        final String title;
        final String description;
        final Material icon;

        ListKind(String title, String description, Material icon) {
            this.title = title;
            this.description = description;
            this.icon = icon;
        }
    }

    private final ListKind kind;
    private final Supplier<AbstractDoubleChestMenu> parent;

    public ListEditorMenu(ActiveMacesPlugin plugin, Player viewer, ListKind kind, Supplier<AbstractDoubleChestMenu> parent) {
        super(plugin, viewer, "<gradient:#ffcc33:#ff7b00><bold>" + kind.title + "</bold></gradient> <dark_gray>»</dark_gray> <white>Manager</white>");
        this.kind = kind;
        this.parent = parent;
    }

    @Override
    protected String bannerTitle() {
        return kind.title.toUpperCase(Locale.ROOT) + " MANAGER";
    }

    @Override
    protected Material bannerMaterial() {
        return kind.icon;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of("<gray>" + kind.description + "</gray>", "<gray>Add entries through chat input; remove with Left-Click.</gray>");
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return parent;
    }

    @Override
    protected String resetSectionId() {
        return null;
    }

    @Override
    protected GuiItem contextAction() {
        return null;
    }

    private List<String> getList(ActiveMacesConfig cfg) {
        return switch (kind) {
            case BLOCKED_COMMANDS -> cfg.storage.blockedCommandsWhileCarrying;
            case DISABLED_COMBAT_WORLDS -> cfg.combat.disabledCombatWorlds;
            case DISABLED_CRAFTING_WORLDS -> cfg.combat.disabledCraftingWorlds;
            case WG_BLACKLIST_REGIONS -> cfg.combat.worldGuardBlacklistedRegions;
        };
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        List<String> list = getList(cfg);
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiItem.of(ItemBuilder.of(Material.LIME_DYE)
                .name("<green><bold>+ Add Entry</bold></green>")
                .lore("<gray>" + kind.description + "</gray>")
                .lore("<gray>Entries: <white>" + list.size() + "</white>")
                .blank()
                .lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type a new entry in chat</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(), addPrompt(), input -> addEntry(input))));

        for (String entry : list) {
            items.add(GuiItem.of(ItemBuilder.of(kind.icon)
                    .name("<white><bold>" + Text.safe(entry) + "</bold></white>")
                    .lore("<gray>" + kind.description + "</gray>")
                    .blank()
                    .lore("<red>Left-Click <dark_gray>»</dark_gray> <gray>Remove this entry</gray>")
                    .build(), ctx -> {
                java.util.concurrent.atomic.AtomicBoolean removedFlag = new java.util.concurrent.atomic.AtomicBoolean(false);
                plugin.config().update(c -> removedFlag.set(getList(c).removeIf(existing -> existing.equalsIgnoreCase(entry))));
                boolean removed = removedFlag.get();
                GuiSounds.toggle(ctx.player(), false);
                if (removed) ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<yellow>Removed <white>" + Text.safe(entry) + "</white>.</yellow>"));
                refresh();
            }));
        }
        return items;
    }

    private String addPrompt() {
        return switch (kind) {
            case BLOCKED_COMMANDS -> "Enter a command to block while carrying a mace <gray>(for example <white>/ec</white> or <white>ah</white>)</gray>";
            case DISABLED_COMBAT_WORLDS -> "Enter a world name to disable Active Mace combat in";
            case DISABLED_CRAFTING_WORLDS -> "Enter a world name to disable mace crafting in";
            case WG_BLACKLIST_REGIONS -> "Enter a WorldGuard region ID to blacklist";
        };
    }

    private ChatInputManager.InputResult addEntry(String raw) {
        String value;
        if (kind == ListKind.BLOCKED_COMMANDS) {
            String trimmed = raw.trim();
            if (trimmed.startsWith("/")) trimmed = trimmed.substring(1);
            if (!trimmed.matches("[a-zA-Z0-9_:\\-]{1,48}")) {
                return ChatInputManager.InputResult.error("Commands may only contain letters, digits, underscore, hyphen and colon (no spaces).");
            }
            value = "/" + trimmed.toLowerCase(Locale.ROOT);
        } else if (kind == ListKind.DISABLED_COMBAT_WORLDS || kind == ListKind.DISABLED_CRAFTING_WORLDS) {
            if (Bukkit.getWorld(raw.trim()) == null) {
                return ChatInputManager.InputResult.error("Unknown world '" + raw.trim() + "'. Loaded worlds: " + String.join(", ", Bukkit.getWorlds().stream().map(w -> w.getName()).toList()));
            }
            value = Bukkit.getWorld(raw.trim()).getName();
        } else {
            if (!raw.trim().matches("[a-zA-Z0-9_\\-.]{1,64}")) {
                return ChatInputManager.InputResult.error("Region IDs may only contain letters, digits, underscore, hyphen and dot.");
            }
            value = raw.trim();
        }
        java.util.concurrent.atomic.AtomicBoolean duplicateFlag = new java.util.concurrent.atomic.AtomicBoolean(false);
        plugin.config().update(c -> {
            List<String> list = getList(c);
            if (list.stream().anyMatch(existing -> existing.equalsIgnoreCase(value))) {
                duplicateFlag.set(true);
            } else {
                list.add(value);
            }
        });
        if (duplicateFlag.get()) return ChatInputManager.InputResult.error("'" + value + "' is already in this list.");
        return ChatInputManager.InputResult.ok("Added '" + value + "'.");
    }
}
