package gg.drak.openduels.papi;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.storage.LeaderboardEntry;
import gg.drak.openduels.storage.PlayerStats;
import gg.drak.openduels.storage.StatType;
import gg.drak.openduels.util.Text;
import java.util.List;
import java.util.Locale;
import org.bukkit.OfflinePlayer;

/**
 * Resolves {@code %openduels_<params>%}. Kept free of PlaceholderAPI types so it loads even
 * without PlaceholderAPI; {@link DuelsExpansion} only forwards to it.
 *
 * <ul>
 *   <li>{@code state}, {@code in_match}, {@code in_queue}, {@code opponent}, {@code match_kit}, {@code match_arena}</li>
 *   <li>{@code queued}, {@code playing}, {@code queued_<kit>}, {@code queued_ranked_<kit>}, {@code playing_<kit>}</li>
 *   <li>{@code <stat>} and {@code <stat>_<kit>} for wins, losses, kills, deaths, elo, streak, best_streak,
 *       plus {@code kdr}, {@code wlr} and {@code games}</li>
 *   <li>{@code top_<kit|global|custom>_<stat>_<rank>_<name|value>}</li>
 * </ul>
 */
public final class Placeholders {
    private Placeholders() {
    }

    public static String resolve(OfflinePlayer player, String rawParams) {
        OpenDuels plugin = OpenDuels.getInstance();
        if (plugin == null || rawParams == null) {
            return null;
        }
        String params = rawParams.toLowerCase(Locale.ROOT);

        if (params.startsWith("top_")) {
            return top(plugin, params.substring(4));
        }
        switch (params) {
            case "queued": {
                return String.valueOf(plugin.getQueues().total());
            }
            case "playing": {
                return String.valueOf(plugin.getMatches().playing(null));
            }
            default:
                break;
        }
        if (params.startsWith("queued_ranked_")) {
            return String.valueOf(plugin.getQueues().count(params.substring("queued_ranked_".length()), true));
        }
        if (params.startsWith("queued_")) {
            return String.valueOf(plugin.getQueues().count(params.substring("queued_".length()), false));
        }
        if (params.startsWith("playing_")) {
            return String.valueOf(plugin.getMatches().playing(params.substring("playing_".length())));
        }

        Profile profile = player == null ? null : plugin.getProfiles().get(player.getUniqueId());
        if (profile == null) {
            return "";
        }
        Match match = profile.getMatch();
        switch (params) {
            case "state": {
                return profile.getState().name().toLowerCase(Locale.ROOT);
            }
            case "in_match": {
                return String.valueOf(match != null && match.sideOf(profile.getUuid()) >= 0);
            }
            case "in_queue": {
                return String.valueOf(profile.getQueue() != null);
            }
            case "opponent": {
                if (match == null || match.sideOf(profile.getUuid()) < 0) {
                    return "";
                }
                return match.getNames()[1 - match.sideOf(profile.getUuid())];
            }
            case "match_kit": {
                return match == null ? "" : Text.strip(match.getMode().getDisplayName());
            }
            case "match_arena": {
                return match == null ? "" : match.getArena().displayName();
            }
            default:
                break;
        }
        return stat(profile, params);
    }

    /** {@code <stat>} (overall) or {@code <stat>_<kit>}. */
    private static String stat(Profile profile, String params) {
        String[] derived = {"kdr", "wlr", "games"};
        for (String name : derived) {
            if (params.equals(name) || params.startsWith(name + "_")) {
                String mode = params.equals(name) ? PlayerStats.GLOBAL : params.substring(name.length() + 1);
                PlayerStats row = profile.getStats().get(mode);
                if (row == null) {
                    return "0";
                }
                switch (name) {
                    case "kdr":
                        return row.killDeathRatio();
                    case "wlr":
                        return row.winLossRatio();
                    default:
                        return String.valueOf(row.games());
                }
            }
        }
        StatType type = null;
        String mode = PlayerStats.GLOBAL;
        // best_streak is checked before streak so the longer name wins.
        for (StatType candidate : new StatType[]{StatType.BEST_STREAK, StatType.WINS, StatType.LOSSES, StatType.KILLS,
                StatType.DEATHS, StatType.ELO, StatType.STREAK}) {
            String column = candidate.getColumn();
            if (params.equals(column)) {
                type = candidate;
                break;
            }
            if (params.startsWith(column + "_")) {
                type = candidate;
                mode = params.substring(column.length() + 1);
                break;
            }
        }
        if (type == null) {
            return null;
        }
        PlayerStats row = profile.getStats().get(mode);
        if (row == null) {
            return type == StatType.ELO ? String.valueOf(OpenDuels.getInstance().getMainConfig().defaultElo()) : "0";
        }
        return String.valueOf(row.get(type));
    }

    /** {@code <kit>_<stat>_<rank>_<name|value>}. */
    private static String top(OpenDuels plugin, String rest) {
        int fieldAt = rest.lastIndexOf('_');
        if (fieldAt < 0) {
            return null;
        }
        String field = rest.substring(fieldAt + 1);
        String head = rest.substring(0, fieldAt);
        int rankAt = head.lastIndexOf('_');
        if (rankAt < 0) {
            return null;
        }
        int rank;
        try {
            rank = Integer.parseInt(head.substring(rankAt + 1));
        } catch (NumberFormatException exception) {
            return null;
        }
        String modeAndStat = head.substring(0, rankAt);
        StatType stat = null;
        String mode = null;
        for (StatType candidate : new StatType[]{StatType.BEST_STREAK, StatType.WINS, StatType.LOSSES, StatType.KILLS,
                StatType.DEATHS, StatType.ELO, StatType.STREAK}) {
            String suffix = "_" + candidate.getColumn();
            if (modeAndStat.endsWith(suffix)) {
                stat = candidate;
                mode = modeAndStat.substring(0, modeAndStat.length() - suffix.length());
                break;
            }
        }
        if (stat == null || mode.isEmpty() || rank < 1) {
            return null;
        }
        List<LeaderboardEntry> board = plugin.getData().leaderboard(mode, stat);
        if (rank > board.size()) {
            return field.equals("value") ? "0" : "---";
        }
        LeaderboardEntry entry = board.get(rank - 1);
        return field.equals("value") ? String.valueOf(entry.value()) : entry.name();
    }

}
