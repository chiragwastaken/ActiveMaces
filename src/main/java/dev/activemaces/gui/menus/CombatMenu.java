package dev.activemaces.gui.menus;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.CooldownScope;
import dev.activemaces.gui.framework.AbstractDoubleChestMenu;
import dev.activemaces.gui.framework.GuiItem;
import dev.activemaces.gui.framework.GuiWidgets;
import dev.activemaces.gui.framework.ItemBuilder;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * Menu 6 — Combat, Damage, Fall & Cooldowns.
 */
public final class CombatMenu extends AbstractDoubleChestMenu {

    public CombatMenu(ActiveMacesPlugin plugin, Player viewer) {
        super(plugin, viewer, "<gradient:#ff6b6b:#c92a2a><bold>Combat</bold></gradient> <dark_gray>»</dark_gray> <white>Damage, Fall & Cooldowns</white>");
    }

    @Override
    protected String bannerTitle() {
        return "COMBAT, DAMAGE, FALL & COOLDOWNS";
    }

    @Override
    protected Material bannerMaterial() {
        return Material.DIAMOND_SWORD;
    }

    @Override
    protected Supplier<AbstractDoubleChestMenu> backSupplier() {
        return () -> new MainHubMenu(plugin, viewer);
    }

    @Override
    protected String resetSectionId() {
        return "combat";
    }

    @Override
    protected List<GuiItem> content() {
        ActiveMacesConfig cfg = plugin.config().get();
        ActiveMacesConfig.Combat c = cfg.combat;
        List<GuiItem> items = new ArrayList<>();

        items.add(GuiWidgets.toggle(this, "Disable PvP Mace Damage", Material.SHIELD, c.disablePvpDamage,
                List.of("<gray>Blocks Active Mace damage against players completely", "<gray>while keeping PvE mob-smashing intact."),
                value -> plugin.config().update(x -> x.combat.disablePvpDamage = value)));

        items.add(GuiWidgets.number(this, "Base Damage Multiplier", Material.NETHERITE_SWORD, c.baseDamageMultiplier,
                0.1, 1.0, 1.0, 0.0, 20.0, false, true, "x", "Unlimited", "No damage",
                List.of("<gray>Applied to every Active Mace hit before PvP/PvE multipliers."),
                value -> plugin.config().update(x -> x.combat.baseDamageMultiplier = value)));

        items.add(GuiWidgets.number(this, "PvP Damage Multiplier", Material.DIAMOND_SWORD, c.pvpDamageMultiplier,
                0.1, 1.0, 1.0, 0.0, 20.0, false, true, "x", "Unlimited", "No damage",
                List.of("<gray>Extra multiplier only when the victim is a player."),
                value -> plugin.config().update(x -> x.combat.pvpDamageMultiplier = value)));

        items.add(GuiWidgets.number(this, "PvE Damage Multiplier", Material.ZOMBIE_HEAD, c.pveDamageMultiplier,
                0.1, 1.0, 1.0, 0.0, 20.0, false, true, "x", "Unlimited", "No damage",
                List.of("<gray>Extra multiplier for mobs and all non-player victims."),
                value -> plugin.config().update(x -> x.combat.pveDamageMultiplier = value)));

        items.add(GuiWidgets.number(this, "Hard Max Damage Cap", Material.ANVIL, c.hardMaxDamageCap,
                1, 5, 20, 0, 1000, true, false, " HP", "Unlimited", "No cap",
                List.of("<gray>Hard HP ceiling per mace hit (20 HP = 10 hearts).", "<gray>-1 disables the cap."),
                value -> plugin.config().update(x -> x.combat.hardMaxDamageCap = value)));

        items.add(GuiWidgets.number(this, "Leave-Target Min Hearts", Material.GOLDEN_APPLE, c.leaveTargetMinHearts,
                0.5, 1.0, 1.0, 0.0, 50.0, false, true, " hearts", "Unlimited", "Off",
                List.of("<gray>Anti-one-shot / anti-D-tap safety floor.", "<gray>A single smash cannot drop a player below this many hearts", "<gray>if they were above it before the hit. 0 disables."),
                value -> plugin.config().update(x -> x.combat.leaveTargetMinHearts = value)));

        items.add(GuiWidgets.number(this, "Breach Armor Bypass Cap", Material.IRON_AXE, c.breachArmorBypassCapPercent,
                5, 25, 40, 0, 100, false, false, "%", "Unlimited", "Vanilla",
                List.of("<gray>Caps the effective armor bypass from Breach.", "<gray>Vanilla Breach is about 15% per level.", "<gray>100% leaves Breach uncapped."),
                value -> plugin.config().update(x -> x.combat.breachArmorBypassCapPercent = value)));

        items.add(GuiWidgets.toggle(this, "Prevent Totem Bypass Overflow", Material.TOTEM_OF_UNDYING, c.preventTotemBypassOverflow,
                List.of("<gray>When a lethal smash is about to pop a Totem,", "<gray>caps excess overflow damage to the configured limit."),
                value -> plugin.config().update(x -> x.combat.preventTotemBypassOverflow = value)));

        items.add(GuiWidgets.number(this, "Totem Overflow Damage Cap", Material.TOTEM_OF_UNDYING, c.totemOverflowCap,
                1, 5, 0, 0, 100, false, false, " HP", "Unlimited", "Exact lethal",
                List.of("<gray>Extra damage allowed above the victim's current HP", "<gray>when a Totem is about to activate. 0 = no overflow."),
                value -> plugin.config().update(x -> x.combat.totemOverflowCap = value)));

        items.add(GuiWidgets.number(this, "Min Fall Distance for Smash", Material.FEATHER, c.minFallDistanceForSmash,
                0.1, 1.0, 1.5, 0.0, 100.0, false, true, " blocks", "Unlimited", "Grounded hits",
                List.of("<gray>Minimum fall distance for a hit to count as a smash.", "<gray>Smash triggers cooldown, AoE, FX and fall-damage reduction."),
                value -> plugin.config().update(x -> x.combat.minFallDistanceForSmash = value)));

        items.add(GuiWidgets.number(this, "Max Fall Distance Counted", Material.ELYTRA, c.maxFallDistanceCounted,
                0.5, 5.0, 8.0, 0.0, 100.0, false, true, " blocks", "Unlimited", "No cap",
                List.of("<gray>Caps vertical fall scaling for smash damage.", "<gray>Fall bonus above this distance is removed from the hit."),
                value -> plugin.config().update(x -> x.combat.maxFallDistanceCounted = value)));

        items.add(GuiWidgets.number(this, "Fall Damage Reduction on Smash", Material.SLIME_BALL, c.fallDamageReductionOnSmashPercent,
                5, 25, 100, 0, 100, false, false, "%", "Unlimited", "Full fall damage",
                List.of("<gray>100% = full vanilla smash fall negation.", "<gray>50% = attacker takes half fall damage.", "<gray>0% = attacker takes full fall damage even on a smash."),
                value -> plugin.config().update(x -> x.combat.fallDamageReductionOnSmashPercent = value)));

        items.add(GuiWidgets.number(this, "AoE Knockback Multiplier", Material.PISTON, c.aoeKnockbackMultiplier,
                0.1, 1.0, 1.0, 0.0, 10.0, false, true, "x", "Unlimited", "Disabled",
                List.of("<gray>Scales the smash shockwave knockback", "<gray>pushing nearby living entities away. 0 disables AoE knockback."),
                value -> plugin.config().update(x -> x.combat.aoeKnockbackMultiplier = value)));

        items.add(GuiWidgets.number(this, "AoE Knockback Radius", Material.TARGET, c.aoeKnockbackRadius,
                0.5, 1.0, 5.0, 0.5, 50.0, false, true, " blocks", "Unlimited", "0.5",
                List.of("<gray>Radius of the smash shockwave around the victim."),
                value -> plugin.config().update(x -> x.combat.aoeKnockbackRadius = value)));

        items.add(GuiWidgets.toggle(this, "Shield Disable", Material.SHIELD, c.shieldDisableEnabled,
                List.of("<gray>Smashing a blocking player breaks their shield guard", "<gray>and applies a shield cooldown."),
                value -> plugin.config().update(x -> x.combat.shieldDisableEnabled = value)));

        items.add(GuiWidgets.number(this, "Shield Disable Seconds", Material.SHIELD, c.shieldDisableSeconds,
                0.5, 5.0, 5.0, 0.0, 60.0, false, true, "s", "Unlimited", "No cooldown",
                List.of("<gray>How long the victim's shield stays disabled after a smash."),
                value -> plugin.config().update(x -> x.combat.shieldDisableSeconds = value)));

        items.add(GuiWidgets.number(this, "Mace Cooldown Seconds", Material.CLOCK, c.maceCooldownSeconds,
                0.5, 5.0, 6.0, 0.0, 300.0, false, true, "s", "Unlimited", "Off",
                List.of("<gray>Uses native Player.setCooldown(Material.MACE, ticks).", "<gray>Persists across death, relogs and dimension changes."),
                value -> plugin.config().update(x -> x.combat.maceCooldownSeconds = value)));

        List<String> scopes = Arrays.stream(CooldownScope.values()).map(s -> s.label).toList();
        items.add(GuiWidgets.cycle(this, "Mace Cooldown Scope", Material.COMPARATOR, scopes, c.maceCooldownScope.ordinal(),
                List.of("<gray>" + c.maceCooldownScope.description),
                index -> plugin.config().update(x -> x.combat.maceCooldownScope = CooldownScope.values()[index])));

        items.add(GuiWidgets.toggle(this, "Mace Cooldown ActionBar Countdown", Material.CLOCK, c.maceCooldownActionbar,
                List.of("<gray>Shows remaining mace cooldown on the ActionBar."),
                value -> plugin.config().update(x -> x.combat.maceCooldownActionbar = value)));

        items.add(GuiWidgets.number(this, "Wind Charge Cooldown", Material.WIND_CHARGE, c.windChargeCooldownSeconds,
                0.5, 5.0, 3.0, 0.0, 60.0, false, true, "s", "Unlimited", "Off",
                List.of("<gray>Extra cooldown applied after launching a Wind Charge."),
                value -> plugin.config().update(x -> x.combat.windChargeCooldownSeconds = value)));

        items.add(GuiWidgets.toggle(this, "Wind Charge Cooldown Only With Mace", Material.WIND_CHARGE, c.windChargeCooldownOnlyWithMace,
                List.of("<gray>ON: wind charge cooldown only applies while", "<gray>the player carries an Active Mace."),
                value -> plugin.config().update(x -> x.combat.windChargeCooldownOnlyWithMace = value)));

        items.add(GuiWidgets.number(this, "Ender Pearl Cooldown Penalty", Material.ENDER_PEARL, c.enderPearlCooldownPenaltySeconds,
                0.5, 5.0, 5.0, 0.0, 60.0, false, true, "s", "Unlimited", "Off",
                List.of("<gray>Extra Ender Pearl cooldown while carrying an Active Mace."),
                value -> plugin.config().update(x -> x.combat.enderPearlCooldownPenaltySeconds = value)));

        List<String> worldLore = new ArrayList<>();
        worldLore.add("<gray>Worlds where Active Mace combat is completely disabled.");
        worldLore.add("<gray>Current list: <white>" + (c.disabledCombatWorlds.isEmpty() ? "none" : String.join(", ", c.disabledCombatWorlds)) + "</white>");
        worldLore.add("");
        worldLore.add("<yellow>Left-Click <dark_gray>»</dark_gray> <gray>Open Disabled Combat Worlds manager</gray>");
        items.add(GuiItem.of(ItemBuilder.of(Material.GRASS_BLOCK)
                .name("<gradient:#ff6b6b:#c92a2a><bold>Disabled Combat Worlds</bold></gradient> <dark_gray>(" + c.disabledCombatWorlds.size() + ")</dark_gray>")
                .lore(worldLore).glow(!c.disabledCombatWorlds.isEmpty()).build(),
                ctx -> plugin.guiManager().open(ctx.player(), new ListEditorMenu(plugin, ctx.player(),
                        ListEditorMenu.ListKind.DISABLED_COMBAT_WORLDS, () -> new CombatMenu(plugin, viewer)))));

        return items;
    }
}
