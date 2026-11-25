package gg.drak.openduels.duel;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.gui.DuelReviewMenu;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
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

/**
 * Pending {@code /duel} requests, keyed by the challenged player. Accepting opens
 * {@link DuelReviewMenu}, where the target reads the match settings before confirming.
 */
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

    /**
     * Sends a request played with {@code rules}, a copy of the mode's rules the sender may have
     * changed. When {@code target} already challenged {@code sender} to the same kit, nothing
     * new is sent: with the same settings that duel starts at once, otherwise {@code sender}
     * reviews the waiting request instead.
     */
    public void send(Player sender, Player target, Mode mode, Rules rules) {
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
        if (!plugin.getModes().available(mode)) {
            plugin.getMessages().send(sender, "duel.kit-disabled", "mode", modeName);
            return;
        }
        if (!plugin.getArenas().hasArenaFor(mode)) {
            plugin.getMessages().send(sender, "duel.no-arena", "mode", modeName);
            return;
        }
        if (mode.getSource() == Mode.Source.SENDER && Kit.of(sender).isEmpty()) {
            plugin.getMessages().send(sender, "duel.empty-inventory");
            return;
        }
        Request reverse = live(sender.getUniqueId(), target.getUniqueId());
        if (reverse != null && sameKit(reverse.mode(), mode)) {
            // In CURRENT_INV_SAME the waiting request copies the other player's inventory, so
            // it is never the duel this sender asked for even when every setting matches.
            if (reverse.rules().sameAs(rules) && mode.getSource() != Mode.Source.SENDER) {
                plugin.getMessages().send(sender, "duel.mutual", "player", target.getName(), "mode", modeName);
                plugin.getMessages().send(target, "duel.mutual", "player", sender.getName(), "mode", modeName);
                confirm(sender, reverse);
            } else {
                plugin.getMessages().send(sender, "duel.mutual-review", "player", target.getName(), "mode", modeName);
                new DuelReviewMenu(sender, reverse).open();
            }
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
        pending.put(sender.getUniqueId(), new Request(sender.getUniqueId(), sender.getName(), target.getUniqueId(),
                mode, new Rules(rules), expires));
        plugin.getMessages().send(sender, "duel.sent", "player", target.getName(), "mode", modeName);
        plugin.getMessages().send(target, "duel.received", "player", sender.getName(), "mode", modeName);
        if (rules.getRounds() != mode.getRules().getRounds()) {
            plugin.getMessages().send(sender, "duel.rounds", "rounds", rules.getRounds());
            plugin.getMessages().send(target, "duel.rounds", "rounds", rules.getRounds());
        }
        if (!rules.sameAs(mode.getRules())) {
            plugin.getMessages().send(target, "duel.settings-warning", "player", sender.getName());
        }
    }

    /**
     * Whether two requests are for the same kit. Custom kits never are: each request carries
     * its own sender's kit, so a custom kit challenge back is a different duel.
     */
    private static boolean sameKit(Mode a, Mode b) {
        return !a.isCustom() && !b.isCustom() && a.getId().equals(b.getId());
    }

    /** The live request {@code sender} sent {@code target}, or null. */
    private Request live(UUID target, UUID sender) {
        Map<UUID, Request> pending = requests.get(target);
        Request request = pending == null ? null : pending.get(sender);
        return request == null || request.expired() ? null : request;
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

    /** Opens the review menu for the request from {@code senderName}, or the newest one when it is null. */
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
        new DuelReviewMenu(target, request).open();
    }

    /** Whether {@code request} is still waiting for its target's answer. */
    public boolean pending(Request request) {
        return live(request.target(), request.sender()) == request;
    }

    /** Accepts {@code request} for {@code target}, its target, and starts the duel. */
    public void confirm(Player target, Request request) {
        if (!pending(request)) {
            plugin.getMessages().send(target, "duel.request-gone", "player", request.senderName());
            return;
        }
        Player sender = Bukkit.getPlayer(request.sender());
        remove(request);
        if (sender == null) {
            plugin.getMessages().send(target, "general.unknown-player", "player", request.senderName());
            return;
        }
        if (!plugin.getModes().available(request.mode())) {
            Object modeName = Text.raw(request.mode().getDisplayName());
            plugin.getMessages().send(target, "duel.kit-disabled", "mode", modeName);
            plugin.getMessages().send(sender, "duel.kit-disabled", "mode", modeName);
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
        Match match = plugin.getMatches().start(request.mode(), sender, target, false, 0, request.rules());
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
        deny(target, request);
    }

    /** Denies {@code request} for {@code target}, its target. */
    public void deny(Player target, Request request) {
        if (!pending(request)) {
            plugin.getMessages().send(target, "duel.request-gone", "player", request.senderName());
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
        resumeClosedReviews();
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

    /**
     * Called when {@code target} opens the review menu for {@code request}: its timer stops
     * until they leave that menu (and the settings view it opens) without answering.
     */
    public void reviewing(Player target, Request request, DuelReviewMenu menu) {
        if (target.getUniqueId().equals(request.target()) && pending(request)) {
            request.pause(menu);
        }
    }

    /** Restarts the timers of requests whose targets left the review menu without answering. */
    private void resumeClosedReviews() {
        for (Map<UUID, Request> pending : requests.values()) {
            for (Request request : pending.values()) {
                DuelReviewMenu menu = request.reviewMenu();
                if (menu == null) {
                    continue;
                }
                Player target = Bukkit.getPlayer(request.target());
                Object holder = target == null ? null : target.getOpenInventory().getTopInventory().getHolder(false);
                if (holder == null || !menu.shows(holder)) {
                    request.resume();
                }
            }
        }
    }

    @lombok.Getter
    @lombok.experimental.Accessors(fluent = true)
    public static final class Request {
        private final UUID sender;
        private final String senderName;
        private final UUID target;
        private final Mode mode;
        /** The sender's copy of the mode's rules, as the match will play them. */
        private final Rules rules;
        /** When the request runs out, while its timer runs. */
        @lombok.Getter(lombok.AccessLevel.NONE)
        private long expiresAt;
        /** Time left, kept while the target has the review menu open. */
        @lombok.Getter(lombok.AccessLevel.NONE)
        private long pausedLeft;
        /** The review menu holding the timer, or null while it runs. */
        private DuelReviewMenu reviewMenu;

        Request(UUID sender, String senderName, UUID target, Mode mode, Rules rules, long expiresAt) {
            this.sender = sender;
            this.senderName = senderName;
            this.target = target;
            this.mode = mode;
            this.rules = rules;
            this.expiresAt = expiresAt;
        }

        public synchronized boolean expired() {
            return reviewMenu == null && System.currentTimeMillis() > expiresAt;
        }

        synchronized void pause(DuelReviewMenu menu) {
            if (reviewMenu == null) {
                pausedLeft = Math.max(0L, expiresAt - System.currentTimeMillis());
            }
            reviewMenu = menu;
        }

        synchronized void resume() {
            if (reviewMenu != null) {
                reviewMenu = null;
                expiresAt = System.currentTimeMillis() + pausedLeft;
            }
        }

        synchronized DuelReviewMenu reviewMenu() {
            return reviewMenu;
        }
    }
}
