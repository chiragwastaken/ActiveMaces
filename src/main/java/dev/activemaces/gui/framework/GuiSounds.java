package dev.activemaces.gui.framework;

import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

public final class GuiSounds {
    private GuiSounds() {
    }

    public static void click(Player player) {
        if (player != null) player.playSound(player.getLocation(), "minecraft:ui.button.click", SoundCategory.MASTER, 0.55f, 1.35f);
    }

    public static void toggle(Player player, boolean enabled) {
        if (player == null) return;
        if (enabled) player.playSound(player.getLocation(), "minecraft:block.note_block.pling", SoundCategory.MASTER, 0.7f, 1.5f);
        else player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.65f, 0.8f);
    }

    public static void save(Player player) {
        if (player != null) player.playSound(player.getLocation(), "minecraft:entity.experience_orb.pickup", SoundCategory.MASTER, 0.8f, 1.6f);
    }

    public static void error(Player player) {
        if (player != null) player.playSound(player.getLocation(), "minecraft:block.note_block.bass", SoundCategory.MASTER, 0.9f, 0.55f);
    }

    public static void open(Player player) {
        if (player != null) player.playSound(player.getLocation(), "minecraft:block.chest.open", SoundCategory.MASTER, 0.45f, 1.4f);
    }

    public static void confirm(Player player) {
        if (player != null) player.playSound(player.getLocation(), "minecraft:block.anvil.use", SoundCategory.MASTER, 0.8f, 1.2f);
    }
}
