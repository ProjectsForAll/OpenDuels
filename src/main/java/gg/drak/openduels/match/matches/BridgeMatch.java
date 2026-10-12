package gg.drak.openduels.match.matches;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;

/**
 * The Bridge: each goal is a round. Jumping into the opponent's goal ({@code goal1} belongs
 * to side 0, {@code goal2} to side 1) scores; jumping into your own counts as a death.
 * Deaths respawn at home with a fresh kit, and only placed blocks can be broken.
 */
public final class BridgeMatch extends Match {
    private int lastScorer = -1;

    public BridgeMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    private Cuboid goal(int side) {
        return getArena().namedRegion(side == 0 ? "goal1" : "goal2");
    }

    @Override
    protected boolean onDeath(Player victim, int side) {
        return true;
    }

    @Override
    public void onMove(PlayerMoveEvent event, Player player) {
        Location to = event.getTo();
        int side = sideOf(player);
        Cuboid own = goal(side);
        Cuboid enemy = goal(1 - side);
        if (enemy != null && enemy.contains(to)) {
            lastScorer = side;
            endRound(side);
        } else if (own != null && own.contains(to)) {
            handleDeath(player, null, false);
        }
    }

    @Override
    protected void announceRound(int winner) {
        broadcast("bridge.scored", "player", getNames()[lastScorer >= 0 ? lastScorer : winner],
                "score1", getScore()[0], "score2", getScore()[1]);
    }

    @Override
    public boolean canBreak(Block block) {
        return wasPlaced(block);
    }

    @Override
    public boolean canPlace(Block block) {
        for (int side = 0; side < 2; side++) {
            Cuboid goal = goal(side);
            if (goal != null && goal.contains(block.getLocation())) {
                return false;
            }
        }
        return true;
    }
}
