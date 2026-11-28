package gg.drak.openduels.match;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.match.matches.BedFightMatch;
import gg.drak.openduels.match.matches.BedRushMatch;
import gg.drak.openduels.match.matches.BoxingMatch;
import gg.drak.openduels.match.matches.BridgeMatch;
import gg.drak.openduels.match.matches.SpleefMatch;
import gg.drak.openduels.match.matches.SumoMatch;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.entity.Player;

/** Every running match, and the entry point that pairs two players into one. */
public final class MatchService {
    private final OpenDuels plugin;
    private final List<Match> matches = new CopyOnWriteArrayList<>();
    private final AtomicInteger ids = new AtomicInteger();

    public MatchService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    /**
     * Starts {@code first} against {@code second} in a free arena for {@code mode}. For the
     * current-inventory modes, {@code first} is the player whose inventory both use.
     * Returns null, starting nothing, when every suitable arena is busy or a player's
     * survival state could not be saved.
     */
    public Match start(Mode mode, Player first, Player second, boolean ranked) {
        return start(mode, first, second, ranked, 0);
    }

    /** As {@link #start(Mode, Player, Player, boolean)}, played best of {@code rounds}; 0 keeps the mode's count. */
    public Match start(Mode mode, Player first, Player second, boolean ranked, int rounds) {
        return start(mode, first, second, ranked, rounds, null);
    }

    /**
     * As {@link #start(Mode, Player, Player, boolean, int)}, played with {@code rules} in place
     * of the mode's own when they are not null. Current-inventory modes keep block and item
     * rules off whatever {@code rules} says, since copied inventories never leave the players.
     */
    public Match start(Mode mode, Player first, Player second, boolean ranked, int rounds, Rules rules) {
        Arena arena = plugin.getArenas().reserve(mode);
        if (arena == null) {
            return null;
        }
        // Both players may be queued; pull them out first.
        for (Player player : List.of(first, second)) {
            plugin.getQueues().leave(player, false);
            plugin.getDuels().clear(player);
            player.closeInventory();
        }
        int id = ids.incrementAndGet();
        Match match;
        switch (mode.getType()) {
            case BOXING:
                match = new BoxingMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            case SUMO:
                match = new SumoMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            case SPLEEF:
                match = new SpleefMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            case BRIDGE:
                match = new BridgeMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            case BED_FIGHT:
                match = new BedFightMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            case BED_RUSH:
                match = new BedRushMatch(plugin, id, mode, arena, ranked, first, second);
                break;
            default:
                match = new Match(plugin, id, mode, arena, ranked, first, second);
                break;
        }
        if (rules != null) {
            Rules own = new Rules(rules);
            if (mode.usesInventories()) {
                own.setBreakBlocks(false);
                own.setPlaceBlocks(false);
                own.setDropItems(false);
            }
            match.setRules(own);
        }
        if (rounds > 0) {
            match.setRounds(rounds);
        }
        // Copies of the inventories as they are now, before the players are stashed and reset.
        if (mode.getSource() == Mode.Source.SENDER) {
            Kit kit = Kit.of(first);
            match.setKits(kit, kit);
            Map<String, Object> extras = plugin.getHooks().capture(first);
            match.setHookItems(extras, extras);
        } else if (mode.getSource() == Mode.Source.OWN) {
            match.setKits(Kit.of(first), Kit.of(second));
            match.setHookItems(plugin.getHooks().capture(first), plugin.getHooks().capture(second));
        }
        matches.add(match);
        if (!match.start()) {
            matches.remove(match);
            plugin.getArenas().release(arena);
            return null;
        }
        return match;
    }

    void remove(Match match) {
        matches.remove(match);
    }

    public List<Match> all() {
        return Collections.unmodifiableList(matches);
    }

    /** The match {@code player} is fighting in, or null. */
    public Match fighting(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        return profile != null && profile.getState() == ProfileState.MATCH ? profile.getMatch() : null;
    }

    /** The match {@code player} is fighting in or watching, or null. */
    public Match involved(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null) {
            return null;
        }
        return profile.getState() == ProfileState.MATCH || profile.getState() == ProfileState.SPECTATING ? profile.getMatch() : null;
    }

    /** Players currently fighting in {@code modeId}, or in every mode when null. */
    public int playing(String modeId) {
        int count = 0;
        for (Match match : matches) {
            if (match.getState() != MatchState.FINISHED && (modeId == null || match.getMode().getId().equals(modeId))) {
                count += 2;
            }
        }
        return count;
    }

    /** Ends every match without results. For plugin shutdown; the arena copies are dropped with their world. */
    public void stopAll() {
        for (Match match : new ArrayList<>(matches)) {
            try {
                match.abort();
            } catch (Throwable throwable) {
                plugin.logSevere("Could not stop match " + match.getId(), throwable);
            }
        }
        matches.clear();
    }
}
