package gg.drak.openduels.storage;

import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** One player's record in one mode, or across every mode when {@link #mode} is {@link #GLOBAL}. */
@Getter
@Setter
public final class PlayerStats {
    public static final String GLOBAL = "global";

    private final UUID uuid;
    private final String mode;
    private String name;
    private int wins;
    private int losses;
    private int kills;
    private int deaths;
    private int elo;
    private int streak;
    private int bestStreak;
    /** Ranked games played; the ELO leaderboard only lists players with at least one. */
    private int rankedPlayed;

    public PlayerStats(UUID uuid, String mode, String name, int elo) {
        this.uuid = uuid;
        this.mode = mode;
        this.name = name;
        this.elo = elo;
    }

    public int get(StatType type) {
        switch (type) {
            case WINS:
                return wins;
            case LOSSES:
                return losses;
            case KILLS:
                return kills;
            case DEATHS:
                return deaths;
            case ELO:
                return elo;
            case STREAK:
                return streak;
            case BEST_STREAK:
                return bestStreak;
            default:
                throw new IllegalArgumentException(String.valueOf(type));
        }
    }

    public void recordWin() {
        wins++;
        streak++;
        bestStreak = Math.max(bestStreak, streak);
    }

    public void recordLoss() {
        losses++;
        streak = 0;
    }

    public int games() {
        return wins + losses;
    }

    /** Win/loss ratio to two decimals; wins alone when there are no losses. */
    public String winLossRatio() {
        return losses == 0 ? String.valueOf(wins) : String.format(java.util.Locale.ROOT, "%.2f", wins / (double) losses);
    }

    public String killDeathRatio() {
        return deaths == 0 ? String.valueOf(kills) : String.format(java.util.Locale.ROOT, "%.2f", kills / (double) deaths);
    }
}
