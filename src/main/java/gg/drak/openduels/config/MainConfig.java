package gg.drak.openduels.config;

import gg.drak.openduels.OpenDuels;
import gg.drak.thebase.storage.resources.flat.simple.SimpleConfiguration;
import java.util.List;

/**
 * {@code config.yml}. Every value is read through {@code getOrSetDefault}, so a key missing
 * from the file is written back with its default the first time it is read.
 *
 * <p>{@link #init()} runs from the superclass constructor, before this class's field
 * initializers, so the class keeps no instance fields of its own.
 */
public final class MainConfig extends SimpleConfiguration {
    public MainConfig(OpenDuels plugin) {
        super("config.yml", plugin, false);
    }

    @Override
    public void init() {
        storageType();
        tablePrefix();
        h2File();
        mysqlHost();
        mysqlPort();
        mysqlDatabase();
        mysqlUsername();
        mysqlPassword();
        mysqlProperties();
        poolSize();
        mongoUri();
        mongoDatabase();
        allowedCommands();
        endDelaySeconds();
        roundDelaySeconds();
        restoreBlocksPerTick();
        healthBelowName();
        instanceWorld();
        spareInstances();
        maxInstances();
        instanceGap();
        editWorld();
        editSlotWidth();
        defaultElo();
        kFactor();
        eloRangeStart();
        eloRangeGrowth();
        eloRangeMax();
        requestTimeoutSeconds();
        leaderboardRefreshSeconds();
        leaderboardSize();
        maxCustomKits();
        customKitSlots();
    }

    // ---- storage ------------------------------------------------------------------------

    /** {@code h2}, {@code mysql} or {@code mongodb}. */
    public String storageType() {
        return getOrSetDefault("storage.type", "h2");
    }

    public String tablePrefix() {
        return getOrSetDefault("storage.table-prefix", "od_");
    }

    public String h2File() {
        return getOrSetDefault("storage.h2.file", "openduels");
    }

    public String mysqlHost() {
        return getOrSetDefault("storage.mysql.host", "localhost");
    }

    public int mysqlPort() {
        return getOrSetDefault("storage.mysql.port", 3306);
    }

    public String mysqlDatabase() {
        return getOrSetDefault("storage.mysql.database", "openduels");
    }

    public String mysqlUsername() {
        return getOrSetDefault("storage.mysql.username", "root");
    }

    public String mysqlPassword() {
        return getOrSetDefault("storage.mysql.password", "");
    }

    public String mysqlProperties() {
        return getOrSetDefault("storage.mysql.properties", "useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=utf8");
    }

    public int poolSize() {
        return getOrSetDefault("storage.pool-size", 6);
    }

    public String mongoUri() {
        return getOrSetDefault("storage.mongodb.uri", "mongodb://localhost:27017");
    }

    public String mongoDatabase() {
        return getOrSetDefault("storage.mongodb.database", "openduels");
    }

    // ---- survival ---------------------------------------------------------------------

    /**
     * Commands players may use while fighting, spectating or editing a kit. Everything else
     * is blocked, so no other plugin's command (trades, auctions, homes, sell) can move duel
     * items into survival. Players with {@code openduels.admin.bypass-commands} skip this.
     */
    public List<String> allowedCommands() {
        return getOrSetDefault("survival.allowed-commands", List.of(
                "leave", "forfeit", "kiteditor", "editkit", "kitedit", "customkit", "customkits", "ck",
                "msg", "tell", "w", "r", "reply"));
    }

    // ---- matches ------------------------------------------------------------------------

    /** Seconds between a match ending and its players getting their survival state back. */
    public int endDelaySeconds() {
        return getOrSetDefault("match.end-delay-seconds", 3);
    }

    /** Seconds between one round ending and the arena resetting for the next. */
    public int roundDelaySeconds() {
        return getOrSetDefault("match.round-delay-seconds", 2);
    }

    /** Arena blocks compared (and restored where changed) per tick after a match. */
    public int restoreBlocksPerTick() {
        return getOrSetDefault("match.restore-blocks-per-tick", 40000);
    }

    /** Whether fighters' hearts show below their names to everyone in the match. */
    public boolean healthBelowName() {
        return getOrSetDefault("match.health-below-name", true);
    }

    // ---- arena instances ----------------------------------------------------------------

    /** The void world match copies of arenas are built in. Wiped of blocks on every start. */
    public String instanceWorld() {
        return getOrSetDefault("arenas.instance-world", "openduels_arenas");
    }

    /** Idle copies kept built for each enabled arena, so matches can start at once. */
    public int spareInstances() {
        return Math.max(0, getOrSetDefault("arenas.spare-instances", 1));
    }

    /** The most copies of all arenas that may exist at once. */
    public int maxInstances() {
        return Math.max(1, getOrSetDefault("arenas.max-instances", 64));
    }

    /** Empty blocks along X between two copies. */
    public int instanceGap() {
        return Math.max(16, getOrSetDefault("arenas.instance-gap", 128));
    }

    /**
     * The void world arenas are built in when they are created from nothing. Unlike the
     * instance world it is saved, so the arenas built there stay.
     */
    public String editWorld() {
        return getOrSetDefault("arenas.edit-world", "openduels_edit");
    }

    /** Blocks along X each new arena in the edit world is given to build in. */
    public int editSlotWidth() {
        return Math.max(64, getOrSetDefault("arenas.edit-slot-width", 1000));
    }

    // ---- ranked -------------------------------------------------------------------------

    public int defaultElo() {
        return getOrSetDefault("ranked.default-elo", 1000);
    }

    public int kFactor() {
        return getOrSetDefault("ranked.k-factor", 32);
    }

    /** The ELO gap two queued players may have when they first join the ranked queue. */
    public int eloRangeStart() {
        return getOrSetDefault("ranked.elo-range.start", 100);
    }

    /** How much the allowed ELO gap grows for every second a player waits. */
    public int eloRangeGrowth() {
        return getOrSetDefault("ranked.elo-range.growth-per-second", 10);
    }

    public int eloRangeMax() {
        return getOrSetDefault("ranked.elo-range.max", 1000);
    }

    // ---- duels, leaderboards, custom kits -----------------------------------------------

    public int requestTimeoutSeconds() {
        return getOrSetDefault("duels.request-timeout-seconds", 30);
    }

    public int leaderboardRefreshSeconds() {
        return getOrSetDefault("leaderboards.refresh-seconds", 60);
    }

    public int leaderboardSize() {
        return getOrSetDefault("leaderboards.size", 10);
    }

    /**
     * Custom kit slots every player can use. Players with {@code openduels.customkit.slots.<n>}
     * can use up to {@code n}, never more than {@link #customKitSlots()}.
     */
    public int maxCustomKits() {
        return getOrSetDefault("custom-kits.max-per-player", 3);
    }

    /** Custom kit slots shown in the menu, unlocked or not. */
    public int customKitSlots() {
        return getOrSetDefault("custom-kits.slots", 6);
    }
}
