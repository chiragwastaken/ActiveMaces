package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.ChatInputManager;
import dev.activemaces.gui.framework.ClickContext;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiSounds;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.recipe.RecipeRitualManager;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Menu 8 — Custom 3×3 Recipe, Ominous Vaults & Forging Ritual. Page 1 is the interactive recipe
 * editor; page 2 holds Heavy Core, vault and ritual settings.
 */
public final class RecipeRitualMenu extends AbstractDoubleChestMenu {

    private static final int[] GRID_SLOTS = {11, 12, 13, 20, 21, 22, 29, 30, 31};
    private static final int[] CYAN_FRAME = {10, 14, 19, 23, 28, 32, 37, 38, 39, 40, 41};
    private static final int ARROW_SLOT = 33;
    private static final int RESULT_SLOT = 34;
    private static final int SAVE_SLOT = 15;
    private static final int CLEAR_SLOT = 16;
    private static final int LOAD_VANILLA_SLOT = 24;
    private static final int CUSTOM_TOGGLE_SLOT = 25;
    private static final int VANILLA_TOGGLE_SLOT = 42;
    private static final int RITUAL_TOGGLE_SLOT = 43;

    public RecipeRitualMenu(ActiveMacesPlugin plugin, Player viewer, int page) {
        super(plugin, viewer, "<gradient:#8be9a8:#2ecc71><bold>Recipe & Ritual</bold></gradient> <dark_gray>»</dark_gray> <white>Crafting, Vaults & Forging</white>");
        setPage(Math.max(0, Math.min(1, page)));
    }

    @Override
    protected String bannerTitle() {
        return "CUSTOM 3×3 RECIPE, OMINOUS VAULTS & FORGING RITUAL";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.CRAFTING_TABLE;
    }

    @Override
    protected List<String> bannerLore() {
        return List.of(
                "<gray>Page 1: click a grid slot with an item on your cursor to copy its material.</gray>",
                "<gray>Drag across grid slots to paint; right-click a grid slot to clear it.</gray>",
                "<gray>Ingredients are templates and are never consumed from your cursor.</gray>"
        );
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "acquisition";
    }

    @Override
    protected int customPageCount() {
        return 2;
    }

    @Override
    protected boolean customLayoutActive() {
        return true;
    }

    @Override
    protected GuiItem contextAction() {
        if (page() == 0) {
            return GuiItem.of(ItemBuilder.of(Material.HEAVY_CORE)
                    .name("<gradient:#ffcc33:#ff7b00><bold>Next: Vault & Ritual Settings</bold></gradient>")
                    .lore("<gray>Heavy Core cap, vault fallback, ominous chance,</gray>")
                    .lore("<gray>ritual duration/coords/lightning and disabled worlds.</gray>")
                    .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open page 2</gray>").build(),
                    ctx -> {
                        GuiSounds.click(ctx.player());
                        setPage(1);
                        refresh();
                    });
        }
        return GuiItem.of(ItemBuilder.of(Material.CRAFTING_TABLE)
                .name("<gradient:#8be9a8:#2ecc71><bold>Back: 3×3 Recipe Editor</bold></gradient>")
                .lore("<gray>Return to the interactive crafting grid.</gray>")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open page 1</gray>").build(),
                ctx -> {
                    GuiSounds.click(ctx.player());
                    setPage(0);
                    refresh();
                });
    }

    @Override
    protected List<GuiItem> content() {
        // Only page 2 (index 1) uses this list directly; page 1 is fully custom-drawn.
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Acquisition a = cfg.acquisition;
        ActiveMacesConfig.ForgingRitual r = a.forgingRitual;
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.number(this, "Heavy Core Max Cap", Material.HEAVY_CORE, a.heavyCoreMaxCap,
                1, 5, -1, 0, 1000, true, false, "", "Unlimited", "Zero allowed",
                List.of("<gray>Server-wide Heavy Core cap used by vault drops.", "<gray>-1 = unlimited. Counts online inventories, ender chests,", "<gray>dropped Heavy Cores and loaded container inventories."),
                value -> plugin.config().update(c -> c.acquisition.heavyCoreMaxCap = (int) value)));

        items.add(GuiWidgets.toggle(this, "Block Heavy Core Vault Drop When Capped", Material.VAULT, a.blockHeavyCoreVaultDropWhenCapped,
                List.of("<gray>When the Heavy Core cap is reached, vault loot", "<gray>replaces Heavy Cores with the fallback reward."),
                value -> plugin.config().update(c -> c.acquisition.blockHeavyCoreVaultDropWhenCapped = value)));

        items.add(GuiItem.of(ItemBuilder.of(Material.DIAMOND)
                .name("<white><bold>Vault Fallback Reward</bold></white> <dark_gray>»</dark_gray> <aqua>" + Text.safe(a.vaultFallbackReward) + "</aqua>")
                .lore("<gray>Item given instead of a capped Heavy Core.", "<gray>Format: <white>MATERIAL</white> or <white>MATERIAL:AMOUNT</white> (1-64).", "<gray>Example: <white>DIAMOND:2</white> or <white>NETHERITE_SCRAP:1</white>.", "<gray>Use <white>NONE</white> to drop nothing.")
                .blank().lore("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Type a fallback reward</gray>").build(),
                ctx -> plugin.chatInput().request(ctx.player(), "Enter the vault fallback reward <gray>(MATERIAL or MATERIAL:AMOUNT, or NONE)</gray>", input -> {
                    String raw = input.trim().toUpperCase(Locale.ROOT);
                    if (raw.equals("NONE")) {
                        plugin.config().update(c -> c.acquisition.vaultFallbackReward = "NONE");
                        return ChatInputManager.InputResult.ok("Vault fallback reward disabled.");
                    }
                    String[] parts = raw.split(":");
                    Material material = Material.matchMaterial(parts[0].trim());
                    if (material == null || material.isAir() || material == Material.HEAVY_CORE) {
                        return ChatInputManager.InputResult.error("'" + parts[0] + "' is not a valid fallback item material.");
                    }
                    int amount = 1;
                    if (parts.length > 1) {
                        try {
                            amount = Integer.parseInt(parts[1].trim());
                        } catch (NumberFormatException exception) {
                            return ChatInputManager.InputResult.error("Amount must be a whole number between 1 and 64.");
                        }
                        if (amount < 1 || amount > 64) return ChatInputManager.InputResult.error("Amount must be between 1 and 64.");
                    }
                    String value = material.name() + ":" + amount;
                    plugin.config().update(c -> c.acquisition.vaultFallbackReward = value);
                    return ChatInputManager.InputResult.ok("Vault fallback reward set to " + value + ".");
                })));

        items.add(GuiWidgets.number(this, "Ominous Vault Heavy Core Chance Override", Material.TRIAL_KEY, a.ominousVaultHeavyCoreChanceOverride,
                0.05, 0.25, -1.0, 0.0, 1.0, true, true, "", "Vanilla chance", "Never",
                List.of("<gray>Overrides the Heavy Core chance in ominous vault loot.", "<gray>-1 keeps the vanilla loot table chance.", "<gray>0.0 = never, 1.0 = always. Values are probabilities."),
                value -> plugin.config().update(c -> c.acquisition.ominousVaultHeavyCoreChanceOverride = value)));

        items.add(GuiWidgets.toggle(this, "Forging Ritual Enabled", Material.BEACON, r.enabled,
                List.of("<gray>When ON, crafting a mace starts a timed ritual", "<gray>instead of giving the mace immediately.", "<gray>Ingredients are escrowed and refunded if interrupted."),
                value -> plugin.config().update(c -> c.acquisition.forgingRitual.enabled = value)));

        items.add(GuiWidgets.number(this, "Forging Ritual Duration", Material.CLOCK, r.durationSeconds,
                1, 15, 60, 1, 3600, false, false, "s", "Unlimited", "1s",
                List.of("<gray>Ritual countdown length. The smith must survive", "<gray>and protect the forge until it completes."),
                value -> plugin.config().update(c -> c.acquisition.forgingRitual.durationSeconds = (int) value)));

        items.add(GuiWidgets.toggle(this, "Ritual: Broadcast Approx Coords", Material.COMPASS, r.broadcastApproxCoords,
                List.of("<gray>Announces the ritual location rounded to", "<gray>the nearest 100 blocks on both axes."),
                value -> plugin.config().update(c -> c.acquisition.forgingRitual.broadcastApproxCoords = value)));

        items.add(GuiWidgets.toggle(this, "Ritual: Cosmetic Lightning", Material.LIGHTNING_ROD, r.cosmeticLightning,
                List.of("<gray>Strikes harmless cosmetic lightning around", "<gray>the forge during the ritual and on completion."),
                value -> plugin.config().update(c -> c.acquisition.forgingRitual.cosmeticLightning = value)));

        items.add(GuiWidgets.toggle(this, "Ritual: Cancel on Death or Damage", Material.TOTEM_OF_UNDYING, r.cancelOnDeathOrDamage,
                List.of("<gray>Taking damage or dying cancels the ritual", "<gray>and refunds the escrowed ingredients."),
                value -> plugin.config().update(c -> c.acquisition.forgingRitual.cancelOnDeathOrDamage = value)));

        List<String> worldLore = new ArrayList<>();
        worldLore.add("<gray>Worlds where mace crafting (table, crafter, ritual) is blocked.");
        worldLore.add("<gray>Current: <white>" + (cfg.combat.disabledCraftingWorlds.isEmpty() ? "none" : String.join(", ", cfg.combat.disabledCraftingWorlds)) + "</white>");
        worldLore.add("");
        worldLore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Manage disabled crafting worlds</gray>");
        items.add(GuiItem.of(ItemBuilder.of(Material.CRAFTING_TABLE)
                .name("<gradient:#8be9a8:#2ecc71><bold>Disabled Crafting Worlds</bold></gradient> <dark_gray>(" + cfg.combat.disabledCraftingWorlds.size() + ")</dark_gray>")
                .lore(worldLore).glow(!cfg.combat.disabledCraftingWorlds.isEmpty()).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new ListEditorMenu(plugin, ctx.player(),
                        ListEditorMenu.ListKind.DISABLED_CRAFTING_WORLDS, () -> new RecipeRitualMenu(plugin, viewer, 1)))));

        return items;
    }

    @Override
    protected void placeContent(ItemStack[] items, List<GuiItem> content, int page, int pages) {
        if (page == 0) {
            placeEditor(items);
            return;
        }
        // Page 2 uses the default 4×7 grid but always starts at content index 0.
        for (int index = 0; index < CONTENT_PER_PAGE && index < content.size(); index++) {
            GuiItem item = content.get(index);
            if (item != null && item.icon() != null) items[INNER_SLOTS[index]] = item.icon().clone();
        }
    }

    private void placeEditor(ItemStack[] items) {
        ActiveMacesConfig cfg = plugin.config().get();
        List<String> grid = cfg.acquisition.customRecipeGrid;
        ItemStack cyan = ItemBuilder.of(Material.CYAN_STAINED_GLASS_PANE).name(" ").hideTooltip(true).build();
        for (int slot : CYAN_FRAME) items[slot] = cyan.clone();

        for (int index = 0; index < 9; index++) {
            Material material = RecipeRitualManager.materialOrNull(grid.size() > index ? grid.get(index) : null);
            int slot = GRID_SLOTS[index];
            if (material == null) {
                items[slot] = ItemBuilder.of(Material.GRAY_STAINED_GLASS_PANE)
                        .name("<dark_gray>Empty Ingredient Slot</dark_gray>")
                        .lore("<gray>Click with an item on your cursor to", "<gray>copy its material into this slot.").build();
            } else {
                items[slot] = ItemBuilder.of(material)
                        .name("<white><bold>" + pretty(material) + "</bold></white>")
                        .lore("<gray>Recipe ingredient template (not consumed).")
                        .lore("<gray>Left-Click with another item to replace.")
                        .lore("<gray>Right-Click to clear.").build();
            }
        }

        items[ARROW_SLOT] = ItemBuilder.of(Material.SPECTRAL_ARROW)
                .name("<yellow><bold>➜</bold></yellow>")
                .lore("<gray>The 3×3 pattern above is matched", "<gray>as a shaped recipe for a Mace.").build();

        items[RESULT_SLOT] = ItemBuilder.of(Material.MACE)
                .name("<gradient:#ffcc33:#ff7b00><bold>Result: Mace</bold></gradient>")
                .lore("<gray>Shaped recipe output is always one Mace.")
                .lore("<gray>Custom recipe: " + (cfg.acquisition.customRecipeEnabled ? "<green>enabled</green>" : "<red>disabled</red>"))
                .lore("<gray>Vanilla recipe disabled: " + (cfg.acquisition.disableVanillaRecipe ? "<green>yes</green>" : "<red>no</red>"))
                .glow(true).build();

        items[SAVE_SLOT] = ItemBuilder.of(Material.EMERALD_BLOCK)
                .name("<green><bold>Save Recipe</bold></green>")
                .lore("<gray>Force-save config.yml and re-register", "<gray>the Bukkit shaped recipe immediately.")
                .build();

        items[CLEAR_SLOT] = ItemBuilder.of(Material.BARRIER)
                .name("<red><bold>Clear 3×3 Grid</bold></red>")
                .lore("<gray>Set every ingredient slot to empty.</gray>")
                .build();

        items[LOAD_VANILLA_SLOT] = ItemBuilder.of(Material.HEAVY_CORE)
                .name("<yellow><bold>Load Vanilla Recipe</bold></yellow>")
                .lore("<gray>Heavy Core above a Breeze Rod in the center column.</gray>")
                .build();

        items[CUSTOM_TOGGLE_SLOT] = ItemBuilder.of(cfg.acquisition.customRecipeEnabled ? Material.LIME_DYE : Material.GRAY_DYE)
                .name("<white><bold>Custom Recipe Enabled</bold></white> <dark_gray>»</dark_gray> " + (cfg.acquisition.customRecipeEnabled ? "<green>● ENABLED</green>" : "<red>○ DISABLED</red>"))
                .lore("<gray>Registers activemaces:custom_mace as a shaped recipe.").glow(cfg.acquisition.customRecipeEnabled).build();

        items[VANILLA_TOGGLE_SLOT] = ItemBuilder.of(cfg.acquisition.disableVanillaRecipe ? Material.LIME_DYE : Material.GRAY_DYE)
                .name("<white><bold>Disable Vanilla Recipe</bold></white> <dark_gray>»</dark_gray> " + (cfg.acquisition.disableVanillaRecipe ? "<green>● ENABLED</green>" : "<red>○ DISABLED</red>"))
                .lore("<gray>Removes minecraft:mace so only the custom recipe remains.").glow(cfg.acquisition.disableVanillaRecipe).build();

        items[RITUAL_TOGGLE_SLOT] = ItemBuilder.of(cfg.acquisition.forgingRitual.enabled ? Material.BEACON : Material.GLASS)
                .name("<white><bold>Forging Ritual</bold></white> <dark_gray>»</dark_gray> " + (cfg.acquisition.forgingRitual.enabled ? "<green>● ENABLED</green>" : "<red>○ DISABLED</red>"))
                .lore("<gray>Duration: <white>" + cfg.acquisition.forgingRitual.durationSeconds + "s</white> <dark_gray>|</dark_gray> <gray>Coords: " + (cfg.acquisition.forgingRitual.broadcastApproxCoords ? "broadcast" : "hidden") + "</gray>")
                .lore("<gray>Open page 2 for vault, ritual and world settings.</gray>").glow(cfg.acquisition.forgingRitual.enabled).build();
    }

    @Override
    protected void handleCustomContentClick(ClickContext ctx, List<GuiItem> content, int pages) {
        if (page() == 1) {
            int inner = innerIndexOf(ctx.slot());
            if (inner >= 0 && inner < content.size()) {
                GuiItem item = content.get(inner);
                if (item != null && item.action() != null) item.action().accept(ctx);
            }
            return;
        }

        int slot = ctx.slot();
        int gridIndex = gridIndexOf(slot);
        if (gridIndex >= 0) {
            editGrid(ctx, gridIndex);
            return;
        }
        switch (slot) {
            case SAVE_SLOT -> {
                plugin.config().flushNow();
                plugin.recipeRitual().applyRecipeConfiguration();
                ctx.player().sendMessage(Text.parse(plugin.config().get().prefix + "<green>Recipe saved to config.yml and re-registered live.</green>"));
                GuiSounds.save(ctx.player());
                refresh();
            }
            case CLEAR_SLOT -> {
                plugin.config().update(c -> {
                    List<String> cleared = new ArrayList<>();
                    for (int i = 0; i < 9; i++) cleared.add("EMPTY");
                    c.acquisition.customRecipeGrid = cleared;
                });
                plugin.recipeRitual().applyRecipeConfiguration();
                GuiSounds.toggle(ctx.player(), false);
                refresh();
            }
            case LOAD_VANILLA_SLOT -> {
                plugin.config().update(c -> c.acquisition.customRecipeGrid = ActiveMacesConfig.Acquisition.defaultRecipeGrid());
                plugin.recipeRitual().applyRecipeConfiguration();
                GuiSounds.save(ctx.player());
                refresh();
            }
            case CUSTOM_TOGGLE_SLOT -> {
                boolean[] next = new boolean[1];
                plugin.config().update(c -> {
                    c.acquisition.customRecipeEnabled = !c.acquisition.customRecipeEnabled;
                    next[0] = c.acquisition.customRecipeEnabled;
                });
                plugin.recipeRitual().applyRecipeConfiguration();
                GuiSounds.toggle(ctx.player(), next[0]);
                refresh();
            }
            case VANILLA_TOGGLE_SLOT -> {
                boolean[] next = new boolean[1];
                plugin.config().update(c -> {
                    c.acquisition.disableVanillaRecipe = !c.acquisition.disableVanillaRecipe;
                    next[0] = c.acquisition.disableVanillaRecipe;
                });
                plugin.recipeRitual().applyRecipeConfiguration();
                GuiSounds.toggle(ctx.player(), next[0]);
                refresh();
            }
            case RITUAL_TOGGLE_SLOT -> {
                boolean[] next = new boolean[1];
                plugin.config().update(c -> {
                    c.acquisition.forgingRitual.enabled = !c.acquisition.forgingRitual.enabled;
                    next[0] = c.acquisition.forgingRitual.enabled;
                });
                GuiSounds.toggle(ctx.player(), next[0]);
                refresh();
            }
            default -> {
            }
        }
    }

    private void editGrid(ClickContext ctx, int index) {
        if (ctx.right()) {
            setGridSlot(index, "EMPTY");
            GuiSounds.toggle(ctx.player(), false);
            return;
        }
        ItemStack cursor = ctx.event().getCursor();
        if (cursor == null || cursor.getType().isAir()) {
            if (ctx.shift()) {
                setGridSlot(index, "EMPTY");
                GuiSounds.toggle(ctx.player(), false);
            } else {
                ctx.player().sendActionBar(Text.parse(plugin.config().get().prefix + "<yellow>Put an item on your cursor to copy its material, or right-click to clear.</yellow>"));
                GuiSounds.click(ctx.player());
            }
            return;
        }
        setGridSlot(index, cursor.getType().name());
        GuiSounds.toggle(ctx.player(), true);
    }

    private void setGridSlot(int index, String materialName) {
        plugin.config().update(c -> {
            List<String> grid = new ArrayList<>(c.acquisition.customRecipeGrid);
            while (grid.size() < 9) grid.add("EMPTY");
            grid.set(index, materialName);
            c.acquisition.customRecipeGrid = grid;
        });
        plugin.recipeRitual().applyRecipeConfiguration();
        refresh();
    }

    @Override
    public boolean handleDrag(InventoryDragEvent event) {
        if (page() != 0) return false;
        ItemStack cursor = event.getOldCursor();
        if (cursor == null || cursor.getType().isAir()) return false;
        List<Integer> indices = new ArrayList<>();
        for (int rawSlot : event.getRawSlots()) {
            int index = gridIndexOf(rawSlot);
            if (index >= 0) indices.add(index);
        }
        if (indices.isEmpty()) return false;
        String materialName = cursor.getType().name();
        plugin.config().update(c -> {
            List<String> grid = new ArrayList<>(c.acquisition.customRecipeGrid);
            while (grid.size() < 9) grid.add("EMPTY");
            for (int index : indices) grid.set(index, materialName);
            c.acquisition.customRecipeGrid = grid;
        });
        plugin.recipeRitual().applyRecipeConfiguration();
        org.bukkit.Bukkit.getScheduler().runTask(plugin, this::refresh);
        return true;
    }

    private static int gridIndexOf(int slot) {
        for (int i = 0; i < GRID_SLOTS.length; i++) {
            if (GRID_SLOTS[i] == slot) return i;
        }
        return -1;
    }

    private static String pretty(Material material) {
        String[] parts = material.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (builder.length() > 0) builder.append(' ');
            builder.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
        }
        return builder.toString();
    }
}
