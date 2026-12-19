package me.rexsystems.rexBattlePass.storage;

import me.rexsystems.rexBattlePass.challenge.ChallengePeriod;
import me.rexsystems.rexBattlePass.player.PassSnapshot;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Everything the plugin stores, in SQLite or MySQL/MariaDB. Every call blocks, so callers run them off the main
 * thread.
 * <p>
 * Two rules keep data safe on networks and with store plugins that run commands for offline players:
 * XP is always saved as an amount to add, never as a total to write over, and every claimed reward is its own row
 * with a unique key, so the same reward can never be handed out twice.
 */
public final class SqlStorage {

    private final DataSource source;
    private final Dialect dialect;
    private final String progress;
    private final String claims;
    private final String challenges;
    private final String stash;

    public SqlStorage(DataSource source, Dialect dialect, String tablePrefix) {
        this.source = source;
        this.dialect = dialect;
        String prefix = tablePrefix == null ? "bp_" : tablePrefix.replaceAll("[^A-Za-z0-9_]", "");
        this.progress = prefix + "progress";
        this.claims = prefix + "claims";
        this.challenges = prefix + "challenges";
        this.stash = prefix + "stash";
    }

    public Dialect dialect() {
        return dialect;
    }

    public void createTables() throws SQLException {
        boolean mysql = dialect == Dialect.MYSQL;
        String id = mysql ? "VARCHAR(36)" : "TEXT";
        String text = mysql ? "VARCHAR(64)" : "TEXT";
        String big = mysql ? "BIGINT" : "INTEGER";
        String small = mysql ? "INT" : "INTEGER";
        String tail = mysql ? " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4" : "";
        try (Connection connection = source.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + progress + " ("
                    + "uuid " + id + " NOT NULL, season " + text + " NOT NULL, name " + (mysql ? "VARCHAR(32)" : "TEXT") + ", "
                    + "xp " + big + " NOT NULL DEFAULT 0, premium " + small + " NOT NULL DEFAULT 0, "
                    + "bonus_claimed " + small + " NOT NULL DEFAULT 0, daily_xp " + big + " NOT NULL DEFAULT 0, "
                    + "daily_key " + (mysql ? "VARCHAR(16)" : "TEXT") + " NOT NULL DEFAULT '', rerolls " + small + " NOT NULL DEFAULT 0, "
                    + "reroll_key " + (mysql ? "VARCHAR(16)" : "TEXT") + " NOT NULL DEFAULT '', finalized " + small + " NOT NULL DEFAULT 0, "
                    + "updated " + big + " NOT NULL DEFAULT 0, PRIMARY KEY (uuid, season))" + tail);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + claims + " ("
                    + "uuid " + id + " NOT NULL, season " + text + " NOT NULL, tier " + small + " NOT NULL, "
                    + "track " + (mysql ? "VARCHAR(16)" : "TEXT") + " NOT NULL, claimed_at " + big + " NOT NULL, "
                    + "PRIMARY KEY (uuid, season, tier, track))" + tail);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + challenges + " ("
                    + "uuid " + id + " NOT NULL, season " + text + " NOT NULL, period " + (mysql ? "VARCHAR(16)" : "TEXT") + " NOT NULL, "
                    + "period_key " + text + " NOT NULL, challenge " + text + " NOT NULL, progress " + big + " NOT NULL DEFAULT 0, "
                    + "completed " + small + " NOT NULL DEFAULT 0, slot " + small + " NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY (uuid, season, period, challenge))" + tail);
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS " + stash + " ("
                    + (mysql ? "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY" : "id INTEGER PRIMARY KEY AUTOINCREMENT") + ", "
                    + "uuid " + id + " NOT NULL, item " + (mysql ? "LONGBLOB" : "BLOB") + " NOT NULL, created " + big + " NOT NULL)" + tail);
            index(statement, "idx_" + progress + "_top", progress, "season, xp");
            index(statement, "idx_" + stash + "_uuid", stash, "uuid");
        }
    }

    private void index(Statement statement, String name, String table, String columns) throws SQLException {
        if (dialect == Dialect.SQLITE) {
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS " + name + " ON " + table + " (" + columns + ")");
            return;
        }
        try {
            statement.executeUpdate("CREATE INDEX " + name + " ON " + table + " (" + columns + ")");
        } catch (SQLException exists) {
            // MySQL has no IF NOT EXISTS for indexes; a duplicate index error just means it is there.
        }
    }

    public StoredProgress loadProgress(UUID uuid, String season) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT name, xp, premium, bonus_claimed, daily_xp, "
                     + "daily_key, rerolls, reroll_key, finalized FROM " + progress + " WHERE uuid = ? AND season = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return StoredProgress.empty(season);
                }
                return new StoredProgress(season, rs.getString(1), rs.getLong(2), rs.getInt(3) != 0, rs.getInt(4),
                        rs.getLong(5), rs.getString(6), rs.getInt(7), rs.getString(8), rs.getInt(9) != 0);
            }
        }
    }

    public long loadXp(UUID uuid, String season) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT xp FROM " + progress + " WHERE uuid = ? AND season = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        }
    }

    public Set<String> loadClaims(UUID uuid, String season) throws SQLException {
        Set<String> out = new HashSet<>();
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT tier, track FROM " + claims + " WHERE uuid = ? AND season = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    out.add(rs.getInt(1) + ":" + rs.getString(2).toLowerCase(Locale.ROOT));
                }
            }
        }
        return out;
    }

    public Map<ChallengePeriod, PassSnapshot.ChallengeRows> loadChallenges(UUID uuid, String season) throws SQLException {
        Map<ChallengePeriod, String> keys = new EnumMap<>(ChallengePeriod.class);
        Map<ChallengePeriod, List<PassSnapshot.Row>> rows = new EnumMap<>(ChallengePeriod.class);
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT period, period_key, challenge, progress, "
                     + "completed FROM " + challenges + " WHERE uuid = ? AND season = ? ORDER BY slot")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ChallengePeriod period = ChallengePeriod.parse(rs.getString(1));
                    if (period == null) {
                        continue;
                    }
                    keys.putIfAbsent(period, rs.getString(2));
                    rows.computeIfAbsent(period, p -> new ArrayList<>())
                            .add(new PassSnapshot.Row(rs.getString(3), rs.getLong(4), rs.getInt(5) != 0));
                }
            }
        }
        Map<ChallengePeriod, PassSnapshot.ChallengeRows> out = new EnumMap<>(ChallengePeriod.class);
        for (Map.Entry<ChallengePeriod, List<PassSnapshot.Row>> entry : rows.entrySet()) {
            out.put(entry.getKey(), new PassSnapshot.ChallengeRows(keys.get(entry.getKey()), entry.getValue()));
        }
        return out;
    }

    /**
     * Writes a snapshot in one transaction. XP is added to what is stored.
     */
    public void save(PassSnapshot snapshot, long now) throws SQLException {
        try (Connection connection = source.getConnection()) {
            boolean auto = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertProgress(connection, snapshot, now);
                for (Map.Entry<ChallengePeriod, PassSnapshot.ChallengeRows> entry : snapshot.challenges().entrySet()) {
                    replaceChallenges(connection, snapshot.uuid(), snapshot.season(), entry.getKey(), entry.getValue());
                }
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            } finally {
                connection.setAutoCommit(auto);
            }
        }
    }

    private void upsertProgress(Connection connection, PassSnapshot s, long now) throws SQLException {
        boolean premium = s.premium() != null;
        String sql;
        if (dialect == Dialect.MYSQL) {
            sql = "INSERT INTO " + progress + " (uuid, season, name, xp, premium, bonus_claimed, daily_xp, daily_key, "
                    + "rerolls, reroll_key, updated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE "
                    + "name = VALUES(name), xp = GREATEST(0, xp + VALUES(xp)), "
                    + (premium ? "premium = VALUES(premium), " : "")
                    + "bonus_claimed = GREATEST(bonus_claimed, VALUES(bonus_claimed)), daily_xp = VALUES(daily_xp), "
                    + "daily_key = VALUES(daily_key), rerolls = VALUES(rerolls), reroll_key = VALUES(reroll_key), "
                    + "updated = VALUES(updated)";
        } else {
            sql = "INSERT INTO " + progress + " (uuid, season, name, xp, premium, bonus_claimed, daily_xp, daily_key, "
                    + "rerolls, reroll_key, updated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(uuid, season) DO UPDATE SET "
                    + "name = excluded.name, xp = MAX(0, " + progress + ".xp + excluded.xp), "
                    + (premium ? "premium = excluded.premium, " : "")
                    + "bonus_claimed = MAX(" + progress + ".bonus_claimed, excluded.bonus_claimed), daily_xp = excluded.daily_xp, "
                    + "daily_key = excluded.daily_key, rerolls = excluded.rerolls, reroll_key = excluded.reroll_key, "
                    + "updated = excluded.updated";
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, s.uuid().toString());
            statement.setString(2, s.season());
            statement.setString(3, s.name());
            statement.setLong(4, s.xpDelta());
            statement.setInt(5, Boolean.TRUE.equals(s.premium()) ? 1 : 0);
            statement.setInt(6, s.bonusClaimed());
            statement.setLong(7, s.dailyXp());
            statement.setString(8, s.dailyKey() == null ? "" : s.dailyKey());
            statement.setInt(9, s.rerolls());
            statement.setString(10, s.rerollKey() == null ? "" : s.rerollKey());
            statement.setLong(11, now);
            statement.executeUpdate();
        }
    }

    private void replaceChallenges(Connection connection, UUID uuid, String season, ChallengePeriod period,
                                   PassSnapshot.ChallengeRows rows) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM " + challenges + " WHERE uuid = ? AND season = ? AND period = ?")) {
            delete.setString(1, uuid.toString());
            delete.setString(2, season);
            delete.setString(3, period.key());
            delete.executeUpdate();
        }
        if (rows.rows().isEmpty()) {
            return;
        }
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO " + challenges
                + " (uuid, season, period, period_key, challenge, progress, completed, slot) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            int slot = 0;
            for (PassSnapshot.Row row : rows.rows()) {
                insert.setString(1, uuid.toString());
                insert.setString(2, season);
                insert.setString(3, period.key());
                insert.setString(4, rows.periodKey() == null ? "" : rows.periodKey());
                insert.setString(5, row.id());
                insert.setLong(6, row.progress());
                insert.setInt(7, row.completed() ? 1 : 0);
                insert.setInt(8, slot++);
                insert.addBatch();
            }
            insert.executeBatch();
        }
    }

    /**
     * Adds XP to a player who may not be online on this server, for store and console commands.
     */
    public void addXp(UUID uuid, String name, String season, long delta, long now) throws SQLException {
        save(new PassSnapshot(uuid, name, season, delta, null, 0, 0L, "", 0, "", Map.of()), now);
    }

    public void setPremium(UUID uuid, String name, String season, boolean premium, long now) throws SQLException {
        String sql = dialect == Dialect.MYSQL
                ? "INSERT INTO " + progress + " (uuid, season, name, premium, updated) VALUES (?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE premium = VALUES(premium), updated = VALUES(updated)"
                : "INSERT INTO " + progress + " (uuid, season, name, premium, updated) VALUES (?, ?, ?, ?, ?) "
                + "ON CONFLICT(uuid, season) DO UPDATE SET premium = excluded.premium, updated = excluded.updated";
        try (Connection connection = source.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            statement.setString(3, name);
            statement.setInt(4, premium ? 1 : 0);
            statement.setLong(5, now);
            statement.executeUpdate();
        }
    }

    /**
     * Records a claim. Returns false when the reward was already claimed, on this server or any other.
     */
    public boolean insertClaim(UUID uuid, String season, int tier, String track, long now) throws SQLException {
        String verb = dialect == Dialect.MYSQL ? "INSERT IGNORE INTO " : "INSERT OR IGNORE INTO ";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     verb + claims + " (uuid, season, tier, track, claimed_at) VALUES (?, ?, ?, ?, ?)")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            statement.setInt(3, tier);
            statement.setString(4, track.toLowerCase(Locale.ROOT));
            statement.setLong(5, now);
            return statement.executeUpdate() == 1;
        }
    }

    public void removeClaim(UUID uuid, String season, int tier, String track) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM " + claims + " WHERE uuid = ? AND season = ? AND tier = ? AND track = ?")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            statement.setInt(3, tier);
            statement.setString(4, track.toLowerCase(Locale.ROOT));
            statement.executeUpdate();
        }
    }

    public void resetPlayer(UUID uuid, String season) throws SQLException {
        try (Connection connection = source.getConnection()) {
            boolean auto = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                for (String table : List.of(progress, claims, challenges)) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM " + table + " WHERE uuid = ? AND season = ?")) {
                        statement.setString(1, uuid.toString());
                        statement.setString(2, season);
                        statement.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException failure) {
                connection.rollback();
                throw failure;
            } finally {
                connection.setAutoCommit(auto);
            }
        }
    }

    public List<TopEntry> top(String season, int limit) throws SQLException {
        List<TopEntry> out = new ArrayList<>();
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT uuid, name, xp FROM " + progress
                     + " WHERE season = ? AND xp > 0 ORDER BY xp DESC, updated ASC LIMIT ?")) {
            statement.setString(1, season);
            statement.setInt(2, Math.max(1, limit));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    try {
                        out.add(new TopEntry(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getLong(3)));
                    } catch (IllegalArgumentException ignored) {
                        // Skip broken rows rather than fail the whole board.
                    }
                }
            }
        }
        return out;
    }

    public int countPlayers(String season) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM " + progress + " WHERE season = ? AND xp > 0")) {
            statement.setString(1, season);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * @return progress in seasons other than {@code current} whose leftover rewards were not handed out yet.
     */
    public List<StoredProgress> unfinished(UUID uuid, String current) throws SQLException {
        List<StoredProgress> out = new ArrayList<>();
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT season, name, xp, premium, bonus_claimed "
                     + "FROM " + progress + " WHERE uuid = ? AND season <> ? AND finalized = 0")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, current == null ? "" : current);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    out.add(new StoredProgress(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getInt(4) != 0,
                            rs.getInt(5), 0L, "", 0, "", false));
                }
            }
        }
        return out;
    }

    /**
     * Marks an old season as handed out. Returns false when another server already did it.
     */
    public boolean finalizeSeason(UUID uuid, String season) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE " + progress + " SET finalized = 1 WHERE uuid = ? AND season = ? AND finalized = 0")) {
            statement.setString(1, uuid.toString());
            statement.setString(2, season);
            return statement.executeUpdate() == 1;
        }
    }

    public UUID findUuid(String name) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT uuid FROM " + progress
                     + " WHERE LOWER(name) = LOWER(?) ORDER BY updated DESC LIMIT 1")) {
            statement.setString(1, name);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    try {
                        return UUID.fromString(rs.getString(1));
                    } catch (IllegalArgumentException ignored) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    public void addStash(UUID uuid, List<byte[]> items, long now) throws SQLException {
        if (items.isEmpty()) {
            return;
        }
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO " + stash + " (uuid, item, created) VALUES (?, ?, ?)")) {
            for (byte[] item : items) {
                statement.setString(1, uuid.toString());
                statement.setBytes(2, item);
                statement.setLong(3, now);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public List<StashEntry> stash(UUID uuid, int limit) throws SQLException {
        List<StashEntry> out = new ArrayList<>();
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, item, created FROM " + stash + " WHERE uuid = ? ORDER BY id LIMIT ?")) {
            statement.setString(1, uuid.toString());
            statement.setInt(2, Math.max(1, limit));
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    out.add(new StashEntry(rs.getLong(1), rs.getBytes(2), rs.getLong(3)));
                }
            }
        }
        return out;
    }

    public int stashCount(UUID uuid) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM " + stash + " WHERE uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Takes an item out of the stash. Returns false when it was already taken, so it can't be taken twice.
     */
    public boolean takeStash(long id, UUID uuid) throws SQLException {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM " + stash + " WHERE id = ? AND uuid = ?")) {
            statement.setLong(1, id);
            statement.setString(2, uuid.toString());
            return statement.executeUpdate() == 1;
        }
    }
}
