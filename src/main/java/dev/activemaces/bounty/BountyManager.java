package dev.activemaces.bounty;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.ActiveMacesConfig;
import dev.activemaces.config.ConfigEnums.BountyType;
import dev.activemaces.config.NotificationEvent;
import dev.activemaces.data.MaceRecord;
import dev.activemaces.tracking.MaceTracker;
import dev.activemaces.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Kill-streak bounty rewards. Supports Vault economy payouts (when Vault + an economy provider
 * are installed) and zero-dependency item rewards that scale with the victim's mace kill streak.
 */
public final class BountyManager {

    private final ActiveMacesPlugin plugin;

    public BountyManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean payBounty(Player killer, Player victim, MaceRecord victimMace, int streak, ActiveMacesConfig cfg) {
        if (killer == null || victim == null || victimMace == null || !cfg.effects.bountyEnabled) return false;
        ActiveMacesConfig.Effects e = cfg.effects;
        String rewardText;
        if (e.bountyType == BountyType.VAULT_MONEY) {
            if (plugin.hooks() == null || !plugin.hooks().isVaultReady()) {
                killer.sendActionBar(Text.parse(cfg.prefix + "<red>Bounty is configured for Vault, but no Vault economy is available.</red>"));
                return false;
            }
            double amount = Math.max(0.0, e.bountyVaultBaseAmount + e.bountyVaultPerStreak * streak);
            if (amount <= 0) return false;
            if (!plugin.hooks().depositVault(killer, amount)) {
                killer.sendActionBar(Text.parse(cfg.prefix + "<red>Vault rejected the bounty deposit.</red>"));
                return false;
            }
            rewardText = plugin.hooks().formatVault(amount);
        } else {
            Material material = Material.matchMaterial(e.bountyItem == null ? "DIAMOND" : e.bountyItem.trim().toUpperCase(Locale.ROOT));
            if (material == null || material.isAir()) material = Material.DIAMOND;
            int amount = Math.max(1, Math.min(Math.max(1, e.bountyMaxItemAmount), e.bountyItemBaseAmount + e.bountyItemPerStreak * streak));
            MaceTracker.giveOrDrop(killer, new ItemStack(material, amount));
            rewardText = amount + "x " + material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        }
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("player", killer.getName());
        placeholders.put("victim", victim.getName());
        placeholders.put("reward", rewardText);
        placeholders.put("streak", Integer.toString(streak));
        placeholders.put("serial", Integer.toString(victimMace.serialNumber));
        placeholders.put("tier", victimMace.tier().label());
        placeholders.put("summary", killer.getName() + " claimed a " + rewardText + " bounty on " + victim.getName()
                + " (" + victimMace.tier().label() + " Mace #" + victimMace.serialNumber + ", streak " + streak + ").");
        plugin.database().addAudit("BOUNTY_CLAIMED", killer.getName(), victimMace.maceUuid,
                "Bounty " + rewardText + " paid by " + killer.getName() + " for killing " + victim.getName() + " (streak=" + streak + ")");
        plugin.notifications().dispatch(NotificationEvent.BOUNTY_CLAIMED, placeholders, victim.getLocation());
        return true;
    }
}
