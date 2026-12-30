package dev.activemaces.data;

import dev.activemaces.config.MaceEnchant;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Persistent record for one unique mace. Field names mirror the tracked_maces table.
 */
public final class MaceRecord {
    public String maceUuid;
    public int serialNumber;
    public MaceState state = MaceState.ACTIVE;
    public Set<MaceEnchant> claims = new LinkedHashSet<>();
    public String holderUuid;
    public String holderName;
    public LocationType locationType = LocationType.OFFLINE;
    public String lastWorld;
    public double lastX;
    public double lastY;
    public double lastZ;
    public int kills;
    public int killStreak;
    public double maxSmashDamage;
    public String forgerUuid;
    public String forgerName;
    public long createdAt;
    public long lastSeenAt;

    // Extension columns used for safe, lazy handling of offline players (never edits .dat files).
    public boolean expiryDropPending;
    public boolean pendingStrip;

    public MaceRecord() {
    }

    public static MaceRecord createNew(String forgerUuid, String forgerName) {
        MaceRecord record = new MaceRecord();
        record.maceUuid = UUID.randomUUID().toString();
        record.state = MaceState.ACTIVE;
        record.forgerUuid = forgerUuid;
        record.forgerName = forgerName == null ? "Unknown" : forgerName;
        record.createdAt = System.currentTimeMillis();
        record.lastSeenAt = record.createdAt;
        return record;
    }

    public UUID uuid() {
        try {
            return UUID.fromString(maceUuid);
        } catch (Exception exception) {
            return null;
        }
    }

    public String shortUuid() {
        if (maceUuid == null) return "????????";
        return maceUuid.length() <= 8 ? maceUuid : maceUuid.substring(0, 8);
    }

    public MaceTier tier() {
        return MaceTier.fromClaims(claims);
    }

    public boolean isActive() {
        return state == MaceState.ACTIVE;
    }

    public boolean hasClaim(MaceEnchant enchant) {
        return claims.contains(enchant);
    }

    public MaceRecord copy() {
        MaceRecord copy = new MaceRecord();
        copy.maceUuid = maceUuid;
        copy.serialNumber = serialNumber;
        copy.state = state;
        copy.claims = new LinkedHashSet<>(claims);
        copy.holderUuid = holderUuid;
        copy.holderName = holderName;
        copy.locationType = locationType;
        copy.lastWorld = lastWorld;
        copy.lastX = lastX;
        copy.lastY = lastY;
        copy.lastZ = lastZ;
        copy.kills = kills;
        copy.killStreak = killStreak;
        copy.maxSmashDamage = maxSmashDamage;
        copy.forgerUuid = forgerUuid;
        copy.forgerName = forgerName;
        copy.createdAt = createdAt;
        copy.lastSeenAt = lastSeenAt;
        copy.expiryDropPending = expiryDropPending;
        copy.pendingStrip = pendingStrip;
        return copy;
    }
}
