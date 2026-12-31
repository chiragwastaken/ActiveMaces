package dev.activemaces;

import dev.activemaces.combat.CombatBalanceManager;
import dev.activemaces.combat.CombatTagger;
import dev.activemaces.config.ConfigManager;
import dev.activemaces.config.PresetService;
import dev.activemaces.data.DatabaseManager;
import dev.activemaces.effects.HolderEffectBountyManager;
import dev.activemaces.effects.NotificationService;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.GuiManager;
import dev.activemaces.hooks.HookManager;
import dev.activemaces.listeners.CombatListener;
import dev.activemaces.listeners.CraftingListener;
import dev.activemaces.listeners.DeathListener;
import dev.activemaces.listeners.EnchantRestrictionListener;
import dev.activemaces.listeners.StorageListener;
import dev.activemaces.listeners.TrackingListener;
import dev.activemaces.listeners.VaultListener;
import dev.activemaces.recipe.RecipeRitualManager;
import dev.activemaces.scarcity.ScarcityEngine;
import dev.activemaces.storage.StorageRestrictionManager;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.update.UpdateService;
import dev.activemaces.util.DiscordWebhookService;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ActiveMaces — scarcity, anti-dupe, combat balance and a 100% live-configurable 6×9 GUI.
 */
public final class ActiveMacesPlugin extends JavaPlugin {

    private ConfigManager configManager;
    private DatabaseManager databaseManager;
    private DiscordWebhookService webhook;
    private NotificationService notifications;
    private HookManager hooks;
    private MaceTracker tracker;
    private ScarcityEngine scarcity;
    private StorageRestrictionManager storage;
    private RecipeRitualManager recipeRitual;
    private CombatTagger combatTagger;
    private CombatBalanceManager combat;
    private HolderEffectBountyManager effectsBounty;
    private PresetService presets;
    private ChatInputManager chatInput;
    private GuiManager guiManager;
    private VaultListener vaultListener;
    private UpdateService updateService;

    @Override
    public void onEnable() {
        long started = System.currentTimeMillis();

        this.configManager = new ConfigManager(this);
        this.configManager.loadInitial();

        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.initialize();

        this.webhook = new DiscordWebhookService(this);
        this.notifications = new NotificationService(this);

        this.hooks = new HookManager(this);
        this.hooks.initialize();

        this.tracker = new MaceTracker(this);
        this.tracker.initialize();

        this.chatInput = new ChatInputManager(this);
        this.scarcity = new ScarcityEngine(this);
        this.storage = new StorageRestrictionManager(this);
        this.recipeRitual = new RecipeRitualManager(this);
        this.combatTagger = new CombatTagger(this);
        this.combat = new CombatBalanceManager(this);
        this.effectsBounty = new HolderEffectBountyManager(this);
        this.presets = new PresetService(this);
        this.guiManager = new GuiManager(this);

        getServer().getPluginManager().registerEvents(guiManager, this);
        getServer().getPluginManager().registerEvents(chatInput, this);
        getServer().getPluginManager().registerEvents(new TrackingListener(this), this);
        getServer().getPluginManager().registerEvents(new StorageListener(this), this);
        getServer().getPluginManager().registerEvents(new CraftingListener(this), this);
        getServer().getPluginManager().registerEvents(new EnchantRestrictionListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatListener(this), this);
        getServer().getPluginManager().registerEvents(new DeathListener(this), this);
        this.vaultListener = new VaultListener(this);
        getServer().getPluginManager().registerEvents(vaultListener, this);
        registerOptionalVaultDisplayListener();

        PluginCommand command = getCommand("activemaces");
        if (command != null) {
            dev.activemaces.commands.ActiveMacesCommand executor = new dev.activemaces.commands.ActiveMacesCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("Command 'activemaces' is missing from plugin.yml!");
        }

        this.recipeRitual.applyRecipeConfiguration();
        this.combat.startTasks();
        this.effectsBounty.startTasks();

        this.updateService = new UpdateService(this);
        this.updateService.initialize();

        // Full rescan shortly after startup (players may be online with /reload plugins).
        Bukkit.getScheduler().runTaskLater(this, () -> {
            tracker.fullRescan();
            effectsBounty.refreshAfterReload();
            scarcity.scheduleAscensionCheck();
        }, 5L);

        // Persist holder activity every minute so offline inactivity expiry has fresh timestamps.
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                tracker.touchLastSeen(player);
            }
            for (var record : tracker.activeRecords()) {
                if (record.holderUuid == null) continue;
                try {
                    if (Bukkit.getPlayer(java.util.UUID.fromString(record.holderUuid)) != null) {
                        databaseManager.saveMace(record);
                    }
                } catch (Exception ignored) {
                }
            }
        }, 1200L, 1200L);

        // Offline inactivity expiry sweep every five minutes.
        Bukkit.getScheduler().runTaskTimer(this, () -> scarcity.runInactivityExpiry(), 6000L, 6000L);

        getLogger().info("ActiveMaces enabled in " + (System.currentTimeMillis() - started) + " ms — "
                + tracker.activeCount() + " active mace(s), storage mode " + configManager.get().storage.policy.label + ".");
    }

    /**
     * VaultDisplayItemEvent was added after 1.21. Register it dynamically when the server provides it
     * so the same jar still loads cleanly on the oldest supported builds.
     */
    private void registerOptionalVaultDisplayListener() {
        try {
            Class<?> eventClass = Class.forName("org.bukkit.event.block.VaultDisplayItemEvent");
            if (!org.bukkit.event.Event.class.isAssignableFrom(eventClass)) return;
            @SuppressWarnings("unchecked")
            Class<? extends org.bukkit.event.Event> typed = (Class<? extends org.bukkit.event.Event>) eventClass;
            getServer().getPluginManager().registerEvent(typed, new org.bukkit.event.Listener() {
            }, org.bukkit.event.EventPriority.HIGHEST, (listener, event) -> vaultListener.handleVaultDisplay(event), this, true);
            getLogger().info("Vault display-item mirroring enabled (VaultDisplayItemEvent detected).");
        } catch (ClassNotFoundException ignored) {
            // Server predates VaultDisplayItemEvent; actual vault loot is still controlled via LootGenerateEvent.
        } catch (Throwable throwable) {
            getLogger().warning("Optional VaultDisplayItemEvent hook unavailable: " + throwable.getMessage());
        }
    }

    @Override
    public void onDisable() {
        try {
            if (updateService != null) updateService.shutdown();
            if (effectsBounty != null) effectsBounty.shutdown();
            if (combat != null) combat.shutdown();
            if (recipeRitual != null) recipeRitual.shutdown();
            if (guiManager != null) {
                for (Player player : Bukkit.getOnlinePlayers()) guiManager.handleQuit(player);
            }
            if (tracker != null) tracker.shutdown();
            if (hooks != null) hooks.shutdown();
            if (configManager != null) configManager.shutdown();
            if (webhook != null) webhook.shutdown();
            if (databaseManager != null) databaseManager.close();
        } catch (Throwable throwable) {
            getLogger().warning("Error during shutdown: " + throwable.getMessage());
        }
    }

    /** Reloads config.yml from disk and applies every runtime subsystem. */
    public void reloadFromDisk() {
        configManager.reloadFromDisk();
        afterConfigReload("reload");
    }

    /** Called after presets, resets, reloads or full snapshot imports. */
    public void afterConfigReload(String source) {
        if (recipeRitual != null) recipeRitual.applyRecipeConfiguration();
        if (hooks != null) hooks.reloadWorldGuard();
        if (vaultListener != null) vaultListener.invalidateCache();
        if (effectsBounty != null) effectsBounty.refreshAfterReload();
        if (tracker != null) {
            tracker.refreshOnlineItemsLater();
            tracker.rescanOnlinePlayersLater();
        }
        if (scarcity != null) scarcity.scheduleAscensionCheck();
        if (updateService != null) updateService.onConfigChanged();
        if (guiManager != null) {
            Bukkit.getScheduler().runTask(this, () -> {
                if (guiManager != null) guiManager.refreshOpenMenus();
            });
        }
        getLogger().info("Applied live configuration refresh (" + source + ").");
    }

    // ------------------------------------------------------------------
    // Service accessors
    // ------------------------------------------------------------------

    public ConfigManager config() {
        return configManager;
    }

    public DatabaseManager database() {
        return databaseManager;
    }

    public DiscordWebhookService webhook() {
        return webhook;
    }

    public NotificationService notifications() {
        return notifications;
    }

    public HookManager hooks() {
        return hooks;
    }

    public MaceTracker tracker() {
        return tracker;
    }

    public ScarcityEngine scarcity() {
        return scarcity;
    }

    public StorageRestrictionManager storage() {
        return storage;
    }

    public RecipeRitualManager recipeRitual() {
        return recipeRitual;
    }

    public CombatTagger combatTagger() {
        return combatTagger;
    }

    public CombatBalanceManager combat() {
        return combat;
    }

    public HolderEffectBountyManager effectsBounty() {
        return effectsBounty;
    }

    public PresetService presets() {
        return presets;
    }

    public ChatInputManager chatInput() {
        return chatInput;
    }

    public GuiManager guiManager() {
        return guiManager;
    }

    public UpdateService updates() {
        return updateService;
    }
}
