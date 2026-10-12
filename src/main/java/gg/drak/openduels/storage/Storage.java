package gg.drak.openduels.storage;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Layout;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A stats and player-data backend. Every method blocks, so callers run them on
 * {@link DataService}'s storage thread, never the main thread.
 */
public interface Storage {
    void init() throws Exception;

    void close();

    /** Every mode's stats for a player, keyed by mode id (including {@link PlayerStats#GLOBAL}). */
    Map<String, PlayerStats> loadStats(UUID uuid, int defaultElo) throws Exception;

    void saveStats(PlayerStats stats) throws Exception;

    void deleteStats(UUID uuid) throws Exception;

    /** The uuid last stored for a player name, ignoring case, or null. */
    UUID findUuid(String name) throws Exception;

    /** The best players in a mode by a stat. ELO only lists players with ranked games. */
    List<LeaderboardEntry> top(String mode, StatType stat, int limit) throws Exception;

    Map<String, Layout> loadLayouts(UUID uuid) throws Exception;

    void saveLayout(UUID uuid, String mode, Layout layout) throws Exception;

    void deleteLayout(UUID uuid, String mode) throws Exception;

    List<CustomKit> loadCustomKits(UUID uuid) throws Exception;

    void saveCustomKit(CustomKit kit) throws Exception;

    void deleteCustomKit(UUID uuid, int slot) throws Exception;
}
