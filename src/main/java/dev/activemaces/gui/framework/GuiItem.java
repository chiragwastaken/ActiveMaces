package dev.activemaces.gui.framework;

import org.bukkit.inventory.ItemStack;

import java.util.function.Consumer;

public record GuiItem(ItemStack icon, Consumer<ClickContext> action) {
    public GuiItem {
        icon = icon == null ? null : icon.clone();
    }

    public static GuiItem of(ItemStack icon, Consumer<ClickContext> action) {
        return new GuiItem(icon, action);
    }

    public static GuiItem display(ItemStack icon) {
        return new GuiItem(icon, null);
    }

    public GuiItem withAction(Consumer<ClickContext> action) {
        return new GuiItem(icon, action);
    }
}
