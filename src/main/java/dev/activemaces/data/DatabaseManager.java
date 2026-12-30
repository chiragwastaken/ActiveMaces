package dev.activemaces.data;

import dev.activemaces.ActiveMacesPlugin;
import dev.activemaces.config.MaceEnchant;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Native SQLite persistence (sqlite-jdbc is bundled in the plugin jar). All access is synchronized
 * on this manager so the GUI, listeners and async webhook/audit tasks can share one connection safely.
 */
public final class DatabaseManager {

    private final ActiveMacesPlugin plugin;
    private final File databaseFile;
    private Connection connection;

    public DatabaseManager(ActiveMacesPlugin plugin) {
        this.plugin = plugin;
        this.databaseFile = new File(plugin.getDataFolder(), "data.db");
    }

    public synchronized void initialize() {
        try {
            if (!plugin.getDataFolder().exists() && !plugin.getDataFolder().mkdirs()) {
                plugin.getLogger().warning("Could not create the plugin data folder.");
            }
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile.getAbsolutePath());
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode=WAL");
                statement.execute("PRAGMA synchronous=NORMAL");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS tracked_maces (
                            mace_uuid TEXT PRIMARY KEY,
                            serial_number INTEGER NOT NULL UNIQUE,
                            state TEXT NOT NULL,
                            enchant_claims TEXT NOT NULL DEFAULT '',
                            holder_uuid TEXT,
                            holder_name TEXT,
                            location_type TEXT NOT NULL DEFAULT 'OFFLINE',
                            last_world TEXT,
                            last_x REAL NOT NULL DEFAULT 0,
                            last_y REAL NOT NULL DEFAULT 0,
                            last_z REAL NOT NULL DEFAULT 0,
                            kills INTEGER NOT NULL DEFAULT 0,
                            kill_streak INTEGER NOT NULL DEFAULT 0,
                            max_smash_damage REAL NOT NULL DEFAULT 0,
                            forger_uuid TEXT,
                            forger_name TEXT,
                            created_at INTEGER NOT NULL,
                            last_seen_at INTEGER NOT NULL,
                            expiry_drop_pending INTEGER NOT NULL DEFAULT 0,
                            pending_strip INTEGER NOT NULL DEFAULT 0
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS audit_log (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            timestamp INTEGER NOT NULL,
                            event_type TEXT NOT NULL,
                            actor TEXT,
                            mace_uuid TEXT,
                            details TEXT
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS custom_presets (
                            name TEXT PRIMARY KEY,
                            yaml TEXT NOT NULL,
                            created_at INTEGER NOT NULL,
                            updated_at INTEGER NOT NULL
                        )
                        """);
                statement.execute("CREATE INDEX IF NOT EXISTS idx_tracked_state ON tracked_maces(state)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_tracked_holder ON tracked_maces(holder_uuid)");
                statement.execute("CREATE INDEX IF NOT EXISTS idx_audit_time ON audit_log(timestamp DESC)");
            }
            ensureColumn("tracked_maces", "expiry_drop_pending", "INTEGER NOT NULL DEFAULT 0");
            ensureColumn("tracked_maces", "pending_strip", "INTEGER NOT NULL DEFAULT 0");
        } catch (Exception exception) {
            plugin.getLogger().severe("SQLite initialization failed: " + exception.getMessage());
            throw new IllegalStateException("Unable to initialize ActiveMaces data.db", exception);
        }
    }

    private void ensureColumn(String table, String column, String definition) {
        boolean exists = false;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (result.next()) {
                if (column.equalsIgnoreCase(result.getString("name"))) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                statement.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not verify column " + table + "." + column + ": " + exception.getMessage());
        }
    }

    public File databaseFile() {
        return databaseFile;
    }

    public synchronized void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException exception) {
                plugin.getLogger().warning("Error closing data.db: " + exception.getMessage());
            }
            connection = null;
        }
    }

    public synchronized void saveMace(MaceRecord record) {
        String sql = """
                INSERT INTO tracked_maces (
                    mace_uuid, serial_number, state, enchant_claims, holder_uuid, holder_name, location_type,
                    last_world, last_x, last_y, last_z, kills, kill_streak, max_smash_damage,
                    forger_uuid, forger_name, created_at, last_seen_at, expiry_drop_pending, pending_strip
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(mace_uuid) DO UPDATE SET
                    serial_number = excluded.serial_number,
                    state = excluded.state,
                    enchant_claims = excluded.enchant_claims,
                    holder_uuid = excluded.holder_uuid,
                    holder_name = excluded.holder_name,
                    location_type = excluded.location_type,
                    last_world = excluded.last_world,
                    last_x = excluded.last_x,
                    last_y = excluded.last_y,
                    last_z = excluded.last_z,
                    kills = excluded.kills,
                    kill_streak = excluded.kill_streak,
                    max_smash_damage = excluded.max_smash_damage,
                    forger_uuid = excluded.forger_uuid,
                    forger_name = excluded.forger_name,
                    created_at = excluded.created_at,
                    last_seen_at = excluded.last_seen_at,
                    expiry_drop_pending = excluded.expiry_drop_pending,
                    pending_strip = excluded.pending_strip
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            statement.setString(index++, record.maceUuid);
            statement.setInt(index++, record.serialNumber);
            statement.setString(index++, record.state.name());
            statement.setString(index++, claimsToCsv(record.claims));
            statement.setString(index++, record.holderUuid);
            statement.setString(index++, record.holderName);
            statement.setString(index++, record.locationType.name());
            statement.setString(index++, record.lastWorld);
            statement.setDouble(index++, record.lastX);
            statement.setDouble(index++, record.lastY);
            statement.setDouble(index++, record.lastZ);
            statement.setInt(index++, record.kills);
            statement.setInt(index++, record.killStreak);
            statement.setDouble(index++, record.maxSmashDamage);
            statement.setString(index++, record.forgerUuid);
            statement.setString(index++, record.forgerName);
            statement.setLong(index++, record.createdAt);
            statement.setLong(index++, record.lastSeenAt);
            statement.setInt(index++, record.expiryDropPending ? 1 : 0);
            statement.setInt(index, record.pendingStrip ? 1 : 0);
            statement.executeUpdate();
        } catch (SQLException exception) {
            plugin.getLogger().severe("Failed to save mace #" + record.serialNumber + ": " + exception.getMessage());
        }
    }

    public synchronized MaceRecord findMace(String maceUuid) {
        if (maceUuid == null) return null;
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM tracked_maces WHERE mace_uuid = ?")) {
            statement.setString(1, maceUuid);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readMace(result) : null;
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to load mace " + maceUuid + ": " + exception.getMessage());
            return null;
        }
    }

    public synchronized MaceRecord findMaceBySerial(int serial) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM tracked_maces WHERE serial_number = ?")) {
            statement.setInt(1, serial);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? readMace(result) : null;
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to load mace #" + serial + ": " + exception.getMessage());
            return null;
        }
    }

    public synchronized List<MaceRecord> loadAllMaces() {
        List<MaceRecord> result = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet set = statement.executeQuery("SELECT * FROM tracked_maces ORDER BY serial_number ASC")) {
            while (set.next()) result.add(readMace(set));
        } catch (SQLException exception) {
            plugin.getLogger().severe("Failed to load tracked maces: " + exception.getMessage());
        }
        return result;
    }

    public synchronized int nextSerial() {
        try (Statement statement = connection.createStatement();
             ResultSet set = statement.executeQuery("SELECT COALESCE(MAX(serial_number), 0) + 1 AS next_serial FROM tracked_maces")) {
            return set.next() ? set.getInt("next_serial") : 1;
        } catch (SQLException exception) {
            plugin.getLogger().warning("Could not compute next serial: " + exception.getMessage());
            return 1;
        }
    }

    private MaceRecord readMace(ResultSet set) throws SQLException {
        MaceRecord record = new MaceRecord();
        record.maceUuid = set.getString("mace_uuid");
        record.serialNumber = set.getInt("serial_number");
        record.state = parseState(set.getString("state"));
        record.claims = csvToClaims(set.getString("enchant_claims"));
        record.holderUuid = set.getString("holder_uuid");
        record.holderName = set.getString("holder_name");
        record.locationType = parseLocation(set.getString("location_type"));
        record.lastWorld = set.getString("last_world");
        record.lastX = set.getDouble("last_x");
        record.lastY = set.getDouble("last_y");
        record.lastZ = set.getDouble("last_z");
        record.kills = set.getInt("kills");
        record.killStreak = set.getInt("kill_streak");
        record.maxSmashDamage = set.getDouble("max_smash_damage");
        record.forgerUuid = set.getString("forger_uuid");
        record.forgerName = set.getString("forger_name");
        record.createdAt = set.getLong("created_at");
        record.lastSeenAt = set.getLong("last_seen_at");
        record.expiryDropPending = set.getInt("expiry_drop_pending") != 0;
        record.pendingStrip = set.getInt("pending_strip") != 0;
        return record;
    }

    private static MaceState parseState(String raw) {
        try {
            return MaceState.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            return MaceState.REVOKED;
        }
    }

    private static LocationType parseLocation(String raw) {
        try {
            return LocationType.valueOf(raw.toUpperCase(Locale.ROOT));
        } catch (Exception exception) {
            return LocationType.OFFLINE;
        }
    }

    public static String claimsToCsv(Set<MaceEnchant> claims) {
        StringBuilder builder = new StringBuilder();
        for (MaceEnchant enchant : claims) {
            if (builder.length() > 0) builder.append(',');
            builder.append(enchant.key());
        }
        return builder.toString();
    }

    public static LinkedHashSet<MaceEnchant> csvToClaims(String csv) {
        LinkedHashSet<MaceEnchant> claims = new LinkedHashSet<>();
        if (csv == null || csv.isBlank()) return claims;
        for (String part : csv.split(",")) {
            MaceEnchant enchant = MaceEnchant.fromKey(part);
            if (enchant != null) claims.add(enchant);
        }
        return claims;
    }

    // ------------------------------------------------------------------
    // Audit log
    // ------------------------------------------------------------------

    public synchronized AuditEntry addAudit(String eventType, String actor, String maceUuid, String details) {
        long now = System.currentTimeMillis();
        String sql = "INSERT INTO audit_log(timestamp, event_type, actor, mace_uuid, details) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, now);
            statement.setString(2, eventType == null ? "UNKNOWN" : eventType);
            statement.setString(3, actor == null || actor.isBlank() ? "SYSTEM" : actor);
            statement.setString(4, maceUuid);
            statement.setString(5, details == null ? "" : details);
            statement.executeUpdate();
            long id = 0;
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) id = keys.getLong(1);
            }
            return new AuditEntry(id, now, eventType, actor, maceUuid, details);
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to write audit log: " + exception.getMessage());
            return new AuditEntry(0, now, eventType, actor, maceUuid, details);
        }
    }

    public synchronized List<AuditEntry> listAudit(int limit, int offset) {
        List<AuditEntry> entries = new ArrayList<>();
        String sql = "SELECT id, timestamp, event_type, actor, mace_uuid, details FROM audit_log ORDER BY timestamp DESC, id DESC LIMIT ? OFFSET ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, Math.max(1, limit));
            statement.setInt(2, Math.max(0, offset));
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    entries.add(new AuditEntry(
                            set.getLong("id"), set.getLong("timestamp"), set.getString("event_type"),
                            set.getString("actor"), set.getString("mace_uuid"), set.getString("details")
                    ));
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to read audit log: " + exception.getMessage());
        }
        return entries;
    }

    public synchronized List<AuditEntry> listAuditForMace(String maceUuid, int limit) {
        List<AuditEntry> entries = new ArrayList<>();
        if (maceUuid == null) return entries;
        String sql = "SELECT id, timestamp, event_type, actor, mace_uuid, details FROM audit_log WHERE mace_uuid = ? ORDER BY timestamp DESC, id DESC LIMIT ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, maceUuid);
            statement.setInt(2, Math.max(1, limit));
            try (ResultSet set = statement.executeQuery()) {
                while (set.next()) {
                    entries.add(new AuditEntry(
                            set.getLong("id"), set.getLong("timestamp"), set.getString("event_type"),
                            set.getString("actor"), set.getString("mace_uuid"), set.getString("details")
                    ));
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to read mace audit history: " + exception.getMessage());
        }
        return entries;
    }

    public synchronized int countAudit() {
        try (Statement statement = connection.createStatement();
             ResultSet set = statement.executeQuery("SELECT COUNT(*) FROM audit_log")) {
            return set.next() ? set.getInt(1) : 0;
        } catch (SQLException exception) {
            return 0;
        }
    }

    public synchronized long latestAuditTimestamp(String eventType) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT MAX(timestamp) FROM audit_log WHERE event_type = ?")) {
            statement.setString(1, eventType);
            try (ResultSet set = statement.executeQuery()) {
                return set.next() ? set.getLong(1) : 0L;
            }
        } catch (SQLException exception) {
            return 0L;
        }
    }

    // ------------------------------------------------------------------
    // Custom presets
    // ------------------------------------------------------------------

    public synchronized void savePreset(String name, String yaml) {
        long now = System.currentTimeMillis();
        String sql = """
                INSERT INTO custom_presets(name, yaml, created_at, updated_at) VALUES (?, ?, ?, ?)
                ON CONFLICT(name) DO UPDATE SET yaml = excluded.yaml, updated_at = excluded.updated_at
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, name);
            statement.setString(2, yaml);
            statement.setLong(3, now);
            statement.setLong(4, now);
            statement.executeUpdate();
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to save preset '" + name + "': " + exception.getMessage());
        }
    }

    public synchronized List<CustomPreset> listPresets() {
        List<CustomPreset> presets = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet set = statement.executeQuery("SELECT name, yaml, created_at, updated_at FROM custom_presets ORDER BY updated_at DESC")) {
            while (set.next()) {
                presets.add(new CustomPreset(set.getString("name"), set.getString("yaml"), set.getLong("created_at"), set.getLong("updated_at")));
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to list presets: " + exception.getMessage());
        }
        return presets;
    }

    public synchronized CustomPreset getPreset(String name) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT name, yaml, created_at, updated_at FROM custom_presets WHERE name = ?")) {
            statement.setString(1, name);
            try (ResultSet set = statement.executeQuery()) {
                if (set.next()) {
                    return new CustomPreset(set.getString("name"), set.getString("yaml"), set.getLong("created_at"), set.getLong("updated_at"));
                }
            }
        } catch (SQLException exception) {
            plugin.getLogger().warning("Failed to load preset: " + exception.getMessage());
        }
        return null;
    }

    public synchronized boolean deletePreset(String name) {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM custom_presets WHERE name = ?")) {
            statement.setString(1, name);
            return statement.executeUpdate() > 0;
        } catch (SQLException exception) {
            return false;
        }
    }

    /** Uses SQLite VACUUM INTO for a consistent hot backup without closing the live connection. */
    public synchronized File exportSnapshot(File destination) throws SQLException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new SQLException("Could not create backup directory " + parent.getAbsolutePath());
        }
        if (destination.exists() && !destination.delete()) {
            throw new SQLException("Could not replace existing backup " + destination.getAbsolutePath());
        }
        String escaped = destination.getAbsolutePath().replace("'", "''");
        try (Statement statement = connection.createStatement()) {
            statement.execute("VACUUM INTO '" + escaped + "'");
        }
        return destination;
    }
}
