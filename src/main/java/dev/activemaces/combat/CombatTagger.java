package dev.activemaces.combat;

import dev.activemaces.ActiveMacesPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight PvP combat tagger and "last PvP attacker" memory used by combat-log drops and
 * void-spite protection. CombatLogX is consulted as an optional additional source of truth.
 */
public final class CombatTagger {

    private record Attacker(UUID uuid, String name, long at) {
    }

    private final ActiveMacesPlugin plugin;
    private final Map<UUID, Attacker> lastAttackers = new ConcurrentHashMap<>();
    private final Map<UUID, Long> taggedUntil = new ConcurrentHashMap<>();

    public CombatTagger(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
    }

    public void recordPvp(Player attacker, Player victim, int seconds) {
        if (attacker == null || victim == null) return;
        long now = System.currentTimeMillis();
        long until = now + Math.max(1, seconds) * 1000L;
        lastAttackers.put(victim.getUniqueId(), new Attacker(attacker.getUniqueId(), attacker.getName(), now));
        taggedUntil.put(attacker.getUniqueId(), Math.max(taggedUntil.getOrDefault(attacker.getUniqueId(), 0L), until));
        taggedUntil.put(victim.getUniqueId(), Math.max(taggedUntil.getOrDefault(victim.getUniqueId(), 0L), until));
    }

    public void tagBoth(Player attacker, Player victim, int seconds) {
        recordPvp(attacker, victim, seconds);
    }

    public Player lastAttacker(Player victim, long withinSeconds) {
        if (victim == null) return null;
        Attacker info = lastAttackers.get(victim.getUniqueId());
        if (info == null) return null;
        if (System.currentTimeMillis() - info.at > withinSeconds * 1000L) return null;
        Player player = Bukkit.getPlayer(info.uuid);
        return player != null && player.isOnline() ? player : null;
    }

    public String lastAttackerName(Player victim, long withinSeconds) {
        if (victim == null) return null;
        Attacker info = lastAttackers.get(victim.getUniqueId());
        if (info == null) return null;
        if (System.currentTimeMillis() - info.at > withinSeconds * 1000L) return null;
        return info.name;
    }

    public boolean isTagged(Player player, int configuredSeconds) {
        if (player == null) return false;
        long own = taggedUntil.getOrDefault(player.getUniqueId(), 0L);
        if (own > System.currentTimeMillis()) return true;
        if (plugin.hooks() != null && plugin.hooks().isInCombatLogX(player)) return true;
        return false;
    }

    public long remainingMillis(Player player, int configuredSeconds) {
        if (player == null) return 0;
        long own = taggedUntil.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();
        return Math.max(0, own);
    }

    public void clear(UUID playerUuid) {
        if (playerUuid == null) return;
        taggedUntil.remove(playerUuid);
    }

    public void clearAll(Player player) {
        if (player == null) return;
        taggedUntil.remove(player.getUniqueId());
        lastAttackers.remove(player.getUniqueId());
    }
}
