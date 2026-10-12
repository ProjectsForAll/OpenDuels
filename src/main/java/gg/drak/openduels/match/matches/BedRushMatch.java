package gg.drak.openduels.match.matches;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;

/**
 * Bed Rush: five checkpoint beds in a line ({@code checkpoint1} to {@code checkpoint5}).
 * Side 0 starts owning the first, side 1 the last. Breaking a bed next to one you own
 * claims it; owning all five wins. Players always respawn, at their furthest checkpoint.
 */
public final class BedRushMatch extends Match {
    private static final int CHECKPOINTS = 5;
    /** Owner of each checkpoint: 0 for nobody, otherwise side + 1. */
    private final int[] owner = new int[CHECKPOINTS];

    public BedRushMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    @Override
    protected void onRoundSetup() {
        for (int i = 0; i < CHECKPOINTS; i++) {
            owner[i] = 0;
        }
        owner[0] = 1;
        owner[CHECKPOINTS - 1] = 2;
    }

    @Override
    protected boolean onDeath(Player victim, int side) {
        return true;
    }

    /** Side 0 spawns at its furthest checkpoint toward the enemy, side 1 likewise from the other end. */
    @Override
    protected Location spawnFor(Player player, int side) {
        int best = -1;
        if (side == 0) {
            for (int i = 0; i < CHECKPOINTS; i++) {
                if (owner[i] == 1) {
                    best = i;
                }
            }
        } else {
            for (int i = CHECKPOINTS - 1; i >= 0; i--) {
                if (owner[i] == 2) {
                    best = i;
                }
            }
        }
        boolean home = best < 0 || (side == 0 ? best == 0 : best == CHECKPOINTS - 1);
        if (home) {
            return getArena().spawn(side);
        }
        Location custom = getArena().point("checkpoint" + (best + 1) + "-spawn-" + (side + 1));
        if (custom != null) {
            return custom;
        }
        Location bed = getArena().point("checkpoint" + (best + 1));
        Location base = getArena().spawn(side);
        if (bed == null) {
            return base;
        }
        Location spawn = bed.clone().add(0, 1, 0);
        if (base != null) {
            spawn.setYaw(base.getYaw());
        }
        return spawn;
    }

    private int checkpointAt(Block block) {
        if (!Tag.BEDS.isTagged(block.getType())) {
            return -1;
        }
        for (int i = 0; i < CHECKPOINTS; i++) {
            if (BedFightMatch.near(getArena().point("checkpoint" + (i + 1)), block)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean onBreak(BlockBreakEvent event, Player player) {
        int index = checkpointAt(event.getBlock());
        if (index < 0) {
            return false;
        }
        // Claiming never breaks the bed: it stays as the checkpoint marker.
        event.setCancelled(true);
        int side = sideOf(player);
        int mine = side + 1;
        if (owner[index] == mine) {
            messages().send(player, "bedrush.own");
            return true;
        }
        boolean adjacent = (index > 0 && owner[index - 1] == mine) || (index < CHECKPOINTS - 1 && owner[index + 1] == mine);
        if (!adjacent) {
            messages().send(player, "bedrush.not-adjacent");
            return true;
        }
        owner[index] = mine;
        int shown = side == 0 ? index + 1 : CHECKPOINTS - index;
        broadcast("bedrush.claimed", "player", player.getName(), "checkpoint", shown);
        sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 1F);
        for (int value : owner) {
            if (value != mine) {
                return true;
            }
        }
        endRound(side);
        return true;
    }

    @Override
    public boolean canBreak(Block block) {
        return wasPlaced(block);
    }
}
