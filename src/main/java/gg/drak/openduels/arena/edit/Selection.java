package gg.drak.openduels.arena.edit;

import gg.drak.openduels.arena.Cuboid;
import lombok.Getter;
import org.bukkit.Location;
import org.bukkit.World;

/** Two wand corners, each a block location. A player keeps one selection, in or out of edit mode. */
@Getter
public final class Selection {
    private Location pos1;
    private Location pos2;

    /**
     * Sets a corner. A corner in another world than the other one clears that other corner,
     * so a selection never spans worlds; returns true when that happened.
     */
    public boolean set(boolean first, Location block) {
        Location corner = block.getBlock().getLocation();
        Location other = first ? pos2 : pos1;
        boolean cleared = other != null && !other.getWorld().equals(corner.getWorld());
        if (first) {
            pos1 = corner;
            if (cleared) {
                pos2 = null;
            }
        } else {
            pos2 = corner;
            if (cleared) {
                pos1 = null;
            }
        }
        return cleared;
    }

    /** Selects the corners of an existing box, so it can be adjusted with the wand. */
    public void select(World world, Cuboid region) {
        pos1 = new Location(world, region.minX(), region.minY(), region.minZ());
        pos2 = new Location(world, region.maxX(), region.maxY(), region.maxZ());
    }

    public boolean complete() {
        return pos1 != null && pos2 != null && pos1.getWorld() != null && pos1.getWorld().equals(pos2.getWorld());
    }

    /** The selected box, or null until both corners are set. */
    public Cuboid cuboid() {
        return complete() ? Cuboid.of(pos1, pos2) : null;
    }
}
