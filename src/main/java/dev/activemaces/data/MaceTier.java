package dev.activemaces.data;

import dev.activemaces.config.MaceEnchant;

import java.util.Set;

public enum MaceTier {
    PLAIN("Plain", "plain"),
    DENSITY("Density", "density"),
    BREACH("Breach", "breach"),
    WIND_BURST("Wind Burst", "wind_burst");

    private final String label;
    private final String key;

    MaceTier(String label, String key) {
        this.label = label;
        this.key = key;
    }

    public String label() {
        return label;
    }

    public String key() {
        return key;
    }

    /** Tier badge priority: Wind Burst > Breach > Density > Plain. */
    public static MaceTier fromClaims(Set<MaceEnchant> claims) {
        if (claims.contains(MaceEnchant.WIND_BURST)) return WIND_BURST;
        if (claims.contains(MaceEnchant.BREACH)) return BREACH;
        if (claims.contains(MaceEnchant.DENSITY)) return DENSITY;
        return PLAIN;
    }
}
