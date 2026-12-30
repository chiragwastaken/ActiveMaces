package dev.activemaces.gui.framework;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class ClickContext {

    private final Player player;
    private final AbstractDoubleChestMenu menu;
    private final ClickType clickType;
    private final int slot;
    private final InventoryClickEvent event;

    public ClickContext(Player player, AbstractDoubleChestMenu menu, ClickType clickType, int slot, InventoryClickEvent event) {
        this.player = player;
        this.menu = menu;
        this.clickType = clickType;
        this.slot = slot;
        this.event = event;
    }

    public Player player() {
        return player;
    }

    public AbstractDoubleChestMenu menu() {
        return menu;
    }

    public ClickType clickType() {
        return clickType;
    }

    public int slot() {
        return slot;
    }

    public InventoryClickEvent event() {
        return event;
    }

    public boolean left() {
        return clickType == ClickType.LEFT || clickType == ClickType.SHIFT_LEFT;
    }

    public boolean right() {
        return clickType == ClickType.RIGHT || clickType == ClickType.SHIFT_RIGHT;
    }

    public boolean shift() {
        return clickType.isShiftClick();
    }

    public boolean middle() {
        return clickType == ClickType.MIDDLE;
    }

    public boolean dropKey() {
        return clickType == ClickType.DROP || clickType == ClickType.CONTROL_DROP;
    }

    public boolean shiftRight() {
        return clickType == ClickType.SHIFT_RIGHT;
    }

    public boolean shiftLeft() {
        return clickType == ClickType.SHIFT_LEFT;
    }

    public boolean numberKey() {
        return clickType == ClickType.NUMBER_KEY;
    }
}
