package gg.drak.openduels.arena.edit;

import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.util.Locations;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Location;

/**
 * One admin editing one arena. Every change is made to a working copy held here and only
 * written to the arena on save, so leaving without saving leaves the arena exactly as it was.
 *
 * <p>The arena is marked in use for the whole session, so the arena commands refuse to change
 * it. Matches never run in it: they use copies built from its saved snapshot.
 */
@Getter
public final class ArenaEditSession {
    /** Points every arena can have, in the order the point setter cycles through them. */
    public static final List<String> BASE_POINTS = List.of("spawn1", "spawn2", "spectator");
    public static final List<String> BED_POINTS = List.of("bed1", "bed2");
    public static final List<String> CHECKPOINTS = List.of("checkpoint1", "checkpoint2", "checkpoint3", "checkpoint4", "checkpoint5");
    public static final List<String> GOALS = List.of("goal1", "goal2");

    private final UUID player;
    private final Arena arena;

    private String pos1;
    private String pos2;
    private Cuboid region;
    private String spawn1;
    private String spawn2;
    private String spectator;
    private final Map<String, String> points = new LinkedHashMap<>();
    private final Map<String, String[]> regionCorners = new LinkedHashMap<>();
    private final Set<String> types = new LinkedHashSet<>();
    @Setter
    private boolean enabled;
    @Setter
    private Integer voidY;
    @Setter
    private Integer buildLimit;

    /** Changes not yet saved to the arena. */
    @Setter
    private boolean dirty;
    /** Clean build mode: the tools are put away. */
    @Setter
    private boolean clean;
    /** The point setter's current target. */
    @Setter
    private String pointTarget = "spawn1";
    /**
     * The arena was made by {@code /duels admin arena create} for this session. It is removed
     * again if the session ends before the arena is ever saved.
     */
    @Setter
    private boolean created;
    /**
     * The stretch of the edit world held for this session while its arena has nowhere of its
     * own yet; null when the arena already has a place. Until a region is set, the editor may
     * build anywhere in it.
     */
    @Setter
    private Cuboid slot;

    ArenaEditSession(UUID player, Arena arena) {
        this.player = player;
        this.arena = arena;
        pos1 = arena.getPos1();
        pos2 = arena.getPos2();
        region = arena.getRegion();
        spawn1 = arena.getSpawn1();
        spawn2 = arena.getSpawn2();
        spectator = arena.getSpectator();
        points.putAll(arena.getPoints());
        arena.getRegionCorners().forEach((key, corners) -> regionCorners.put(key, corners.clone()));
        types.addAll(arena.getTypes());
        enabled = arena.isEnabled();
        voidY = arena.getVoidY();
        buildLimit = arena.getBuildLimit();
    }

    /** Writes the working copy into {@code target}; its snapshot and runtime state are untouched. */
    public void applyTo(Arena target) {
        target.setPos1(pos1);
        target.setPos2(pos2);
        target.setRegion(region);
        target.setSpawn1(spawn1);
        target.setSpawn2(spawn2);
        target.setSpectator(spectator);
        target.getPoints().clear();
        target.getPoints().putAll(points);
        target.getRegionCorners().clear();
        regionCorners.forEach((key, corners) -> target.getRegionCorners().put(key, corners.clone()));
        target.getTypes().clear();
        target.getTypes().addAll(types);
        target.setEnabled(enabled);
        target.setVoidY(voidY);
        target.setBuildLimit(buildLimit);
    }

    // ---- region -------------------------------------------------------------------------

    /** Sets the arena region from two corners, stored as block locations like {@code /od arena set pos1}. */
    public void setRegion(Cuboid box, Location corner1, Location corner2) {
        pos1 = Locations.write(corner1.getBlock().getLocation());
        pos2 = Locations.write(corner2.getBlock().getLocation());
        region = box;
        dirty = true;
    }

    public Cuboid namedRegion(String key) {
        String[] corners = regionCorners.get(key);
        if (corners == null || corners[0] == null || corners[1] == null) {
            return null;
        }
        Location a = Locations.read(corners[0]);
        Location b = Locations.read(corners[1]);
        return a == null || b == null || !a.getWorld().equals(b.getWorld()) ? null : Cuboid.of(a, b);
    }

    public void setNamedRegion(String key, Location corner1, Location corner2) {
        regionCorners.put(key, new String[]{
                Locations.write(corner1.getBlock().getLocation()), Locations.write(corner2.getBlock().getLocation())});
        dirty = true;
    }

    public void clearNamedRegion(String key) {
        if (regionCorners.remove(key) != null) {
            dirty = true;
        }
    }

    // ---- points -------------------------------------------------------------------------

    public String rawPoint(String key) {
        switch (key) {
            case "spawn1":
                return spawn1;
            case "spawn2":
                return spawn2;
            case "spectator":
                return spectator;
            default:
                return points.get(key);
        }
    }

    public Location point(String key) {
        return Locations.read(rawPoint(key));
    }

    /**
     * Sets a point where the player stands. Spawns and named points snap to the block centre
     * and the nearest 45 degrees, the spectator point keeps the exact position, matching the
     * arena commands.
     */
    public void setPoint(String key, Location here) {
        String value = key.equals("spectator") ? Locations.write(here) : Locations.write(Locations.centred(here));
        switch (key) {
            case "spawn1":
                spawn1 = value;
                break;
            case "spawn2":
                spawn2 = value;
                break;
            case "spectator":
                spectator = value;
                break;
            default:
                points.put(key, value);
                break;
        }
        dirty = true;
    }

    public void clearPoint(String key) {
        switch (key) {
            case "spawn1":
                spawn1 = null;
                break;
            case "spawn2":
                spawn2 = null;
                break;
            case "spectator":
                spectator = null;
                break;
            default:
                points.remove(key);
                break;
        }
        dirty = true;
    }

    /** The points the setter cycles through: the base three, then those the arena's types need, then any others. */
    public List<String> pointKeys() {
        Set<String> keys = new LinkedHashSet<>(BASE_POINTS);
        if (types.contains("bedfight")) {
            keys.addAll(BED_POINTS);
        }
        if (types.contains("bedrush")) {
            keys.addAll(CHECKPOINTS);
        }
        keys.addAll(points.keySet());
        return new ArrayList<>(keys);
    }

    /** Every point the menu offers, whatever the arena's types. */
    public List<String> allPointKeys() {
        Set<String> keys = new LinkedHashSet<>(BASE_POINTS);
        keys.addAll(BED_POINTS);
        keys.addAll(CHECKPOINTS);
        keys.addAll(points.keySet());
        return new ArrayList<>(keys);
    }

    // ---- validation ---------------------------------------------------------------------

    /** What the working copy still lacks for {@code mapType}, leaving out the snapshot taken on save. */
    public List<String> missing(String mapType) {
        Arena scratch = new Arena(arena.getName());
        applyTo(scratch);
        List<String> missing = new ArrayList<>(scratch.missing(mapType));
        missing.removeIf(item -> item.startsWith("snapshot"));
        return missing;
    }

    /** Every stored location of the working copy: corners, spawns, points and named region corners. */
    public List<String> rawLocations() {
        List<String> out = new ArrayList<>();
        out.add(pos1);
        out.add(pos2);
        out.add(spawn1);
        out.add(spawn2);
        out.add(spectator);
        out.addAll(points.values());
        for (String[] corners : regionCorners.values()) {
            out.add(corners[0]);
            out.add(corners[1]);
        }
        return out;
    }
}
