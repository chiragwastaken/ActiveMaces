package dev.activemaces.gui.framework;

import dev.activemaces.util.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * MiniMessage-first ItemStack builder for GUI icons. Names and lore are never italic.
 */
public final class ItemBuilder {

    private final Material material;
    private String name = "";
    private final List<String> lore = new ArrayList<>();
    private int amount = 1;
    private boolean glow;
    private boolean hideTooltip;
    private boolean unbreakable;
    private Integer customModelData;
    private boolean hideAttributes = true;

    private ItemBuilder(Material material) {
        this.material = material;
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(material == null ? Material.STONE : material);
    }

    public ItemBuilder name(String miniMessage) {
        this.name = miniMessage;
        return this;
    }

    public ItemBuilder lore(String miniMessage) {
        this.lore.add(miniMessage);
        return this;
    }

    public ItemBuilder lore(String first, String... more) {
        this.lore.add(first);
        this.lore.addAll(java.util.Arrays.asList(more));
        return this;
    }

    public ItemBuilder lore(List<String> lines) {
        this.lore.addAll(lines);
        return this;
    }

    public ItemBuilder blank() {
        this.lore.add("");
        return this;
    }

    public ItemBuilder amount(int amount) {
        this.amount = Math.max(1, Math.min(64, amount));
        return this;
    }

    public ItemBuilder glow(boolean glow) {
        this.glow = glow;
        return this;
    }

    public ItemBuilder hideTooltip(boolean hide) {
        this.hideTooltip = hide;
        return this;
    }

    public ItemBuilder unbreakable(boolean unbreakable) {
        this.unbreakable = unbreakable;
        return this;
    }

    public ItemBuilder customModelData(Integer data) {
        this.customModelData = data;
        return this;
    }

    public ItemBuilder hideAttributes(boolean hide) {
        this.hideAttributes = hide;
        return this;
    }

    public ItemStack build() {
        ItemStack stack = new ItemStack(material, amount);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        if (name == null || name.isEmpty()) {
            meta.displayName(Component.empty());
        } else {
            meta.displayName(Text.parse(name).decoration(TextDecoration.ITALIC, false));
        }
        if (!lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                lines.add(Text.parse(line).decoration(TextDecoration.ITALIC, false));
            }
            meta.lore(lines);
        }
        if (glow) meta.setEnchantmentGlintOverride(true);
        if (unbreakable) meta.setUnbreakable(true);
        if (customModelData != null) meta.setCustomModelData(customModelData);
        if (hideTooltip) meta.addItemFlags(ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        if (hideAttributes) meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        stack.setItemMeta(meta);
        return stack;
    }
}
