package dev.activemaces.hooks;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Runtime-detected optional integrations. Nothing here is required: every hook fails soft and
 * the plugin keeps working with zero dependencies. All four hooks use reflection (PAPI's
 * expansion API is the only compile-time optional dependency).
 */
public final class HookManager {

    private final ActiveMacesPlugin plugin;
    private ActiveMacesPlaceholderExpansion papiExpansion;

    // Vault (reflection)
    private Object vaultEconomy;
    private Method vaultDeposit;
    private Method vaultFormat;
    private Field vaultSuccessField;

    // WorldGuard (reflection)
    private Object worldGuardFlag;
    private Object worldGuardRegionQuery;
    private Method worldGuardGetApplicable;
    private Method worldGuardQueryValue;
    private Method worldGuardGetRegions;
    private Method worldGuardRegionIdMethod;
    private boolean worldGuardReady;

    // CombatLogX (reflection)
    private Object combatLogXManager;
    private Method combatLogXIsInCombat;

    private boolean papiReady;
    private boolean vaultReady;
    private boolean combatLogXReady;

    public HookManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public void initialize() {
        setupPlaceholderApi();
        setupVault();
        setupWorldGuard();
        setupCombatLogX();
        plugin.getLogger().info("Optional hooks — PlaceholderAPI: " + (papiReady ? "yes" : "no")
                + ", Vault: " + (vaultReady ? "yes" : "no")
                + ", WorldGuard: " + (worldGuardReady ? "yes" : "no")
                + ", CombatLogX: " + (combatLogXReady ? "yes" : "no"));
    }

    public void shutdown() {
        if (papiExpansion != null) {
            try {
                if (papiExpansion.isRegistered()) papiExpansion.unregister();
            } catch (Throwable ignored) {
            }
            papiExpansion = null;
        }
    }

    // ------------------------------------------------------------------
    // PlaceholderAPI
    // ------------------------------------------------------------------

    private void setupPlaceholderApi() {
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") == null) return;
        try {
            papiExpansion = new ActiveMacesPlaceholderExpansion(plugin);
            if (papiExpansion.register()) {
                papiReady = true;
            } else {
                plugin.getLogger().warning("PlaceholderAPI was found but the ActiveMaces expansion could not be registered.");
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("PlaceholderAPI hook disabled: " + throwable.getMessage());
        }
    }

    public String applyPlaceholderApi(Player player, String text) {
        if (!papiReady || player == null || text == null || text.indexOf('%') < 0) return text;
        try {
            return PlaceholderAPI.setPlaceholders(player, text);
        } catch (Throwable throwable) {
            return text;
        }
    }

    // ------------------------------------------------------------------
    // Vault
    // ------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    private void setupVault() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) return;
        try {
            Class<?> economyClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration((Class<Object>) economyClass);
            if (registration == null || registration.getProvider() == null) return;
            vaultEconomy = registration.getProvider();
            vaultDeposit = economyClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            try {
                vaultFormat = economyClass.getMethod("format", double.class);
            } catch (NoSuchMethodException ignored) {
            }
            Class<?> responseClass = Class.forName("net.milkbowl.vault.economy.EconomyResponse");
            vaultSuccessField = responseClass.getField("transactionSuccess");
            vaultReady = true;
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Vault hook disabled: " + throwable.getMessage());
            vaultEconomy = null;
            vaultReady = false;
        }
    }

    public boolean isVaultReady() {
        return vaultReady;
    }

    public boolean depositVault(OfflinePlayer player, double amount) {
        if (!vaultReady || vaultEconomy == null || vaultDeposit == null || player == null || amount <= 0) return false;
        try {
            Object response = vaultDeposit.invoke(vaultEconomy, player, amount);
            if (response == null) return true;
            return vaultSuccessField == null || vaultSuccessField.getBoolean(response);
        } catch (Throwable throwable) {
            plugin.getLogger().warning("Vault deposit failed: " + throwable.getMessage());
            return false;
        }
    }

    public String formatVault(double amount) {
        if (vaultReady && vaultFormat != null && vaultEconomy != null) {
            try {
                Object formatted = vaultFormat.invoke(vaultEconomy, amount);
                if (formatted != null) return formatted.toString();
            } catch (Throwable ignored) {
            }
        }
        return "$" + String.format(Locale.ROOT, "%,.2f", amount);
    }

    // ------------------------------------------------------------------
    // WorldGuard
    // ------------------------------------------------------------------

    /** Re-reads the configured flag name / toggles and re-binds the WorldGuard query objects. */
    public void reloadWorldGuard() {
        worldGuardReady = false;
        worldGuardFlag = null;
        worldGuardRegionQuery = null;
        worldGuardGetApplicable = null;
        worldGuardQueryValue = null;
        worldGuardGetRegions = null;
        worldGuardRegionIdMethod = null;
        worldGuardAdaptMethod = null;
        worldGuardAdaptedLocation = false;
        worldGuardBukkitAdapterClass = null;
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") != null) {
            setupWorldGuard();
        }
    }

    private void setupWorldGuard() {
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) return;
        try {
            Class<?> worldGuardClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object worldGuard = worldGuardClass.getMethod("getInstance").invoke(null);
            Object platform = worldGuardClass.getMethod("getPlatform").invoke(worldGuard);

            // Register (or fetch) the custom allow-active-mace StateFlag.
            try {
                Object flagRegistry = worldGuardClass.getMethod("getFlagRegistry").invoke(worldGuard);
                Class<?> stateFlagClass = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag");
                String flagName = plugin.config().get().combat.worldGuardFlagName;
                Object existing = null;
                try {
                    existing = flagRegistry.getClass().getMethod("get", String.class).invoke(flagRegistry, flagName);
                } catch (Throwable ignored) {
                }
                if (existing == null) {
                    Object flag = stateFlagClass.getConstructor(String.class, boolean.class).newInstance(flagName, true);
                    try {
                        flagRegistry.getClass().getMethod("register", Class.forName("com.sk89q.worldguard.protection.flags.Flag")).invoke(flagRegistry, flag);
                    } catch (java.lang.reflect.InvocationTargetException exception) {
                        if (exception.getCause() == null || !exception.getCause().getClass().getSimpleName().contains("Fault")) throw exception;
                    }
                    existing = flag;
                }
                worldGuardFlag = existing;
            } catch (Throwable throwable) {
                plugin.getLogger().warning("WorldGuard custom flag registration failed (region blacklist still works): " + throwable.getMessage());
                worldGuardFlag = null;
            }

            Object regionContainer = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            worldGuardRegionQuery = regionContainer.getClass().getMethod("createQuery").invoke(regionContainer);

            Class<?> bukkitAdapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            Method adapt = bukkitAdapter.getMethod("adapt", Location.class);
            Class<?> worldEditLocation = Class.forName("com.sk89q.worldedit.util.Location");
            for (Method method : worldGuardRegionQuery.getClass().getMethods()) {
                if (method.getName().equals("getApplicableRegions") && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isAssignableFrom(worldEditLocation)) {
                    worldGuardGetApplicable = method;
                    break;
                }
            }
            if (worldGuardGetApplicable == null) {
                for (Method method : worldGuardRegionQuery.getClass().getMethods()) {
                    if (method.getName().equals("getApplicableRegions") && method.getParameterCount() == 1) {
                        worldGuardGetApplicable = method;
                        break;
                    }
                }
            }
            if (worldGuardGetApplicable == null) throw new NoSuchMethodException("getApplicableRegions");
            // Keep a reference to the adapter method via a holder field encoded into the query helper below.
            this.worldGuardAdaptMethod = adapt;
            this.worldGuardAdaptedLocation = true;
            this.worldGuardBukkitAdapterClass = bukkitAdapter;

            worldGuardReady = true;
        } catch (Throwable throwable) {
            plugin.getLogger().warning("WorldGuard hook disabled: " + throwable.getMessage());
            worldGuardReady = false;
        }
    }

    private Method worldGuardAdaptMethod;
    private boolean worldGuardAdaptedLocation;
    private Class<?> worldGuardBukkitAdapterClass;

    private Object queryWorldGuard(Location location) {
        if (!worldGuardReady || location == null || location.getWorld() == null) return null;
        try {
            Object argument = location;
            if (worldGuardAdaptedLocation && worldGuardAdaptMethod != null) {
                argument = worldGuardAdaptMethod.invoke(null, location);
            }
            Object regions = worldGuardGetApplicable.invoke(worldGuardRegionQuery, argument);
            if (regions == null) return null;
            if (worldGuardQueryValue == null) {
                for (Method method : regions.getClass().getMethods()) {
                    if (method.getName().equals("queryValue") && method.getParameterCount() == 2) {
                        worldGuardQueryValue = method;
                        break;
                    }
                }
            }
            if (worldGuardGetRegions == null) {
                for (Method method : regions.getClass().getMethods()) {
                    if (method.getName().equals("getRegions") && method.getParameterCount() == 0) {
                        worldGuardGetRegions = method;
                        break;
                    }
                }
            }
            return regions;
        } catch (Throwable throwable) {
            return null;
        }
    }

    public boolean isMaceCombatAllowed(Player attacker, LivingEntity victim) {
        if (!worldGuardReady) return true;
        ActiveMacesConfig.Combat combat = plugin.config().get().combat;
        if (isLocationBlocked(attacker.getLocation(), combat)) return false;
        return !(victim instanceof Player) || isLocationBlocked(victim.getLocation(), combat);
    }

    private boolean isLocationBlocked(Location location, ActiveMacesConfig.Combat combat) {
        Object regions = queryWorldGuard(location);
        if (regions == null) return false;
        try {
            if (worldGuardGetRegions != null) {
                Object set = worldGuardGetRegions.invoke(regions);
                if (set instanceof Iterable<?> iterable) {
                    for (Object region : iterable) {
                        if (region == null || combat.worldGuardBlacklistedRegions.isEmpty()) continue;
                        Method idMethod = worldGuardRegionIdMethod;
                        if (idMethod == null) {
                            idMethod = region.getClass().getMethod("getId");
                            worldGuardRegionIdMethod = idMethod;
                        }
                        String id = String.valueOf(idMethod.invoke(region));
                        for (String blocked : combat.worldGuardBlacklistedRegions) {
                            if (blocked != null && blocked.equalsIgnoreCase(id)) return true;
                        }
                    }
                }
            }
            if (combat.worldGuardFlagEnabled && worldGuardFlag != null && worldGuardQueryValue != null) {
                Object value = worldGuardQueryValue.invoke(regions, null, worldGuardFlag);
                if (value != null && value.toString().equalsIgnoreCase("DENY")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // CombatLogX
    // ------------------------------------------------------------------

    private void setupCombatLogX() {
        if (Bukkit.getPluginManager().getPlugin("CombatLogX") == null) return;
        try {
            Object combatLogX = Bukkit.getPluginManager().getPlugin("CombatLogX");
            Object manager = null;
            for (String accessor : new String[]{"getCombatManager", "getManager"}) {
                try {
                    manager = combatLogX.getClass().getMethod(accessor).invoke(combatLogX);
                    if (manager != null) break;
                } catch (NoSuchMethodException ignored) {
                }
            }
            if (manager == null) {
                try {
                    Object api = combatLogX.getClass().getMethod("getAPI").invoke(combatLogX);
                    if (api != null) manager = api.getClass().getMethod("getCombatManager").invoke(api);
                } catch (Throwable ignored) {
                }
            }
            if (manager == null) return;
            for (Method method : manager.getClass().getMethods()) {
                if (method.getName().equals("isInCombat") && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isAssignableFrom(Player.class)) {
                    combatLogXManager = manager;
                    combatLogXIsInCombat = method;
                    combatLogXReady = true;
                    return;
                }
            }
        } catch (Throwable throwable) {
            plugin.getLogger().warning("CombatLogX hook disabled: " + throwable.getMessage());
        }
    }

    public boolean isInCombatLogX(Player player) {
        if (!combatLogXReady || combatLogXManager == null || combatLogXIsInCombat == null || player == null) return false;
        try {
            Object result = combatLogXIsInCombat.invoke(combatLogXManager, player);
            return result instanceof Boolean bool && bool;
        } catch (Throwable throwable) {
            return false;
        }
    }

    public boolean isPlaceholderApiReady() {
        return papiReady;
    }

    public boolean isWorldGuardReady() {
        return worldGuardReady;
    }

    public boolean isCombatLogXReady() {
        return combatLogXReady;
    }
}
