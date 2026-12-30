package dev.activemaces.util;

import org.bukkit.attribute.Attribute;

import java.lang.reflect.Field;

/**
 * Bukkit renamed several Attribute constants in 1.21.3 (for example GENERIC_MAX_HEALTH became
 * MAX_HEALTH). Resolving them reflectively lets one jar run unchanged from 1.21 through 26.x.
 */
public final class AttributeCompat {
    private static volatile Attribute maxHealth;
    private static volatile Attribute armor;

    private AttributeCompat() {
    }

    public static Attribute maxHealth() {
        Attribute value = maxHealth;
        if (value == null) {
            value = find("MAX_HEALTH", "GENERIC_MAX_HEALTH");
            maxHealth = value;
        }
        return value;
    }

    public static Attribute armor() {
        Attribute value = armor;
        if (value == null) {
            value = find("ARMOR", "GENERIC_ARMOR");
            armor = value;
        }
        return value;
    }

    private static Attribute find(String... names) {
        for (String name : names) {
            try {
                Field field = Attribute.class.getField(name);
                Object raw = field.get(null);
                if (raw instanceof Attribute attribute) return attribute;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
