package gg.drak.openduels.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.mode.Rules;
import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * H2 (an embedded file in the plugin folder) or MySQL/MariaDB, pooled by HikariCP. H2 runs
 * in MySQL compatibility mode so both share one dialect; upserts are an UPDATE followed by
 * an INSERT when nothing matched, which is safe because every write runs on one thread.
 */
public final class SqlStorage implements Storage {
    private final boolean mysql;
    private final MainConfig config;
    private final File dataFolder;
    private final String stats;
    private final String layouts;
    private final String customKits;
    private final String presets;
    private HikariDataSource pool;

    public SqlStorage(boolean mysql, MainConfig config, File dataFolder) {
        this.mysql = mysql;
        this.config = config;
        this.dataFolder = dataFolder;
        String prefix = config.tablePrefix().replaceAll("[^A-Za-z0-9_]", "");
        this.stats = prefix + "stats";
        this.layouts = prefix + "layouts";
        this.customKits = prefix + "custom_kits";
        this.presets = prefix + "setting_presets";
    }

    @Override
    public void init() throws SQLException {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("OpenDuels-" + (mysql ? "MySQL" : "H2"));
        // Drivers come from plugin.yml libraries, which DriverManager's service lookup does
        // not see, so the class is always named explicitly.
        if (mysql) {
            hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikari.setJdbcUrl("jdbc:mysql://" + config.mysqlHost() + ":" + config.mysqlPort() + "/"
                    + config.mysqlDatabase() + "?" + config.mysqlProperties());
            hikari.setUsername(config.mysqlUsername());
            hikari.setPassword(config.mysqlPassword());
            hikari.setMaximumPoolSize(Math.max(2, config.poolSize()));
        } else {
            File file = new File(dataFolder, config.h2File());
            hikari.setDriverClassName("org.h2.Driver");
            hikari.setJdbcUrl("jdbc:h2:file:" + file.getAbsolutePath() + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE");
            hikari.setUsername("sa");
            hikari.setPassword("");
            hikari.setMaximumPoolSize(2);
        }
        hikari.setConnectionTimeout(10_000);
        pool = new HikariDataSource(hikari);

        try (Connection connection = pool.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + stats + " ("
                    + "player_uuid VARCHAR(36) NOT NULL, "
                    + "mode_id VARCHAR(64) NOT NULL, "
                    + "player_name VARCHAR(16) NOT NULL, "
                    + "wins INT NOT NULL DEFAULT 0, "
                    + "losses INT NOT NULL DEFAULT 0, "
                    + "kills INT NOT NULL DEFAULT 0, "
                    + "deaths INT NOT NULL DEFAULT 0, "
                    + "elo INT NOT NULL DEFAULT 1000, "
                    + "streak INT NOT NULL DEFAULT 0, "
                    + "best_streak INT NOT NULL DEFAULT 0, "
                    + "ranked_played INT NOT NULL DEFAULT 0, "
                    + "PRIMARY KEY (player_uuid, mode_id))");
            statement.execute("CREATE TABLE IF NOT EXISTS " + layouts + " ("
                    + "player_uuid VARCHAR(36) NOT NULL, "
                    + "mode_id VARCHAR(64) NOT NULL, "
                    + "fingerprint VARCHAR(64) NOT NULL, "
                    + "layout_data VARCHAR(512) NOT NULL, "
                    + "PRIMARY KEY (player_uuid, mode_id))");
            statement.execute("CREATE TABLE IF NOT EXISTS " + customKits + " ("
                    + "player_uuid VARCHAR(36) NOT NULL, "
                    + "kit_slot INT NOT NULL, "
                    + "kit_name VARCHAR(64) NOT NULL, "
                    + "kit_data MEDIUMTEXT NOT NULL, "
                    + "kit_rules VARCHAR(1024) NOT NULL, "
                    + "kit_icon VARCHAR(64) NULL, "
                    + "kit_effects VARCHAR(2048) NULL, "
                    + "PRIMARY KEY (player_uuid, kit_slot))");
            addColumn(connection, customKits, "kit_icon", "VARCHAR(64) NULL");
            addColumn(connection, customKits, "kit_effects", "VARCHAR(2048) NULL");
            statement.execute("CREATE TABLE IF NOT EXISTS " + presets + " ("
                    + "player_uuid VARCHAR(36) NOT NULL, "
                    + "kit_key VARCHAR(64) NOT NULL, "
                    + "preset_slot INT NOT NULL, "
                    + "preset_rules VARCHAR(1024) NOT NULL, "
                    + "preset_effects VARCHAR(2048) NULL, "
                    + "PRIMARY KEY (player_uuid, kit_key, preset_slot))");
        }
    }

    /**
     * Adds a column that tables created by older versions lack. MySQL has no
     * {@code ADD COLUMN IF NOT EXISTS}, so the column is probed with a query first.
     */
    private static void addColumn(Connection connection, String table, String column, String type) throws SQLException {
        try (Statement probe = connection.createStatement()) {
            probe.executeQuery("SELECT " + column + " FROM " + table + " WHERE 1 = 0").close();
            return;
        } catch (SQLException missing) {
            // The column does not exist yet.
        }
        try (Statement alter = connection.createStatement()) {
            alter.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    @Override
    public void close() {
        if (pool != null) {
            pool.close();
        }
    }

    // ---- stats --------------------------------------------------------------------------

    @Override
    public Map<String, PlayerStats> loadStats(UUID uuid, int defaultElo) throws SQLException {
        Map<String, PlayerStats> out = new HashMap<>();
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT * FROM " + stats + " WHERE player_uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    PlayerStats row = new PlayerStats(uuid, rows.getString("mode_id"), rows.getString("player_name"), rows.getInt("elo"));
                    row.setWins(rows.getInt("wins"));
                    row.setLosses(rows.getInt("losses"));
                    row.setKills(rows.getInt("kills"));
                    row.setDeaths(rows.getInt("deaths"));
                    row.setStreak(rows.getInt("streak"));
                    row.setBestStreak(rows.getInt("best_streak"));
                    row.setRankedPlayed(rows.getInt("ranked_played"));
                    out.put(row.getMode(), row);
                }
            }
        }
        return out;
    }

    @Override
    public void saveStats(PlayerStats row) throws SQLException {
        try (Connection connection = pool.getConnection()) {
            int updated;
            try (PreparedStatement update = connection.prepareStatement("UPDATE " + stats
                    + " SET player_name = ?, wins = ?, losses = ?, kills = ?, deaths = ?, elo = ?, streak = ?, best_streak = ?, ranked_played = ?"
                    + " WHERE player_uuid = ? AND mode_id = ?")) {
                bindStats(update, row, 1);
                update.setString(10, row.getUuid().toString());
                update.setString(11, row.getMode());
                updated = update.executeUpdate();
            }
            if (updated == 0) {
                try (PreparedStatement insert = connection.prepareStatement("INSERT INTO " + stats
                        + " (player_name, wins, losses, kills, deaths, elo, streak, best_streak, ranked_played, player_uuid, mode_id)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    bindStats(insert, row, 1);
                    insert.setString(10, row.getUuid().toString());
                    insert.setString(11, row.getMode());
                    insert.executeUpdate();
                }
            }
        }
    }

    private static void bindStats(PreparedStatement statement, PlayerStats row, int start) throws SQLException {
        statement.setString(start, row.getName());
        statement.setInt(start + 1, row.getWins());
        statement.setInt(start + 2, row.getLosses());
        statement.setInt(start + 3, row.getKills());
        statement.setInt(start + 4, row.getDeaths());
        statement.setInt(start + 5, row.getElo());
        statement.setInt(start + 6, row.getStreak());
        statement.setInt(start + 7, row.getBestStreak());
        statement.setInt(start + 8, row.getRankedPlayed());
    }

    @Override
    public void deleteStats(UUID uuid) throws SQLException {
        execute("DELETE FROM " + stats + " WHERE player_uuid = ?", uuid.toString());
    }

    @Override
    public UUID findUuid(String name) throws SQLException {
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT player_uuid FROM " + stats + " WHERE LOWER(player_name) = LOWER(?) AND mode_id = ?")) {
            statement.setString(1, name);
            statement.setString(2, PlayerStats.GLOBAL);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? UUID.fromString(rows.getString(1)) : null;
            }
        }
    }

    @Override
    public List<LeaderboardEntry> top(String mode, StatType stat, int limit) throws SQLException {
        String filter = stat == StatType.ELO ? " AND ranked_played > 0" : " AND " + stat.getColumn() + " > 0";
        List<LeaderboardEntry> out = new ArrayList<>();
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT player_uuid, player_name, " + stat.getColumn() + " FROM " + stats
                             + " WHERE mode_id = ?" + filter
                             + " ORDER BY " + stat.getColumn() + " DESC, player_name ASC LIMIT ?")) {
            statement.setString(1, mode);
            statement.setInt(2, limit);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    out.add(new LeaderboardEntry(UUID.fromString(rows.getString(1)), rows.getString(2), rows.getInt(3)));
                }
            }
        }
        return out;
    }

    // ---- layouts ------------------------------------------------------------------------

    @Override
    public Map<String, Layout> loadLayouts(UUID uuid) throws SQLException {
        Map<String, Layout> out = new HashMap<>();
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT mode_id, fingerprint, layout_data FROM " + layouts + " WHERE player_uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    Layout layout = Layout.parse(rows.getString(3), rows.getString(2));
                    if (layout != null) {
                        out.put(rows.getString(1), layout);
                    }
                }
            }
        }
        return out;
    }

    @Override
    public void saveLayout(UUID uuid, String mode, Layout layout) throws SQLException {
        int updated = execute("UPDATE " + layouts + " SET fingerprint = ?, layout_data = ? WHERE player_uuid = ? AND mode_id = ?",
                layout.getFingerprint(), layout.serialize(), uuid.toString(), mode);
        if (updated == 0) {
            execute("INSERT INTO " + layouts + " (fingerprint, layout_data, player_uuid, mode_id) VALUES (?, ?, ?, ?)",
                    layout.getFingerprint(), layout.serialize(), uuid.toString(), mode);
        }
    }

    @Override
    public void deleteLayout(UUID uuid, String mode) throws SQLException {
        execute("DELETE FROM " + layouts + " WHERE player_uuid = ? AND mode_id = ?", uuid.toString(), mode);
    }

    // ---- custom kits --------------------------------------------------------------------

    @Override
    public List<CustomKit> loadCustomKits(UUID uuid) throws SQLException {
        List<CustomKit> out = new ArrayList<>();
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT kit_slot, kit_name, kit_data, kit_rules, kit_icon, kit_effects FROM " + customKits
                             + " WHERE player_uuid = ? ORDER BY kit_slot")) {
            statement.setString(1, uuid.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    Kit kit = Kit.fromBase64(rows.getString(3));
                    Rules rules = CustomKit.readRules(rows.getString(4), rows.getString(6));
                    out.add(new CustomKit(uuid, rows.getInt(1), rows.getString(2), kit, rules, CustomKit.readIcon(rows.getString(5))));
                }
            }
        }
        return out;
    }

    @Override
    public void saveCustomKit(CustomKit kit) throws SQLException {
        String data = kit.getKit().toBase64();
        String rules = kit.getRules().serialize();
        String icon = kit.getIcon() == null ? null : kit.getIcon().name();
        String effects = CustomKit.writeEffects(kit.getRules().getStartEffects());
        int updated = execute("UPDATE " + customKits + " SET kit_name = ?, kit_data = ?, kit_rules = ?, kit_icon = ?, kit_effects = ?"
                        + " WHERE player_uuid = ? AND kit_slot = ?",
                kit.getName(), data, rules, icon, effects, kit.getOwner().toString(), kit.getSlot());
        if (updated == 0) {
            execute("INSERT INTO " + customKits + " (kit_name, kit_data, kit_rules, kit_icon, kit_effects, player_uuid, kit_slot)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                    kit.getName(), data, rules, icon, effects, kit.getOwner().toString(), kit.getSlot());
        }
    }

    @Override
    public void deleteCustomKit(UUID uuid, int slot) throws SQLException {
        execute("DELETE FROM " + customKits + " WHERE player_uuid = ? AND kit_slot = ?", uuid.toString(), slot);
    }

    // ---- setting presets ----------------------------------------------------------------

    @Override
    public List<SettingsPreset> loadPresets(UUID uuid) throws SQLException {
        List<SettingsPreset> out = new ArrayList<>();
        try (Connection connection = pool.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT kit_key, preset_slot, preset_rules, preset_effects FROM " + presets + " WHERE player_uuid = ?")) {
            statement.setString(1, uuid.toString());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    int slot = rows.getInt(2);
                    if (SettingsPreset.validSlot(slot)) {
                        out.add(new SettingsPreset(uuid, rows.getString(1), slot, rows.getString(3), rows.getString(4)));
                    }
                }
            }
        }
        return out;
    }

    @Override
    public void savePreset(SettingsPreset preset) throws SQLException {
        int updated = execute("UPDATE " + presets + " SET preset_rules = ?, preset_effects = ?"
                        + " WHERE player_uuid = ? AND kit_key = ? AND preset_slot = ?",
                preset.getRules(), preset.getEffects(), preset.getOwner().toString(), preset.getKit(), preset.getSlot());
        if (updated == 0) {
            execute("INSERT INTO " + presets + " (preset_rules, preset_effects, player_uuid, kit_key, preset_slot)"
                            + " VALUES (?, ?, ?, ?, ?)",
                    preset.getRules(), preset.getEffects(), preset.getOwner().toString(), preset.getKit(), preset.getSlot());
        }
    }

    @Override
    public void deletePreset(UUID uuid, String kit, int slot) throws SQLException {
        execute("DELETE FROM " + presets + " WHERE player_uuid = ? AND kit_key = ? AND preset_slot = ?", uuid.toString(), kit, slot);
    }

    @Override
    public void deletePresets(UUID uuid, String kit) throws SQLException {
        execute("DELETE FROM " + presets + " WHERE player_uuid = ? AND kit_key = ?", uuid.toString(), kit);
    }

    private int execute(String sql, Object... params) throws SQLException {
        try (Connection connection = pool.getConnection(); PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                statement.setObject(i + 1, params[i]);
            }
            return statement.executeUpdate();
        }
    }
}
