package dev.activemaces.config;

import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;

import java.util.Locale;

/**
 * Every Mace-relevant enchantment that Active Maces tracks with a server-wide quota and level cap.
 */
public enum MaceEnchant {
    DENSITY("density", "Density", 1, 3),
    BREACH("breach", "Breach", 1, 2),
    WIND_BURST("wind_burst", "Wind Burst", 1, 1),
    MENDING("mending", "Mending", 2, 1),
    UNBREAKING("unbreaking", "Unbreaking", 2, 3),
    FIRE_ASPECT("fire_aspect", "Fire Aspect", 1, 2),
    SMITE("smite", "Smite", 1, 5),
    BANE_OF_ARTHROPODS("bane_of_arthropods", "Bane of Arthropods", 1, 5),
    CURSE_OF_VANISHING("curse_of_vanishing", "Curse of Vanishing", 1, 1);

    private final String key;
    private final String display;
    private final int defaultQuota;
    private final int defaultMaxLevel;

    MaceEnchant(String key, String display, int defaultQuota, int defaultMaxLevel) {
        this.key = key;
        this.display = display;
        this.defaultQuota = defaultQuota;
        this.defaultMaxLevel = defaultMaxLevel;
    }

    public String key() {
        return key;
    }

    public String display() {
        return display;
    }

    public int defaultQuota() {
        return defaultQuota;
    }

    public int defaultMaxLevel() {
        return defaultMaxLevel;
    }

    /** Vanilla maximum level, used as the upper bound for the configurable level cap. */
    public int vanillaMaxLevel() {
        return switch (this) {
            case DENSITY -> 5;
            case BREACH -> 4;
            case WIND_BURST -> 3;
            default -> defaultMaxLevel;
        };
    }

    public boolean isTriggerRelevant() {
        return this == DENSITY || this == BREACH || this == WIND_BURST;
    }

    public boolean isDamageEnchant() {
        return this == DENSITY || this == BREACH;
    }

    public Enchantment bukkit() {
        return Enchantment.getByKey(NamespacedKey.minecraft(key));
    }

    public static MaceEnchant fromKey(String raw) {
        if (raw == null) return null;
        String normalized = raw.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (MaceEnchant value : values()) {
            if (value.key.equals(normalized) || value.name().equalsIgnoreCase(normalized)) {
                return value;
            }
        }
        return null;
    }

    public static MaceEnchant fromBukkit(Enchantment enchantment) {
        if (enchantment == null) return null;
        NamespacedKey key = enchantment.getKey();
        return fromKey(key.getKey());
    }
}
