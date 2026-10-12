package gg.drak.openduels.storage;

import java.util.Locale;
import lombok.Getter;

/** A leaderboard-able stat, with its SQL column / document field. */
@Getter
public enum StatType {
    WINS("wins", "Wins"),
    LOSSES("losses", "Losses"),
    KILLS("kills", "Kills"),
    DEATHS("deaths", "Deaths"),
    ELO("elo", "ELO"),
    STREAK("streak", "Win Streak"),
    BEST_STREAK("best_streak", "Best Streak");

    private final String column;
    private final String display;

    StatType(String column, String display) {
        this.column = column;
        this.display = display;
    }

    /** Matches {@code wins}, {@code best_streak}, {@code best-streak} or {@code beststreak}. */
    public static StatType parse(String text) {
        if (text == null) {
            return null;
        }
        String key = text.toLowerCase(Locale.ROOT).replace("-", "_");
        for (StatType type : values()) {
            if (type.column.equals(key) || type.column.replace("_", "").equals(key)) {
                return type;
            }
        }
        return null;
    }
}
