package gg.drak.openduels.arena;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.util.Locations;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * A fighting area: a region whose blocks are restored after each match, two spawns, and
 * the named points and regions special modes need (beds, checkpoints, goals).
 *
 * <p>Locations are kept as their stored strings and resolved on use, so arenas in a world
 * that loads after OpenDuels still work.
 */
@Getter
@Setter
public final class Arena {
    private final String name;
    private Cuboid region;
    private String pos1;
    private String pos2;
    private String spawn1;
    private String spawn2;
    private String spectator;
    /** Named points: {@code bed1}, {@code bed2}, {@code checkpoint1} to {@code checkpoint5}. */
    private final Map<String, String> points = new LinkedHashMap<>();
    /** Named regions: {@code goal1}, {@code goal2}. Each corner is stored until both are set. */
    private final Map<String, String[]> regionCorners = new LinkedHashMap<>();
    /** Map types this arena hosts; a mode uses arenas whose types include its map type. */
    private final Set<String> types = new LinkedHashSet<>();
    private boolean enabled;
    /** Players below this height die; defaults to the region floor. */
    private Integer voidY;
    /** Highest block players may place at; defaults to the region top. */
    private Integer buildLimit;

    // Runtime state, never saved.
    private transient ArenaSnapshot snapshot;
    private transient boolean inUse;
    private transient boolean restoring;

    public Arena(String name) {
        this.name = name;
        types.add("flat");
    }

    public World world() {
        return region == null ? null : Bukkit.getWorld(region.world());
    }

    public Location spawn(int side) {
        return Locations.read(side == 0 ? spawn1 : spawn2);
    }

    /** The spectator point, or above the middle of the two spawns. */
    public Location spectatorPoint() {
        Location set = Locations.read(spectator);
        if (set != null) {
            return set;
        }
        Location a = spawn(0);
        Location b = spawn(1);
        if (a == null || b == null) {
            return a != null ? a : b;
        }
        Location middle = a.clone().add(b).multiply(0.5);
        middle.setWorld(a.getWorld());
        return middle.add(0, 5, 0);
    }

    public Location point(String key) {
        return Locations.read(points.get(key));
    }

    public Cuboid namedRegion(String key) {
        String[] corners = regionCorners.get(key);
        if (corners == null || corners[0] == null || corners[1] == null) {
            return null;
        }
        Location a = Locations.read(corners[0]);
        Location b = Locations.read(corners[1]);
        return a == null || b == null ? null : Cuboid.of(a, b);
    }

    public int effectiveVoidY() {
        return voidY != null ? voidY : region == null ? -64 : region.minY();
    }

    public int effectiveBuildLimit() {
        return buildLimit != null ? buildLimit : region == null ? 320 : region.maxY();
    }

    /**
     * Whether this arena hosts {@code mode} and has everything that mode needs. Custom kit
     * duels use arenas typed {@code custom} or {@code flat}.
     */
    public boolean supports(Mode mode) {
        String type = mode.getMapType();
        boolean typed = types.contains(type) || (type.equals(Mode.CUSTOM_ID) && types.contains("flat"));
        return typed && missing(type).isEmpty();
    }

    /** What still has to be set before the arena can host {@code mapType}. */
    public List<String> missing(String mapType) {
        List<String> missing = new ArrayList<>();
        if (region == null) {
            missing.add("pos1/pos2");
        }
        if (spawn1 == null) {
            missing.add("spawn1");
        }
        if (spawn2 == null) {
            missing.add("spawn2");
        }
        if (snapshot == null) {
            missing.add("snapshot (/duels admin arena save)");
        }
        switch (mapType) {
            case "bedfight": {
                requirePoint(missing, "bed1");
                requirePoint(missing, "bed2");
                break;
            }
            case "bedrush": {
                for (int i = 1; i <= 5; i++) {
                    requirePoint(missing, "checkpoint" + i);
                }
                break;
            }
            case "bridge": {
                if (namedRegion("goal1") == null) {
                    missing.add("goal1 region");
                }
                if (namedRegion("goal2") == null) {
                    missing.add("goal2 region");
                }
                break;
            }
            default:
                break;
        }
        return missing;
    }

    private void requirePoint(List<String> missing, String key) {
        if (!points.containsKey(key)) {
            missing.add(key);
        }
    }

    /** Ready to be picked for a match right now. */
    public boolean available() {
        return enabled && !inUse && !restoring && snapshot != null && world() != null;
    }
}
