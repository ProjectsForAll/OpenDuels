package gg.drak.openduels.arena;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.MatchType;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.ModeRegistry;
import gg.drak.openduels.util.Locations;
import java.util.ArrayList;
import java.util.EnumSet;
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
    /**
     * Arena types this arena hosts: a map type (every mode with that map type), a mode id or
     * alias (that one mode), or {@code custom}. See {@link ModeRegistry#arenaTypes()}.
     */
    private final Set<String> types = new LinkedHashSet<>();
    private boolean enabled;
    /** Players below this height die; defaults to the region floor. */
    private Integer voidY;
    /** Highest block players may place at; defaults to the region top. */
    private Integer buildLimit;

    // Runtime state, never saved.
    private transient ArenaSnapshot snapshot;
    /** The saved arena this one is a match copy of, or null for a saved arena. */
    private transient Arena template;
    /** {@link ArenaInstances#signature} of the template when this copy was built. */
    private transient String builtFrom;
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
        return hosts(mode) && missing(mode.getType()).isEmpty();
    }

    /**
     * Whether one of this arena's types names {@code mode}: its map type, its id, or one of
     * its command aliases. Requirements are not checked.
     */
    public boolean hosts(Mode mode) {
        String mapType = mode.getMapType();
        if (mapType.equals(Mode.CUSTOM_ID) && types.contains("flat")) {
            return true;
        }
        ModeRegistry registry = OpenDuels.getInstance().getModes();
        for (String type : types) {
            if (type.equals(mapType) || type.equals(mode.getId())) {
                return true;
            }
            Mode named = registry.get(type);
            if (named != null && named.getId().equals(mode.getId())) {
                return true;
            }
        }
        return false;
    }

    /** What still has to be set before the arena can host a match of {@code matchType}. */
    public List<String> missing(MatchType matchType) {
        List<String> missing = missingBasics();
        addRequirements(missing, matchType);
        return missing;
    }

    /**
     * What still has to be set before the arena can host every mode that the arena type
     * {@code type} covers.
     */
    public List<String> missing(String type) {
        List<String> missing = missingBasics();
        Set<MatchType> matchTypes = EnumSet.noneOf(MatchType.class);
        for (Mode mode : OpenDuels.getInstance().getModes().hostedBy(type)) {
            matchTypes.add(mode.getType());
        }
        for (MatchType matchType : matchTypes) {
            addRequirements(missing, matchType);
        }
        return missing;
    }

    /** What every match needs: the region, both spawns and the block snapshot. */
    public List<String> missingBasics() {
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
        return missing;
    }

    /** Adds the points and regions the match classes of {@code matchType} read from the arena. */
    private void addRequirements(List<String> missing, MatchType matchType) {
        switch (matchType) {
            case BED_FIGHT: {
                requirePoint(missing, "bed1");
                requirePoint(missing, "bed2");
                break;
            }
            case BED_RUSH: {
                for (int i = 1; i <= 5; i++) {
                    requirePoint(missing, "checkpoint" + i);
                }
                break;
            }
            case BRIDGE: {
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
    }

    private void requirePoint(List<String> missing, String key) {
        if (!points.containsKey(key)) {
            missing.add(key);
        }
    }

    /** The name players see: a copy shows its template's name. */
    public String displayName() {
        return template != null ? template.getName() : name;
    }

    /** Whether this is a match copy built in the instance world rather than a saved arena. */
    public boolean isInstance() {
        return template != null;
    }

    /** Ready to be picked for a match right now. */
    public boolean available() {
        return enabled && !inUse && !restoring && snapshot != null && world() != null;
    }
}
