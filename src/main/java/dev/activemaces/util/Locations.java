package dev.activemaces.util;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class Locations {
    private Locations() {
    }

    /**
     * Finds the nearest safe standing/drop spot to the origin without ever returning a void location.
     * Searches columns in expanding square rings, then falls back to the world spawn column.
     */
    public static Location findSafeLocation(Location origin, int radius) {
        if (origin == null || origin.getWorld() == null) return null;
        World world = origin.getWorld();
        int baseX = origin.getBlockX();
        int baseZ = origin.getBlockZ();
        int maxRadius = Math.max(1, radius);
        for (int r = 0; r <= maxRadius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    Location candidate = column(world, baseX + dx, baseZ + dz);
                    if (candidate != null) return candidate;
                }
            }
        }
        Location spawn = world.getSpawnLocation();
        Location fallback = column(world, spawn.getBlockX(), spawn.getBlockZ());
        if (fallback != null) return fallback;
        return new Location(world, spawn.getBlockX() + 0.5, Math.max(world.getMinHeight() + 2, spawn.getY()), spawn.getBlockZ() + 0.5);
    }

    private static Location column(World world, int x, int z) {
        try {
            int highestY = world.getHighestBlockYAt(x, z);
            if (highestY <= world.getMinHeight()) return null;
            Block ground = world.getBlockAt(x, highestY, z);
            Material groundType = ground.getType();
            if (groundType.isAir() || groundType == Material.WATER || groundType == Material.LAVA) return null;
            Block above = world.getBlockAt(x, highestY + 1, z);
            Block above2 = world.getBlockAt(x, highestY + 2, z);
            if (isPassable(above) && isPassable(above2)) {
                return new Location(world, x + 0.5, highestY + 1.0, z + 0.5);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean isPassable(Block block) {
        Material type = block.getType();
        if (type == Material.LAVA || type == Material.WATER || type == Material.FIRE || type == Material.SOUL_FIRE) return false;
        return block.isPassable();
    }

    public static boolean isInVoid(Location location) {
        if (location == null || location.getWorld() == null) return false;
        return location.getY() < location.getWorld().getMinHeight() - 2;
    }

    public static boolean isNearVoid(Location location) {
        if (location == null || location.getWorld() == null) return false;
        return location.getY() < location.getWorld().getMinHeight() + 2;
    }
}
