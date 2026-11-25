package gg.drak.openduels.queue;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Unranked and ranked queues per mode. Once a second, unranked queues pair players in join
 * order; ranked queues pair the longest-waiting players whose ELO gap fits both of their
 * search ranges, which widen the longer they wait.
 */
public final class QueueService {
    private final OpenDuels plugin;
    private final Map<String, List<QueueEntry>> queues = new ConcurrentHashMap<>();
    private MyScheduledTask ticker;

    public QueueService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    public void start() {
        ticker = Tasks.timer(this::tick, 20L, 20L);
    }

    public void stop() {
        Tasks.cancel(ticker);
        queues.clear();
    }

    private static String key(Mode mode, boolean ranked) {
        return mode.getId() + (ranked ? ":ranked" : ":unranked");
    }

    private List<QueueEntry> queue(Mode mode, boolean ranked) {
        return queues.computeIfAbsent(key(mode, ranked), ignored -> new CopyOnWriteArrayList<>());
    }

    public int count(String modeId, boolean ranked) {
        List<QueueEntry> list = queues.get(modeId + (ranked ? ":ranked" : ":unranked"));
        return list == null ? 0 : list.size();
    }

    /** Players queued in every mode and both queue types. */
    public int total() {
        int total = 0;
        for (List<QueueEntry> list : queues.values()) {
            total += list.size();
        }
        return total;
    }

    public void join(Player player, Mode mode, boolean ranked) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null) {
            return;
        }
        if (profile.getState() == ProfileState.QUEUED) {
            leave(player, false);
        }
        if (!profile.isFree()) {
            plugin.getMessages().send(player, "general.must-be-free");
            return;
        }
        if (!mode.isPreset()) {
            return;
        }
        if (ranked && !mode.isRanked()) {
            plugin.getMessages().send(player, "queue.ranked-disabled", "mode", Text.raw(mode.getDisplayName()));
            return;
        }
        if (ranked && !profile.isLoaded()) {
            plugin.getMessages().send(player, "general.data-loading");
            return;
        }
        QueueEntry entry = new QueueEntry(player.getUniqueId(), mode, ranked, System.currentTimeMillis(),
                profile.stats(mode.getId()).getElo());
        queue(mode, ranked).add(entry);
        profile.setState(ProfileState.QUEUED);
        profile.setQueue(entry);
        plugin.getMessages().send(player, "queue.joined", "mode", Text.raw(mode.getDisplayName()), "ranked", label(ranked));
    }

    /** Takes the player out of their queue; with {@code announce}, also tells them. */
    public void leave(Player player, boolean announce) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null || profile.getQueue() == null) {
            return;
        }
        QueueEntry entry = profile.getQueue();
        queue(entry.mode(), entry.ranked()).remove(entry);
        profile.setQueue(null);
        if (profile.getState() == ProfileState.QUEUED) {
            profile.setState(ProfileState.FREE);
            if (announce) {
                plugin.getMessages().send(player, "queue.left");
            }
        }
    }

    /** Takes everyone queued for mode {@code modeId} out of both its queues and tells them. */
    public void removeMode(String modeId) {
        for (boolean ranked : new boolean[] {false, true}) {
            List<QueueEntry> list = queues.remove(modeId + (ranked ? ":ranked" : ":unranked"));
            if (list == null) {
                continue;
            }
            for (QueueEntry entry : list) {
                Player player = org.bukkit.Bukkit.getPlayer(entry.player());
                if (player != null) {
                    leave(player, false);
                    plugin.getMessages().send(player, "queue.kit-disabled", "mode", Text.raw(entry.mode().getDisplayName()));
                }
            }
        }
    }

    private Object label(boolean ranked) {
        return Text.raw(plugin.getMessages().raw(ranked ? "queue.label-ranked" : "queue.label-unranked"));
    }

    private void tick() {
        MainConfig config = plugin.getMainConfig();
        for (List<QueueEntry> list : queues.values()) {
            list.removeIf(entry -> Bukkit.getPlayer(entry.player()) == null);
            boolean noArena = false;
            List<QueueEntry> waiting = new ArrayList<>(list);
            while (waiting.size() >= 2 && !noArena) {
                QueueEntry[] pair = waiting.get(0).ranked() ? rankedPair(waiting, config) : new QueueEntry[]{waiting.get(0), waiting.get(1)};
                if (pair == null) {
                    break;
                }
                Player first = Bukkit.getPlayer(pair[0].player());
                Player second = Bukkit.getPlayer(pair[1].player());
                Match match = first == null || second == null ? null
                        : plugin.getMatches().start(pair[0].mode(), first, second, pair[0].ranked());
                if (match == null) {
                    noArena = true;
                    break;
                }
                waiting.remove(pair[0]);
                waiting.remove(pair[1]);
                list.remove(pair[0]);
                list.remove(pair[1]);
            }
            for (QueueEntry entry : list) {
                Player player = Bukkit.getPlayer(entry.player());
                if (player == null) {
                    continue;
                }
                Object mode = Text.raw(entry.mode().getDisplayName());
                if (noArena) {
                    plugin.getMessages().actionBar(player, "queue.no-arena", "mode", mode);
                } else if (entry.ranked()) {
                    int range = range(entry, config);
                    plugin.getMessages().actionBar(player, "queue.searching-range", "mode", mode, "ranked", label(true),
                            "time", clock(entry.waitedSeconds()), "min", Math.max(0, entry.elo() - range), "max", entry.elo() + range);
                } else {
                    plugin.getMessages().actionBar(player, "queue.searching", "mode", mode, "ranked", label(false),
                            "time", clock(entry.waitedSeconds()));
                }
            }
        }
    }

    private static int range(QueueEntry entry, MainConfig config) {
        long range = config.eloRangeStart() + (long) config.eloRangeGrowth() * entry.waitedSeconds();
        return (int) Math.min(config.eloRangeMax(), range);
    }

    /** The longest-waiting pair whose ELO gap fits within both players' ranges. */
    private static QueueEntry[] rankedPair(List<QueueEntry> waiting, MainConfig config) {
        for (int i = 0; i < waiting.size(); i++) {
            QueueEntry a = waiting.get(i);
            for (int j = i + 1; j < waiting.size(); j++) {
                QueueEntry b = waiting.get(j);
                int gap = Math.abs(a.elo() - b.elo());
                if (gap <= range(a, config) && gap <= range(b, config)) {
                    return new QueueEntry[]{a, b};
                }
            }
        }
        return null;
    }

    public static String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }
}
