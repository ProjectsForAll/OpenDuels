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
 * Bed Fight: each side has a bed ({@code bed1}, {@code bed2}). While your bed stands you
 * respawn; once the opponent breaks it, your next death loses. Only placed blocks and the
 * enemy bed can be broken.
 */
public final class BedFightMatch extends Match {
    private final boolean[] bedAlive = {true, true};

    public BedFightMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    @Override
    protected void onRoundSetup() {
        bedAlive[0] = true;
        bedAlive[1] = true;
    }

    @Override
    protected boolean onDeath(Player victim, int side) {
        return bedAlive[side];
    }

    /** The side whose bed this block is part of, or -1. */
    private int bedOwner(Block block) {
        if (!Tag.BEDS.isTagged(block.getType())) {
            return -1;
        }
        for (int side = 0; side < 2; side++) {
            if (near(getArena().point(side == 0 ? "bed1" : "bed2"), block)) {
                return side;
            }
        }
        return -1;
    }

    /** Within one block of the point, which covers both halves of a bed placed on it. */
    static boolean near(Location point, Block block) {
        if (point == null || !point.getWorld().equals(block.getWorld())) {
            return false;
        }
        return Math.abs(point.getBlockX() - block.getX()) <= 1
                && Math.abs(point.getBlockY() - block.getY()) <= 1
                && Math.abs(point.getBlockZ() - block.getZ()) <= 1;
    }

    @Override
    public boolean onBreak(BlockBreakEvent event, Player player) {
        int owner = bedOwner(event.getBlock());
        if (owner < 0) {
            return false;
        }
        int side = sideOf(player);
        if (owner == side) {
            event.setCancelled(true);
            messages().send(player, "bed.own");
            return true;
        }
        event.setDropItems(false);
        if (bedAlive[owner]) {
            bedAlive[owner] = false;
            broadcast("bed.destroyed", "player", player.getName(), "owner", getNames()[owner]);
            sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 1F);
        }
        return true;
    }

    @Override
    public boolean canBreak(Block block) {
        return wasPlaced(block);
    }
}
