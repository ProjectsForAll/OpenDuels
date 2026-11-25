package gg.drak.openduels.match;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.util.Tasks;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

/**
 * Shows each fighter's hearts below their name to everyone watching one match.
 *
 * <p>The match has its own scoreboard, given to its fighters and spectators while they take
 * part and swapped back for whatever board they had before when they leave, so survival
 * players never see it. The objective is a dummy whose scores carry a fixed number format,
 * which lets half hearts show ({@code 7.5}); the health criterion only counts whole points.
 */
final class HealthDisplay {
    private static final long UPDATE_TICKS = 2L;

    private final OpenDuels plugin;
    private final Match match;
    private final Scoreboard board;
    private final Objective objective;
    /** The board each viewer had before joining this match's. */
    private final Map<UUID, Scoreboard> previous = new HashMap<>();
    /** The hearts text last sent per fighter, so unchanged values send no packet. */
    private final Map<UUID, String> shown = new HashMap<>();
    private final MyScheduledTask updater;

    HealthDisplay(OpenDuels plugin, Match match) {
        this.plugin = plugin;
        this.match = match;
        this.board = Bukkit.getScoreboardManager().getNewScoreboard();
        this.objective = board.registerNewObjective("od_hearts", Criteria.DUMMY, plugin.getMessages().get("match.below-name"));
        this.objective.setDisplaySlot(DisplaySlot.BELOW_NAME);
        this.updater = Tasks.timer(this::update, 1L, UPDATE_TICKS);
    }

    /** Gives {@code player} this match's board. Calling it again for the same player does nothing. */
    void show(Player player) {
        if (player == null || previous.containsKey(player.getUniqueId())) {
            return;
        }
        previous.put(player.getUniqueId(), player.getScoreboard());
        player.setScoreboard(board);
    }

    /** Puts back the board {@code player} had before {@link #show}. */
    void hide(Player player) {
        if (player == null) {
            return;
        }
        Scoreboard before = previous.remove(player.getUniqueId());
        if (before != null && player.getScoreboard() == board) {
            player.setScoreboard(before);
        }
    }

    /** Hands every online viewer their own board back and stops updating. */
    void close() {
        Tasks.cancel(updater);
        for (UUID uuid : previous.keySet().toArray(new UUID[0])) {
            hide(Bukkit.getPlayer(uuid));
        }
        previous.clear();
        objective.unregister();
    }

    private void update() {
        for (int side = 0; side < 2; side++) {
            Player player = match.player(side);
            if (player == null) {
                continue;
            }
            String text = hearts(player);
            if (text.equals(shown.get(player.getUniqueId()))) {
                continue;
            }
            shown.put(player.getUniqueId(), text);
            Score score = objective.getScore(player);
            score.setScore((int) Math.ceil(player.getHealth()));
            score.numberFormat(NumberFormat.fixed(plugin.getMessages().get("match.below-name-hearts", "hearts", text)));
        }
    }

    /** Health in hearts, rounded up to the nearest half heart: {@code 10}, {@code 7.5}. */
    private static String hearts(Player player) {
        double health = player.isDead() ? 0.0 : Math.max(0.0, player.getHealth() + player.getAbsorptionAmount());
        double halves = Math.ceil(health) / 2.0;
        return halves == Math.floor(halves)
                ? String.valueOf((long) halves)
                : String.format(Locale.ROOT, "%.1f", halves);
    }
}
