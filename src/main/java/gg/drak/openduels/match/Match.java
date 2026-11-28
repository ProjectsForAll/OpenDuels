package gg.drak.openduels.match;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.config.Messages;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.PlayerReset;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.storage.PlayerStats;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffect;
import net.kyori.adventure.title.Title;

/**
 * A 1v1 duel in one arena: rounds, deaths and respawns, the result, and the stats it
 * produces. Players are indexed by side, 0 and 1, matching the arena's {@code spawn1} and
 * {@code spawn2}.
 *
 * <p>Subclasses add a mode's own win condition through the {@code on*} hooks. All methods
 * run on the main thread.
 */
@Getter
public class Match {
    protected static final Title.Times COUNTDOWN_TIMES = Title.Times.times(Duration.ZERO, Duration.ofMillis(1100), Duration.ZERO);
    protected static final Title.Times END_TIMES = Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(500));
    /** A hit this recent still earns the kill when the victim then falls or drowns. */
    private static final long KILL_CREDIT_MILLIS = 15_000L;

    protected final OpenDuels plugin;
    private final int id;
    private final Mode mode;
    private Rules rules;
    private final Arena arena;
    private final boolean ranked;
    private final UUID[] players = new UUID[2];
    private final String[] names = new String[2];
    private final int[] score = new int[2];
    private final int[] kills = new int[2];
    private final int[] deaths = new int[2];
    private final Set<UUID> spectators = new LinkedHashSet<>();
    /** Blocks placed during the current round. Bed and Bridge modes only allow breaking these. */
    private final Set<Location> placed = new HashSet<>();
    /** Players who died and are waiting to respawn or for the round to end. */
    private final Set<UUID> dead = new HashSet<>();
    private final Map<UUID, Integer> respawnIn = new HashMap<>();
    private final Map<UUID, UUID> lastHitter = new HashMap<>();
    private final Map<UUID, Long> lastHitAt = new HashMap<>();

    /**
     * Each side's loadout when it is not the mode's kit: copies of inventories taken when the
     * match started, for the current-inventory modes. Null for preset and custom kits.
     */
    private Kit[] kits;
    /** Per side, other plugins' items copied with {@link #kits}; null for preset and custom kits. */
    private List<Map<String, Object>> hookItems;

    private MatchState state = MatchState.STARTING;
    private int round;
    private int countdown;
    private int roundSeconds;
    private MyScheduledTask ticker;
    /** Hearts below fighters' names; null when {@code match.health-below-name} is off. */
    private HealthDisplay health;

    /**
     * Plays best of {@code rounds} instead of the mode's own round count. The mode's rules are
     * shared by every match of that mode, so this match takes its own copy. Call before {@link #start()}.
     */
    public void setRounds(int rounds) {
        Rules copy = new Rules(rules);
        copy.setRounds(rounds);
        rules = copy;
    }

    /**
     * Plays with {@code rules} instead of the mode's own; the match keeps a copy, so later
     * changes to {@code rules} never reach it. Call before {@link #start()}.
     */
    public void setRules(Rules rules) {
        this.rules = new Rules(rules);
    }

    public Match(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        this.plugin = plugin;
        this.id = id;
        this.mode = mode;
        this.rules = mode.getRules();
        this.arena = arena;
        this.ranked = ranked;
        this.players[0] = first.getUniqueId();
        this.players[1] = second.getUniqueId();
        this.names[0] = first.getName();
        this.names[1] = second.getName();
    }

    // ---- lookup -------------------------------------------------------------------------

    public Player player(int side) {
        return Bukkit.getPlayer(players[side]);
    }

    /** 0 or 1 for a fighter, -1 for anyone else. */
    public int sideOf(UUID uuid) {
        return uuid.equals(players[0]) ? 0 : uuid.equals(players[1]) ? 1 : -1;
    }

    public int sideOf(Player player) {
        return sideOf(player.getUniqueId());
    }

    public boolean isFighter(Player player) {
        return sideOf(player) >= 0;
    }

    public boolean isDead(Player player) {
        return dead.contains(player.getUniqueId());
    }

    public String opponentName(Player player) {
        int side = sideOf(player);
        return side < 0 ? "" : names[1 - side];
    }

    protected Messages messages() {
        return plugin.getMessages();
    }

    /** Every online fighter and spectator. */
    public List<Player> audience() {
        List<Player> out = new ArrayList<>();
        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                out.add(player);
            }
        }
        for (UUID uuid : spectators) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                out.add(player);
            }
        }
        return out;
    }

    protected void broadcast(String key, Object... placeholders) {
        for (Player player : audience()) {
            messages().send(player, key, placeholders);
        }
    }

    protected void sound(Sound sound, float pitch) {
        for (Player player : audience()) {
            player.playSound(player.getLocation(), sound, 1F, pitch);
        }
    }

    protected Object modeName() {
        return Text.raw(mode.getDisplayName());
    }

    // ---- lifecycle ----------------------------------------------------------------------

    void setKits(Kit first, Kit second) {
        this.kits = new Kit[]{first, second};
    }

    /** Other plugins' items (Curios' slots) a current-inventory duel copies with the kits. */
    void setHookItems(Map<String, Object> first, Map<String, Object> second) {
        this.hookItems = Arrays.asList(first, second);
    }

    /** The loadout {@code side} receives every round and on every respawn. */
    public Kit kitFor(int side) {
        return kits != null && kits[side] != null ? kits[side] : mode.kit();
    }

    /**
     * Sets both survival players aside and starts the first round. Returns false, having
     * changed nothing, when either player's survival state could not be saved.
     */
    public boolean start() {
        for (int side = 0; side < 2; side++) {
            if (!plugin.getStashes().stash(player(side))) {
                for (int other = 0; other < 2; other++) {
                    plugin.getStashes().restore(player(other));
                    messages().send(player(other), "general.error");
                }
                state = MatchState.FINISHED;
                return false;
            }
        }
        for (int side = 0; side < 2; side++) {
            Player player = player(side);
            Profile profile = plugin.getProfiles().get(player);
            profile.setState(ProfileState.MATCH);
            profile.setMatch(this);
            profile.setQueue(null);
            plugin.getHooks().suppress(player);
            if (ranked) {
                messages().send(player, "match.ranked-found", "player1", names[0], "player2", names[1],
                        "elo1", elo(0), "elo2", elo(1), "mode", modeName());
            } else {
                messages().send(player, "match.found", "player1", names[0], "player2", names[1],
                        "mode", modeName(), "arena", arena.displayName());
            }
        }
        if (plugin.getMainConfig().healthBelowName()) {
            health = new HealthDisplay(plugin, this);
            for (int side = 0; side < 2; side++) {
                health.show(player(side));
            }
        }
        ticker = Tasks.timer(this::second, 20L, 20L);
        beginRound();
        return true;
    }

    private int elo(int side) {
        Profile profile = plugin.getProfiles().get(players[side]);
        return profile == null ? plugin.getMainConfig().defaultElo() : profile.stats(mode.getId()).getElo();
    }

    /** Puts both fighters at their spawns with fresh kits and starts the countdown. */
    protected void beginRound() {
        if (state == MatchState.ENDING || state == MatchState.FINISHED) {
            return;
        }
        round++;
        state = MatchState.STARTING;
        placed.clear();
        dead.clear();
        respawnIn.clear();
        lastHitter.clear();
        lastHitAt.clear();
        roundSeconds = 0;
        onRoundSetup();
        for (int side = 0; side < 2; side++) {
            Player player = player(side);
            if (player != null && !prepare(player, side)) {
                plugin.logWarning("Could not move " + player.getName() + " into arena " + arena.getName() + "; ending match " + id + ".");
                broadcast("match.setup-failed");
                abort();
                return;
            }
        }
        if (rules.winsNeeded() > 1) {
            broadcast("match.round-start", "round", round, "score1", score[0], "score2", score[1]);
        }
        countdown = rules.getCountdownSeconds();
        if (countdown <= 0) {
            fight();
        } else {
            showCountdown();
        }
    }

    /**
     * Resets a fighter, puts them at their spawn and gives their kit. Returns false when the
     * spawn is missing or the teleport fails, leaving them where they stood without a kit.
     */
    protected boolean prepare(Player player, int side) {
        if (player.isDead()) {
            player.spigot().respawn();
        }
        PlayerReset.reset(player, GameMode.SURVIVAL);
        PlayerReset.setMaxHealth(player, rules.getMaxHealth());
        player.setHealth(rules.getMaxHealth());
        if (rules.getStartingSaturation() >= 0) {
            player.setSaturation(Math.min(20F, rules.getStartingSaturation()));
        }
        player.setMaximumNoDamageTicks(Math.max(0, rules.getHitDelay()) * 2);
        Location spawn = spawnFor(player, side);
        if (spawn == null || !player.teleport(spawn)) {
            return false;
        }
        Profile profile = plugin.getProfiles().get(player);
        Layout layout = !mode.isPreset() || profile == null ? null : profile.getLayouts().get(mode.getId());
        kitFor(side).apply(player, layout);
        if (hookItems != null) {
            plugin.getHooks().equip(player, hookItems.get(side));
        }
        return true;
    }

    /** Where a fighter spawns at the start of a round or on respawn. */
    protected Location spawnFor(Player player, int side) {
        return arena.spawn(side);
    }

    private void showCountdown() {
        for (Player player : audience()) {
            messages().title(player, "match.countdown-title", "match.countdown-subtitle", COUNTDOWN_TIMES, "seconds", countdown);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1F, 1F);
        }
    }

    protected void fight() {
        state = MatchState.FIGHTING;
        roundSeconds = 0;
        for (Player player : audience()) {
            messages().title(player, "match.fight-title", null, COUNTDOWN_TIMES);
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1F, 2F);
        }
        for (int side = 0; side < 2; side++) {
            Player player = player(side);
            if (player != null) {
                for (PotionEffect effect : rules.getStartEffects()) {
                    player.addPotionEffect(effect);
                }
            }
        }
        onFight();
    }

    /** Runs once a second for the whole match. */
    private void second() {
        switch (state) {
            case STARTING: {
                countdown--;
                if (countdown <= 0) {
                    fight();
                } else {
                    showCountdown();
                }
                break;
            }
            case FIGHTING: {
                roundSeconds++;
                tickRespawns();
                onSecond();
                int limit = rules.getTimeLimitSeconds();
                if (limit > 0 && roundSeconds >= limit) {
                    endMatch(-1, false);
                }
                break;
            }
            default:
                break;
        }
    }

    private void tickRespawns() {
        for (UUID uuid : new ArrayList<>(respawnIn.keySet())) {
            int left = respawnIn.get(uuid) - 1;
            Player player = Bukkit.getPlayer(uuid);
            if (player == null) {
                respawnIn.remove(uuid);
                continue;
            }
            if (left <= 0) {
                respawnIn.remove(uuid);
                respawn(player);
            } else {
                respawnIn.put(uuid, left);
                messages().title(player, null, "match.respawning", COUNTDOWN_TIMES, "seconds", left);
            }
        }
    }

    // ---- deaths -------------------------------------------------------------------------

    /** Records who last hit {@code victim}, for kill credit on falls and drownings. */
    public void recordHit(Player victim, Player attacker) {
        lastHitter.put(victim.getUniqueId(), attacker.getUniqueId());
        lastHitAt.put(victim.getUniqueId(), System.currentTimeMillis());
    }

    private Player creditedKiller(Player victim, Player killer) {
        if (killer != null && isFighter(killer) && !killer.equals(victim)) {
            return killer;
        }
        UUID last = lastHitter.get(victim.getUniqueId());
        Long at = lastHitAt.get(victim.getUniqueId());
        if (last != null && at != null && System.currentTimeMillis() - at <= KILL_CREDIT_MILLIS) {
            return Bukkit.getPlayer(last);
        }
        return null;
    }

    /**
     * A fighter died, either for real (the death event) or by the arena's rules (void,
     * water, own goal). A real death is followed by an instant respawn, after which
     * {@link #afterRespawn} applies the dead state.
     */
    public void handleDeath(Player victim, Player killer, boolean realDeath) {
        int side = sideOf(victim);
        if (side < 0 || dead.contains(victim.getUniqueId())) {
            return;
        }
        if (state != MatchState.FIGHTING) {
            if (!realDeath) {
                Location spawn = spawnFor(victim, side);
                if (spawn != null) {
                    victim.teleport(spawn);
                }
            }
            return;
        }
        Player credited = creditedKiller(victim, killer);
        deaths[side]++;
        if (credited != null) {
            kills[1 - side]++;
            broadcast("match.killed", "victim", victim.getName(), "killer", credited.getName());
        } else {
            broadcast("match.died", "victim", victim.getName());
        }
        lastHitter.remove(victim.getUniqueId());
        dead.add(victim.getUniqueId());
        if (!realDeath) {
            showDead(victim, true);
        }
        if (onDeath(victim, side)) {
            int delay = Math.max(0, rules.getRespawnSeconds());
            if (delay == 0) {
                if (realDeath) {
                    // Respawned once the death screen is skipped, in afterRespawn.
                    respawnIn.put(victim.getUniqueId(), 0);
                } else {
                    respawn(victim);
                }
            } else {
                respawnIn.put(victim.getUniqueId(), delay);
                messages().title(victim, null, "match.respawning", COUNTDOWN_TIMES, "seconds", delay);
            }
        } else {
            endRound(1 - side);
        }
    }

    /** Where a fighter who just died for real comes back. */
    public Location respawnLocation(Player player) {
        Location location = arena.spectatorPoint();
        return location != null ? location : player.getLocation();
    }

    /** Called the tick after a fighter's death screen is skipped. */
    public void afterRespawn(Player player) {
        if (!dead.contains(player.getUniqueId())) {
            return;
        }
        Integer pending = respawnIn.get(player.getUniqueId());
        if (pending != null && pending <= 0 && state == MatchState.FIGHTING) {
            respawnIn.remove(player.getUniqueId());
            respawn(player);
        } else {
            showDead(player, false);
        }
    }

    /** Spectator mode while dead, so the player can watch without being touched. */
    private void showDead(Player player, boolean moveToView) {
        player.setGameMode(GameMode.SPECTATOR);
        player.setAllowFlight(true);
        player.setFlying(true);
        player.setFireTicks(0);
        player.setFallDistance(0F);
        if (moveToView) {
            Location view = arena.spectatorPoint();
            if (view != null) {
                player.teleport(view);
            }
        }
    }

    protected void respawn(Player player) {
        int side = sideOf(player);
        if (side < 0 || state != MatchState.FIGHTING) {
            return;
        }
        dead.remove(player.getUniqueId());
        prepare(player, side);
        onRespawn(player, side);
    }

    // ---- results ------------------------------------------------------------------------

    /** Ends the current round in favour of {@code winner}, or the whole match once they have enough rounds. */
    protected void endRound(int winner) {
        if (state != MatchState.FIGHTING) {
            return;
        }
        score[winner]++;
        if (score[winner] >= rules.winsNeeded()) {
            endMatch(winner, false);
            return;
        }
        state = MatchState.ROUND_ENDING;
        announceRound(winner);
        sound(Sound.ENTITY_PLAYER_LEVELUP, 1F);
        long delay = Math.max(1, plugin.getMainConfig().roundDelaySeconds()) * 20L;
        Tasks.later(() -> {
            if (state == MatchState.ROUND_ENDING) {
                plugin.getArenas().reset(arena, this::beginRound);
            }
        }, delay);
    }

    protected void announceRound(int winner) {
        broadcast("match.round-won", "player", names[winner], "score1", score[0], "score2", score[1]);
    }

    /** The other fighter wins because {@code quitter} left. */
    public void forfeit(Player quitter) {
        int side = sideOf(quitter);
        if (side < 0 || state == MatchState.ENDING || state == MatchState.FINISHED) {
            return;
        }
        broadcast("match.forfeit", "player", quitter.getName());
        endMatch(1 - side, true);
    }

    /**
     * Decides the match: {@code winner} is a side, or -1 for a draw. Stats are written now;
     * players get their survival state back after {@code match.end-delay-seconds}.
     */
    public void endMatch(int winner, boolean forfeit) {
        if (state == MatchState.ENDING || state == MatchState.FINISHED) {
            return;
        }
        state = MatchState.ENDING;
        respawnIn.clear();
        if (winner < 0) {
            for (Player player : audience()) {
                messages().title(player, "match.draw-title", null, END_TIMES);
                messages().send(player, "match.draw");
            }
        } else {
            int loser = 1 - winner;
            for (Player player : audience()) {
                int side = sideOf(player);
                String title = side == winner ? "match.winner-title" : side == loser ? "match.loser-title" : "match.winner-title";
                messages().title(player, title, "match.end-subtitle", END_TIMES, "winner", names[winner]);
                messages().send(player, "match.end-chat", "winner", names[winner], "loser", names[loser]);
            }
            Player winnerPlayer = player(winner);
            if (winnerPlayer != null && !forfeit) {
                broadcast("match.health-left", "player", names[winner],
                        "health", String.format(java.util.Locale.ROOT, "%.1f", winnerPlayer.getHealth() / 2.0));
            }
            recordResult(winner);
            sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1F);
        }
        for (int side = 0; side < 2; side++) {
            Player player = player(side);
            if (player != null && !player.isDead()) {
                player.setInvulnerable(true);
            }
        }
        onEnd(winner);
        long delay = Math.max(1, plugin.getMainConfig().endDelaySeconds()) * 20L;
        Tasks.later(this::finish, delay);
    }

    private void recordResult(int winner) {
        int loser = 1 - winner;
        Profile winnerProfile = plugin.getProfiles().get(players[winner]);
        Profile loserProfile = plugin.getProfiles().get(players[loser]);
        String modeId = mode.getId();

        if (ranked && winnerProfile != null && loserProfile != null) {
            PlayerStats a = winnerProfile.stats(modeId);
            PlayerStats b = loserProfile.stats(modeId);
            int k = plugin.getMainConfig().kFactor();
            double expected = 1.0 / (1.0 + Math.pow(10, (b.getElo() - a.getElo()) / 400.0));
            int change = Math.max(1, (int) Math.round(k * (1.0 - expected)));
            int oldA = a.getElo();
            int oldB = b.getElo();
            a.setElo(oldA + change);
            b.setElo(Math.max(0, oldB - change));
            a.setRankedPlayed(a.getRankedPlayed() + 1);
            b.setRankedPlayed(b.getRankedPlayed() + 1);
            messages().send(player(winner), "match.elo-change", "old", oldA, "new", a.getElo(), "delta", Text.raw("<green>(+" + change + ")</green>"));
            messages().send(player(loser), "match.elo-change", "old", oldB, "new", b.getElo(), "delta", Text.raw("<red>(-" + (oldB - b.getElo()) + ")</red>"));
        }

        for (int side = 0; side < 2; side++) {
            Profile profile = side == winner ? winnerProfile : loserProfile;
            if (profile == null) {
                continue;
            }
            List<PlayerStats> rows = List.of(profile.stats(modeId), profile.stats(PlayerStats.GLOBAL));
            for (PlayerStats row : rows) {
                row.setName(names[side]);
                row.setKills(row.getKills() + kills[side]);
                row.setDeaths(row.getDeaths() + deaths[side]);
                if (side == winner) {
                    row.recordWin();
                } else {
                    row.recordLoss();
                }
            }
            plugin.getProfiles().saveStats(profile, rows);
        }
    }

    /** Gives every fighter and spectator their survival state back and frees the arena. Schedules nothing. */
    private void finish() {
        if (state == MatchState.FINISHED) {
            return;
        }
        state = MatchState.FINISHED;
        Tasks.cancel(ticker);
        if (health != null) {
            health.close();
        }
        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            Profile profile = player == null ? null : plugin.getProfiles().get(player);
            if (profile != null && profile.getMatch() == this) {
                plugin.getStashes().restore(player);
            }
        }
        for (UUID uuid : new ArrayList<>(spectators)) {
            Player player = Bukkit.getPlayer(uuid);
            Profile profile = player == null ? null : plugin.getProfiles().get(player);
            if (profile != null && profile.getMatch() == this) {
                plugin.getStashes().restore(player);
            }
        }
        spectators.clear();
        plugin.getMatches().remove(this);
        plugin.getArenas().release(arena);
    }

    /** Ends at once without a result, for plugin shutdown and admin force-ends. */
    public void abort() {
        if (state == MatchState.FINISHED) {
            return;
        }
        state = MatchState.ENDING;
        finish();
    }

    // ---- spectators ---------------------------------------------------------------------

    /** Returns false, leaving the player as they were, when their survival state could not be saved. */
    public boolean addSpectator(Player player) {
        if (!plugin.getStashes().stash(player)) {
            return false;
        }
        Profile profile = plugin.getProfiles().get(player);
        profile.setState(ProfileState.SPECTATING);
        profile.setMatch(this);
        spectators.add(player.getUniqueId());
        PlayerReset.reset(player, GameMode.SPECTATOR);
        if (health != null) {
            health.show(player);
        }
        Location view = arena.spectatorPoint();
        if (view != null) {
            player.teleport(view);
        }
        broadcast("spectate.joined", "player", player.getName());
        return true;
    }

    public void removeSpectator(Player player) {
        spectators.remove(player.getUniqueId());
        if (health != null) {
            health.hide(player);
        }
    }

    // ---- rules shared by every mode -----------------------------------------------------

    /** Whether a fighter may break this block, checked after the mode's break rule. */
    public boolean canBreak(Block block) {
        return rules.isBreakBlocks();
    }

    /** Whether a fighter may place a block here, checked after the arena and build-limit rules. */
    public boolean canPlace(Block block) {
        return true;
    }

    public void onPlace(Block block) {
        placed.add(block.getLocation());
    }

    public boolean wasPlaced(Block block) {
        return placed.contains(block.getLocation());
    }

    // ---- hooks --------------------------------------------------------------------------

    /** Before fighters are placed for a new round. */
    protected void onRoundSetup() {
    }

    /** When the countdown ends. */
    protected void onFight() {
    }

    /** Once a second while fighting. */
    protected void onSecond() {
    }

    /**
     * A fighter died. Return true to respawn them after {@code respawn-seconds}, false to
     * give the round to their opponent.
     */
    protected boolean onDeath(Player victim, int side) {
        return false;
    }

    protected void onRespawn(Player player, int side) {
    }

    /** A fighter took damage while fighting. Cancel or change the event as the mode needs. */
    public void onDamage(EntityDamageEvent event, Player victim, Player attacker) {
    }

    /** A fighter moved while fighting. */
    public void onMove(PlayerMoveEvent event, Player player) {
    }

    /** A fighter broke a block. Return true when the mode handled (or cancelled) it. */
    public boolean onBreak(BlockBreakEvent event, Player player) {
        return false;
    }

    protected void onEnd(int winner) {
    }
}
