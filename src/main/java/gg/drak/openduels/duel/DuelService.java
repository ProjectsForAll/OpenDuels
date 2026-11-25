package gg.drak.openduels.duel;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Pending {@code /duel} requests, keyed by the challenged player. */
public final class DuelService {
    /** Most rounds a duel request can ask for, the same cap as kit rules. */
    public static final int MAX_ROUNDS = 15;

    private final OpenDuels plugin;
    /** Target uuid to (sender uuid to request), newest last. */
    private final Map<UUID, Map<UUID, Request>> requests = new ConcurrentHashMap<>();
    private MyScheduledTask ticker;

    public DuelService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    public void start() {
        ticker = Tasks.timer(this::expire, 20L, 20L);
    }

    public void stop() {
        Tasks.cancel(ticker);
        requests.clear();
    }

    /** Whether a player can be pulled into a duel right now. */
    private boolean free(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        return profile != null && !player.isDead()
                && (profile.getState() == ProfileState.FREE || profile.getState() == ProfileState.QUEUED);
    }

    public void send(Player sender, Player target, Mode mode) {
        send(sender, target, mode, 0);
    }

    /** Sends a request for best of {@code rounds}; 0 plays the kit's own round count. */
    public void send(Player sender, Player target, Mode mode, int rounds) {
        if (rounds < 0 || rounds > MAX_ROUNDS) {
            plugin.getMessages().send(sender, "duel.bad-rounds", "max", MAX_ROUNDS);
            return;
        }
        if (sender.equals(target)) {
            plugin.getMessages().send(sender, "duel.self");
            return;
        }
        if (!free(sender)) {
            plugin.getMessages().send(sender, "general.must-be-free");
            return;
        }
        if (!free(target)) {
            plugin.getMessages().send(sender, "duel.target-busy", "player", target.getName());
            return;
        }
        Object modeName = Text.raw(mode.getDisplayName());
        if (!plugin.getArenas().hasArenaFor(mode)) {
            plugin.getMessages().send(sender, "duel.no-arena", "mode", modeName);
            return;
        }
        if (mode.getSource() == Mode.Source.SENDER && Kit.of(sender).isEmpty()) {
            plugin.getMessages().send(sender, "duel.empty-inventory");
            return;
        }
        Map<UUID, Request> pending = requests.computeIfAbsent(target.getUniqueId(), ignored -> new LinkedHashMap<>());
        Request existing = pending.get(sender.getUniqueId());
        if (existing != null && !existing.expired()) {
            plugin.getMessages().send(sender, "duel.already-sent", "player", target.getName());
            return;
        }
        long expires = System.currentTimeMillis() + plugin.getMainConfig().requestTimeoutSeconds() * 1000L;
        pending.remove(sender.getUniqueId());
        pending.put(sender.getUniqueId(), new Request(sender.getUniqueId(), sender.getName(), target.getUniqueId(), mode, rounds, expires));
        plugin.getMessages().send(sender, "duel.sent", "player", target.getName(), "mode", modeName);
        plugin.getMessages().send(target, "duel.received", "player", sender.getName(), "mode", modeName);
        if (rounds > 0) {
            plugin.getMessages().send(sender, "duel.rounds", "rounds", rounds);
            plugin.getMessages().send(target, "duel.rounds", "rounds", rounds);
        }
    }

    /** Names of everyone with a live request to {@code target}. */
    public List<String> senders(Player target) {
        List<String> out = new ArrayList<>();
        Map<UUID, Request> pending = requests.get(target.getUniqueId());
        if (pending != null) {
            for (Request request : pending.values()) {
                if (!request.expired()) {
                    out.add(request.senderName());
                }
            }
        }
        return out;
    }

    /** The request from {@code senderName}, or the newest one when it is null. */
    private Request find(Player target, String senderName) {
        Map<UUID, Request> pending = requests.get(target.getUniqueId());
        if (pending == null) {
            return null;
        }
        Request found = null;
        for (Request request : pending.values()) {
            if (request.expired()) {
                continue;
            }
            if (senderName == null || request.senderName().equalsIgnoreCase(senderName)) {
                found = request;
            }
        }
        return found;
    }

    public void accept(Player target, String senderName) {
        Request request = find(target, senderName);
        if (request == null) {
            if (senderName == null) {
                plugin.getMessages().send(target, "duel.no-requests");
            } else {
                plugin.getMessages().send(target, "duel.no-request", "player", senderName);
            }
            return;
        }
        Player sender = Bukkit.getPlayer(request.sender());
        remove(request);
        if (sender == null) {
            plugin.getMessages().send(target, "general.unknown-player", "player", request.senderName());
            return;
        }
        begin(request, sender, target, true);
    }

    /**
     * Starts an accepted duel. With no arena copy free yet and {@code wait} set, both players
     * are told one is being built and the duel starts once it is ready, if both are still free.
     */
    private void begin(Request request, Player sender, Player target, boolean wait) {
        if (!sender.isOnline() || !target.isOnline()) {
            Player online = sender.isOnline() ? sender : target.isOnline() ? target : null;
            if (online != null) {
                plugin.getMessages().send(online, "general.unknown-player", "player",
                        online == sender ? target.getName() : request.senderName());
            }
            return;
        }
        if (!free(target)) {
            plugin.getMessages().send(target, "general.must-be-free");
            return;
        }
        if (!free(sender)) {
            plugin.getMessages().send(target, "duel.target-busy", "player", sender.getName());
            return;
        }
        if (request.mode().getSource() == Mode.Source.SENDER && Kit.of(sender).isEmpty()) {
            plugin.getMessages().send(target, "duel.sender-empty-inventory", "player", sender.getName());
            plugin.getMessages().send(sender, "duel.empty-inventory");
            return;
        }
        // The challenger goes first, so their inventory is the one copied in CURRENT_INV_SAME.
        Match match = plugin.getMatches().start(request.mode(), sender, target, false, request.rounds());
        if (match != null) {
            return;
        }
        Object modeName = Text.raw(request.mode().getDisplayName());
        if (wait && plugin.getArenas().instances().await(request.mode(),
                () -> begin(request, sender, target, false),
                () -> {
                    plugin.getMessages().send(target, "duel.no-arena", "mode", modeName);
                    plugin.getMessages().send(sender, "duel.no-arena", "mode", modeName);
                })) {
            plugin.getMessages().send(target, "duel.building-arena", "mode", modeName);
            plugin.getMessages().send(sender, "duel.building-arena", "mode", modeName);
            return;
        }
        plugin.getMessages().send(target, "duel.no-arena", "mode", modeName);
        plugin.getMessages().send(sender, "duel.no-arena", "mode", modeName);
    }

    public void deny(Player target, String senderName) {
        Request request = find(target, senderName);
        if (request == null) {
            if (senderName == null) {
                plugin.getMessages().send(target, "duel.no-requests");
            } else {
                plugin.getMessages().send(target, "duel.no-request", "player", senderName);
            }
            return;
        }
        remove(request);
        plugin.getMessages().send(target, "duel.denied", "player", request.senderName());
        Player sender = Bukkit.getPlayer(request.sender());
        if (sender != null) {
            plugin.getMessages().send(sender, "duel.was-denied", "player", target.getName());
        }
    }

    private void remove(Request request) {
        Map<UUID, Request> pending = requests.get(request.target());
        if (pending != null) {
            pending.remove(request.sender());
        }
    }

    /** Drops every request to or from {@code player}. */
    public void clear(Player player) {
        UUID uuid = player.getUniqueId();
        requests.remove(uuid);
        for (Map<UUID, Request> pending : requests.values()) {
            pending.remove(uuid);
        }
    }

    private void expire() {
        for (Map<UUID, Request> pending : requests.values()) {
            Iterator<Request> iterator = pending.values().iterator();
            while (iterator.hasNext()) {
                Request request = iterator.next();
                if (request.expired()) {
                    iterator.remove();
                    Player sender = Bukkit.getPlayer(request.sender());
                    Player target = Bukkit.getPlayer(request.target());
                    if (sender != null) {
                        plugin.getMessages().send(sender, "duel.expired", "player", target == null ? "?" : target.getName());
                    }
                }
            }
        }
    }

    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    private static final class Request {
        private final UUID sender;
        private final String senderName;
        private final UUID target;
        private final Mode mode;
        /** Best of this many rounds, or 0 for the kit's own count. */
        private final int rounds;
        private final long expiresAt;

        boolean expired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }
}
