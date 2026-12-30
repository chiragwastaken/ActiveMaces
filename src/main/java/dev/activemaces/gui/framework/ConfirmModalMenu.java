package dev.activemaces.gui.framework;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Reusable 2-step confirmation modal rendered in the same 6×9 Double-Chest frame.
 */
public final class ConfirmModalMenu extends AbstractDoubleChestMenu {

    private static final int CONFIRM_SLOT = 29;
    private static final int CANCEL_SLOT = 33;
    private static final int WARNING_SLOT = 31;

    private final String actionTitle;
    private final List<String> description;
    private final Material iconMaterial;
    private final String confirmLabel;
    private final Consumer<Player> onConfirm;
    private final Supplier<AbstractDoubleChestMenu> parent;

    public ConfirmModalMenu(ActiveMacesPlugin plugin, Player viewer, String actionTitle, List<String> description,
                            Material iconMaterial, String confirmLabel, Consumer<Player> onConfirm,
                            Supplier<AbstractDoubleChestMenu> parent) {
        super(plugin, viewer, "<gradient:#ff5555:#aa0000><bold>Confirm</bold></gradient> <dark_gray>»</dark_gray> <white>" + actionTitle + "</white>");
        this.actionTitle = actionTitle;
        this.description = description == null ? List.of() : new ArrayList<>(description);
        this.iconMaterial = iconMaterial == null ? Material.REDSTONE_BLOCK : iconMaterial;
        this.confirmLabel = confirmLabel;
        this.onConfirm = onConfirm;
        this.parent = parent;
    }

    @Override
    protected String bannerTitle() {
        return actionTitle;
    }

    @Override
    protected Material bannerMaterial() {
        return iconMaterial;
    }

    @Override
    protected List<String> bannerLore() {
        List<String> lore = new ArrayList<>();
        lore.add("<red><bold>This action requires confirmation.</bold></red>");
        lore.addAll(description);
        return lore;
    }

    @Override
    protected List<GuiItem> content() {
        return List.of();
    }

    @Override
    protected int customPageCount() {
        return 1;
    }

    @Override
    protected boolean customLayoutActive() {
        return true;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return parent;
    }

    @Override
    protected GuiItem contextAction() {
        return null;
    }

    @Override
    protected GuiItem quickShortcut() {
        return null;
    }

    @Override
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        List<String> warningLore = new ArrayList<>();
        warningLore.addAll(description);
        warningLore.add("");
        warningLore.add("<gray>Choose <green>Confirm</green> to continue or <red>Cancel</red> to go back.</gray>");
        items[WARNING_SLOT] = ItemBuilder.of(iconMaterial)
                .name("<red><bold>" + actionTitle + "</bold></red>")
                .lore(warningLore).glow(true).build();
        items[CONFIRM_SLOT] = ItemBuilder.of(Material.LIME_DYE)
                .name("<green><bold>✔ CONFIRM</bold></green>")
                .lore("<gray>" + confirmLabel + "</gray>")
                .blank()
                .lore("<green>Left-Click <dark_gray>»</dark_gray> <white>Execute this action</white>")
                .build();
        items[CANCEL_SLOT] = ItemBuilder.of(Material.RED_DYE)
                .name("<red><bold>✘ CANCEL</bold></red>")
                .lore("<gray>Return without changing anything.</gray>")
                .build();
    }

    @Override
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        if (ctx.slot() == CONFIRM_SLOT) {
            Player player = ctx.player();
            GuiSounds.confirm(player);
            if (onConfirm != null) onConfirm.accept(player);
            if (player.isOnline() && player.getOpenInventory().getTopInventory().getHolder() == this) {
                if (parent != null) {
                    AbstractDoubleChestMenu parentMenu = parent.get();
                    if (parentMenu != null) {
                        plugin.guiManager().open(player, parentMenu);
                        return;
                    }
                }
                player.closeInventory();
            }
        } else if (ctx.slot() == CANCEL_SLOT) {
            Player player = ctx.player();
            GuiSounds.click(player);
            if (parent != null) {
                AbstractDoubleChestMenu parentMenu = parent.get();
                if (parentMenu != null) {
                    plugin.guiManager().open(player, parentMenu);
                    return;
                }
            }
            player.closeInventory();
        }
    }
}
