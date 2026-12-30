package dev.activemaces.gui.framework;

import dev.activemaces.gui.framework.ChatInputManager.InputResult;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * Standardized, fully validated GUI controls: boolean toggles, numeric editors (click / shift /
 * drop / chat input) and cycle selectors.
 */
public final class GuiWidgets {

    private GuiWidgets() {
    }

    public static GuiItem toggle(AbstractDoubleChestMenu menu, String label, Material icon, boolean current,
                                 List<String> lore, Consumer<Boolean> setter) {
        List<String> lines = new ArrayList<>();
        if (lore != null) lines.addAll(lore);
        lines.add("");
        String status = current ? "<green>● ENABLED</green>" : "<red>○ DISABLED</red>";
        lines.add("<gray>Status: " + status);
        lines.add("<gray>Left-Click <dark_gray>»</dark_gray> <white>Toggle</white>");
        ItemStack stack = ItemBuilder.of(icon == null ? (current ? Material.LIME_DYE : Material.GRAY_DYE) : icon)
                .name("<white><bold>" + label + "</bold></white> <dark_gray>»</dark_gray> " + status)
                .lore(lines).glow(current).build();
        return GuiItem.of(stack, ctx -> {
            if (!ctx.left()) {
                GuiSounds.click(ctx.player());
                return;
            }
            boolean next = !current;
            setter.accept(next);
            GuiSounds.toggle(ctx.player(), next);
            menu.refresh();
        });
    }

    public static GuiItem number(AbstractDoubleChestMenu menu, String label, Material icon, double current,
                                 double step, double shiftStep, double defaultValue, double min, double max,
                                 boolean allowMinusOne, boolean decimal, String unit, String minusOneLabel,
                                 String zeroLabel, List<String> lore, DoubleConsumer setter) {
        String valueText = valueText(current, decimal, unit, minusOneLabel, zeroLabel, allowMinusOne);
        String bounds = (allowMinusOne ? "<gold>-1</gold> = " + minusOneLabel + " <dark_gray>|</dark_gray> " : "")
                + "<gray>range</gray> <yellow>" + formatBound(min, decimal) + "</yellow>..<yellow>" + formatBound(max, decimal) + "</yellow>";
        List<String> lines = new ArrayList<>();
        if (lore != null) lines.addAll(lore);
        lines.add("");
        lines.add("<gray>Current: " + valueText);
        lines.add(bounds);
        lines.add("<dark_gray>Left-Click <gray>+" + formatStep(step, decimal) + " <dark_gray>|</dark_gray> <gray>Right-Click <gray>-" + formatStep(step, decimal));
        lines.add("<dark_gray>Shift+Left <gray>+" + formatStep(shiftStep, decimal) + " <dark_gray>|</dark_gray> <gray>Shift+Right <gray>-" + formatStep(shiftStep, decimal));
        lines.add("<dark_gray>Q <gray>" + (allowMinusOne ? "toggle -1 / reset default (" + formatBound(defaultValue, decimal) + ")" : "reset default (" + formatBound(defaultValue, decimal) + ")"));
        lines.add("<dark_gray>Middle-Click <gray>type an exact number in chat");
        ItemStack stack = ItemBuilder.of(icon == null ? Material.PAPER : icon)
                .name("<white><bold>" + label + "</bold></white> <dark_gray>»</dark_gray> " + valueText)
                .lore(lines).build();
        return GuiItem.of(stack, ctx -> {
            Player player = ctx.player();
            if (ctx.middle()) {
                String prompt = "Enter a number for <white>" + label + "</white> <gray>(" + (allowMinusOne ? "-1 = " + minusOneLabel + ", " : "")
                        + "range " + formatBound(min, decimal) + ".." + formatBound(max, decimal) + ")</gray>";
                menu.plugin().chatInput().request(player, prompt, input -> {
                    double parsed;
                    try {
                        parsed = Double.parseDouble(input.trim());
                    } catch (NumberFormatException exception) {
                        return InputResult.error("'" + input + "' is not a valid number.");
                    }
                    if (Double.isNaN(parsed) || Double.isInfinite(parsed)) return InputResult.error("Please enter a finite number.");
                    if (allowMinusOne && Math.abs(parsed + 1.0) < 0.00001) {
                        setter.accept(-1.0);
                        return InputResult.ok(label + " set to " + minusOneLabel + ".");
                    }
                    if (parsed < min || parsed > max) {
                        return InputResult.error(label + " must be between " + formatBound(min, decimal) + " and " + formatBound(max, decimal)
                                + (allowMinusOne ? " (or -1 for " + minusOneLabel + ")" : "") + ".");
                    }
                    if (!decimal && Math.abs(parsed - Math.rint(parsed)) > 0.00001) {
                        return InputResult.error(label + " must be a whole number.");
                    }
                    parsed = round(parsed, decimal ? 2 : 0);
                    setter.accept(parsed);
                    return InputResult.ok(label + " set to " + formatBound(parsed, decimal) + unit + ".");
                });
                return;
            }

            double next;
            if (ctx.dropKey()) {
                next = (allowMinusOne && current != -1.0) ? -1.0 : defaultValue;
            } else if (ctx.left()) {
                double delta = ctx.shift() ? shiftStep : step;
                if (current == -1.0) {
                    // Leaving -1 steps to the lowest concrete value first (0 = banned/disabled, etc.).
                    next = Math.max(min, 0.0);
                } else {
                    next = current + delta;
                }
                next = normalize(next, min, max, allowMinusOne, false);
            } else if (ctx.right()) {
                if (current == -1.0) {
                    next = -1.0;
                } else {
                    double delta = ctx.shift() ? shiftStep : step;
                    next = current - delta;
                    next = normalize(next, min, max, allowMinusOne, true);
                }
            } else {
                GuiSounds.click(player);
                return;
            }
            next = round(next, decimal ? 3 : 0);
            setter.accept(next);
            GuiSounds.click(player);
            menu.refresh();
        });
    }

    public static GuiItem cycle(AbstractDoubleChestMenu menu, String label, Material icon, List<String> options,
                                int currentIndex, List<String> lore, IntConsumer setter) {
        int size = options.size();
        if (size == 0) return GuiItem.display(ItemBuilder.of(Material.BARRIER).name(label).lore("<red>No options configured.</red>").build());
        int index = Math.max(0, Math.min(size - 1, currentIndex));
        List<String> lines = new ArrayList<>();
        if (lore != null) lines.addAll(lore);
        lines.add("");
        for (int i = 0; i < size; i++) {
            if (i == index) lines.add("<aqua><bold>▸ " + options.get(i) + "</bold></aqua>");
            else lines.add("<dark_gray>  " + options.get(i) + "</dark_gray>");
        }
        lines.add("");
        lines.add("<dark_gray>Left-Click <gray>cycle forward <dark_gray>|</dark_gray> <gray>Right-Click <gray>cycle backward");
        ItemStack stack = ItemBuilder.of(icon == null ? Material.COMPARATOR : icon)
                .name("<white><bold>" + label + "</bold></white> <dark_gray>»</dark_gray> <aqua>" + options.get(index) + "</aqua>")
                .lore(lines).build();
        return GuiItem.of(stack, ctx -> {
            int next;
            if (ctx.right() || ctx.shiftRight()) {
                next = (index - 1 + size) % size;
            } else if (ctx.left() || ctx.shiftLeft()) {
                next = (index + 1) % size;
            } else {
                GuiSounds.click(ctx.player());
                return;
            }
            setter.accept(next);
            GuiSounds.click(ctx.player());
            menu.refresh();
        });
    }

    // ------------------------------------------------------------------
    // Formatting helpers
    // ------------------------------------------------------------------

    public static String valueText(double value, boolean decimal, String unit, String minusOneLabel, String zeroLabel, boolean allowMinusOne) {
        if (allowMinusOne && Math.abs(value + 1.0) < 0.00001) return "<gold>" + minusOneLabel + "</gold>";
        if (Math.abs(value) < 0.00001 && zeroLabel != null && !zeroLabel.isBlank()) return "<yellow>" + zeroLabel + "</yellow>";
        return "<aqua>" + formatBound(value, decimal) + (unit == null ? "" : unit) + "</aqua>";
    }

    public static String formatBound(double value, boolean decimal) {
        if (Math.abs(value - Math.rint(value)) < 0.00001) return Long.toString(Math.round(value));
        return String.format(Locale.ROOT, decimal ? "%.2f" : "%.3f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private static String formatStep(double step, boolean decimal) {
        return formatBound(step, true);
    }

    public static double round(double value, int decimals) {
        if (decimals <= 0) return Math.rint(value);
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double normalize(double value, double min, double max, boolean allowMinusOne, boolean fromDecrease) {
        if (allowMinusOne && fromDecrease && value < min) return -1.0;
        return clamp(value, min, max);
    }
}
