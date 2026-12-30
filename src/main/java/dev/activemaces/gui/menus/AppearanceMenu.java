package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Item aesthetics, live stat lore, tier badges, CustomModelData and smash FX editor.
 */
public final class AppearanceMenu extends AbstractDoubleChestMenu {

    public AppearanceMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#feca57:#ff6b6b><bold>Appearance & FX</bold></gradient> <dark_gray>»</dark_gray> <white>Names, Lore, Models & Smash</white>");
    }

    @Override
    protected String bannerTitle() {
        return "ITEM AESTHETICS, LORE & SMASH FX";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.ARMOR_STAND;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of("<gray>Placeholders: {serial} {tier} {tier_badge} {forger} {holder}</gray>", "<gray>{kills} {kill_streak} {best_smash} {enchants} {uuid_short} {state}</gray>");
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
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.toggle(this, "Show Live Stat Lore", Material.WRITTEN_BOOK, n.showStatLore,
                List.of("<gray>Renders the stat lore template on every Active Mace.", "<gray>OFF leaves only the custom display name."),
                value -> {
                    plugin.config().update(c -> c.notifications.showStatLore = value);
                    plugin.tracker().refreshOnlineItemsLater();
                }));

        items.add(textEditor("Item Name Template", Material.NAME_TAG, n.itemNameTemplate,
                List.of("<gray>MiniMessage display name for every Active Mace.", "<gray>Placeholders: {serial} {tier} {tier_badge} {forger} {holder}", "<gray>{uuid_short} {kills} {kill_streak} {best_smash} {enchants}"),
                "Enter the Active Mace display-name MiniMessage template",
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("Item name template cannot be empty.");
                    plugin.config().update(c -> c.notifications.itemNameTemplate = input);
                    plugin.tracker().refreshOnlineItemsLater();
                    return ChatInputManager.InputResult.ok("Item name template updated.");
                }));

        items.add(GuiItem.of(ItemBuilder.of(Material.PAPER)
                .name("<white><bold>Stat Lore Template</bold></white> <dark_gray>(" + n.statLore.size() + " lines)</dark_gray>")
                .lore("<gray>MiniMessage lines rendered in order.", "<gray>Separate lines with the <white>|</white> character in chat input.")
                .lore("<gray>Preview: <dark_gray>" + Text.safe(shorten(String.join(" / ", n.statLore), 72)) + "</dark_gray>")
                .lore("<gray>Use <white>{enchants}</white>, <white>{best_smash}</white>, <white>{kills}</white>, <white>{tier_badge}</white> and more.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit stat lore lines in chat</gray>")
                .build(), ctx -> plugin.chatInput().request(ctx.player(),
                "Enter the stat lore MiniMessage lines separated by <white>|</white> <gray>(for example <white>&lt;gray&gt;Kills: {kills}&lt;/gray&gt;|&lt;gray&gt;Best Smash: {best_smash}&lt;/gray&gt;</white>)</gray>", input -> {
                    List<String> lines = new ArrayList<>(Arrays.stream(input.split("\\|", -1)).map(String::trim).toList());
                    if (lines.isEmpty() || lines.stream().allMatch(String::isBlank)) return ChatInputManager.InputResult.error("Stat lore needs at least one non-empty line.");
                    if (lines.size() > 30) return ChatInputManager.InputResult.error("Stat lore may contain at most 30 lines.");
                    plugin.config().update(c -> c.notifications.statLore = lines);
                    plugin.tracker().refreshOnlineItemsLater();
                    return ChatInputManager.InputResult.ok("Stat lore updated (" + lines.size() + " lines).");
                })));

        addBadge(items, "Tier Badge: Plain", n.plainBadge, input -> plugin.config().update(c -> c.notifications.plainBadge = input));
        addBadge(items, "Tier Badge: Density", n.densityBadge, input -> plugin.config().update(c -> c.notifications.densityBadge = input));
        addBadge(items, "Tier Badge: Breach", n.breachBadge, input -> plugin.config().update(c -> c.notifications.breachBadge = input));
        addBadge(items, "Tier Badge: Wind Burst", n.windBurstBadge, input -> plugin.config().update(c -> c.notifications.windBurstBadge = input));

        items.add(cmd("CustomModelData: Plain", Material.LEATHER_CHESTPLATE, n.plainCustomModelData, value -> plugin.config().update(c -> c.notifications.plainCustomModelData = (int) value)));
        items.add(cmd("CustomModelData: Density", Material.LEATHER_CHESTPLATE, n.densityCustomModelData, value -> plugin.config().update(c -> c.notifications.densityCustomModelData = (int) value)));
        items.add(cmd("CustomModelData: Breach", Material.LEATHER_CHESTPLATE, n.breachCustomModelData, value -> plugin.config().update(c -> c.notifications.breachCustomModelData = (int) value)));
        items.add(cmd("CustomModelData: Wind Burst", Material.LEATHER_CHESTPLATE, n.windBurstCustomModelData, value -> plugin.config().update(c -> c.notifications.windBurstCustomModelData = (int) value)));

        items.add(GuiWidgets.toggle(this, "Smash Particle Enabled", Material.FIREWORK_STAR, n.smashParticleEnabled,
                List.of("<gray>Spawn a particle burst at the victim on every smash."),
                value -> plugin.config().update(c -> c.notifications.smashParticleEnabled = value)));

        items.add(textEditor("Smash Particle Type", Material.NETHER_STAR, n.smashParticle,
                List.of("<gray>Bukkit particle enum name.", "<gray>Suggested: <white>GUST_EMITTER_LARGE</white>, <white>SONIC_BOOM</white>,", "<white>SOUL_FIRE_FLAME</white>, <white>CRIT</white>."),
                "Enter the smash particle type <gray>(for example GUST_EMITTER_LARGE, SONIC_BOOM, SOUL_FIRE_FLAME, CRIT)</gray>",
                input -> {
                    String cleaned = input.trim().toUpperCase(Locale.ROOT).replace('.', '_');
                    try {
                        Particle particle = Particle.valueOf(cleaned);
                        plugin.config().update(c -> c.notifications.smashParticle = particle.name());
                        return ChatInputManager.InputResult.ok("Smash particle set to " + particle.name() + ".");
                    } catch (IllegalArgumentException exception) {
                        return ChatInputManager.InputResult.error("Unknown particle type '" + input + "'.");
                    }
                }));

        items.add(GuiWidgets.number(this, "Smash Particle Count", Material.FIREWORK_ROCKET, n.smashParticleCount,
                4, 20, 24, 1, 200, false, false, " particles", "Unlimited", "0",
                List.of("<gray>Number of particles spawned by a smash attack."),
                value -> plugin.config().update(c -> c.notifications.smashParticleCount = (int) value)));

        items.add(GuiWidgets.toggle(this, "Smash Sound Enabled", Material.NOTE_BLOCK, n.smashSoundEnabled,
                List.of("<gray>Play a custom sound on every smash."),
                value -> plugin.config().update(c -> c.notifications.smashSoundEnabled = value)));

        items.add(textEditor("Smash Sound Key", Material.JUKEBOX, n.smashSound,
                List.of("<gray>Minecraft sound registry key.", "<gray>Default: <white>minecraft:item.mace.smash_ground_heavy</white>"),
                "Enter the smash sound key <gray>(for example minecraft:item.mace.smash_ground_heavy)</gray>",
                input -> {
                    String key = input.trim().toLowerCase(Locale.ROOT);
                    if (!key.contains(":")) key = "minecraft:" + key;
                    NamespacedKey namespacedKey = NamespacedKey.fromString(key);
                    if (namespacedKey == null || Registry.SOUNDS.get(namespacedKey) == null) {
                        return ChatInputManager.InputResult.error("Unknown sound key '" + input + "'.");
                    }
                    plugin.config().update(c -> c.notifications.smashSound = namespacedKey.toString());
                    return ChatInputManager.InputResult.ok("Smash sound set to " + namespacedKey + ".");
                }));

        items.add(GuiWidgets.number(this, "Smash Sound Pitch", Material.NOTE_BLOCK, n.smashSoundPitch,
                0.1, 1.0, 1.0, 0.5, 2.0, false, true, "", "Unlimited", "0.5",
                List.of("<gray>Pitch multiplier for the smash sound (0.5 – 2.0)."),
                value -> plugin.config().update(c -> c.notifications.smashSoundPitch = value)));

        items.add(GuiWidgets.toggle(this, "Lethal Smash Cosmetic Lightning", Material.LIGHTNING_ROD, n.lethalSmashLightning,
                List.of("<gray>Strikes harmless cosmetic lightning at the victim", "<gray>when a smash attack would be lethal."),
                value -> plugin.config().update(c -> c.notifications.lethalSmashLightning = value)));

        return items;
    }

    private void addBadge(List<GuiItem> items, String label, String current, Consumer<String> setter) {
        items.add(textEditor(label, Material.NAME_TAG, current,
                List.of("<gray>MiniMessage badge shown as <white>{tier_badge}</white>."),
                "Enter the MiniMessage badge for " + label,
                input -> {
                    if (input.isBlank()) return ChatInputManager.InputResult.error("Badge cannot be empty.");
                    setter.accept(input);
                    plugin.tracker().refreshOnlineItemsLater();
                    return ChatInputManager.InputResult.ok(label + " updated.");
                }));
    }

    private GuiItem cmd(String label, Material icon, int current, java.util.function.DoubleConsumer numericSetter) {
        return GuiWidgets.number(this, label, icon, current, 1, 10, 0, 0, 1_000_000, false, false, "", "Unlimited", "None",
                List.of("<gray>CustomModelData for this mace tier.", "<gray>0 = no custom model data."),
                value -> {
                    numericSetter.accept(value);
                    plugin.tracker().refreshOnlineItemsLater();
                });
    }

    private GuiItem textEditor(String label, Material icon, String current, List<String> lore, String prompt, java.util.function.Function<String, ChatInputManager.InputResult> handler) {
        List<String> lines = new ArrayList<>(lore);
        lines.add("");
        lines.add("<gray>Current: <white>" + Text.safe(shorten(current == null ? "" : current, 64)) + "</white>");
        lines.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Edit in chat</gray>");
        return GuiItem.of(ItemBuilder.of(icon).name("<white><bold>" + label + "</bold></white>").lore(lines).build(),
                ctx -> plugin.chatInput().request(ctx.player(), prompt, handler));
    }

    private static String shorten(String input, int max) {
        if (input == null) return "";
        return input.length() <= max ? input : input.substring(0, max - 3) + "...";
    }
}
