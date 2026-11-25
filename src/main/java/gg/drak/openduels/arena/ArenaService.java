package gg.drak.openduels.arena;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.util.Locations;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Marker;
import org.bukkit.entity.Player;

/**
 * Arena definitions ({@code arenas.yml}) and their block snapshots ({@code arenas/<name>.snapshot}).
 * Saved arenas are templates: matches are played in copies built from them at runtime by
 * {@link ArenaInstances}. A copy hosts one match at a time and is only handed out again once
 * its blocks are restored.
 */
public final class ArenaService {
    /** Entities with this scoreboard tag survive the post-match cleanup. */
    public static final String KEEP_TAG = "openduels-keep";

    private final OpenDuels plugin;
    private final File file;
    private final File snapshots;
    private final Map<String, Arena> arenas = new ConcurrentHashMap<>();
    private final ArenaDrops drops;
    private final ArenaInstances instances;
    private World editWorld;

    public ArenaService(OpenDuels plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
        this.snapshots = new File(plugin.getDataFolder(), "arenas");
        this.drops = new ArenaDrops(plugin);
        this.instances = new ArenaInstances(plugin, this);
        load();
    }

    /**
     * Loads the edit world, creates the instance world and builds the spare copies. Main
     * thread, once worlds are loaded.
     */
    public void startInstances() {
        startEditWorld();
        instances.start();
    }

    private void startEditWorld() {
        String name = plugin.getMainConfig().editWorld();
        if (name.equalsIgnoreCase(plugin.getMainConfig().instanceWorld())) {
            // The instance world is wiped on every start, which would take the arenas built in it along.
            plugin.logSevere("arenas.edit-world must differ from arenas.instance-world; new arenas have nowhere to be built.");
            return;
        }
        try {
            editWorld = VoidWorlds.create(name);
        } catch (RuntimeException exception) {
            plugin.logSevere("Could not load the arena edit world " + name + "; new arenas have nowhere to be built.", exception);
            editWorld = null;
        }
    }

    /** The saved void world new arenas are built in, or null when it could not be loaded. */
    public World editWorld() {
        return editWorld;
    }

    public ArenaInstances instances() {
        return instances;
    }

    // ---- persistence --------------------------------------------------------------------

    public void load() {
        arenas.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("arenas");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            ConfigurationSection section = root.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            Arena arena = new Arena(key);
            arena.setRegion(Cuboid.read(section.getString("region")));
            arena.setPos1(section.getString("pos1"));
            arena.setPos2(section.getString("pos2"));
            arena.setSpawn1(section.getString("spawn1"));
            arena.setSpawn2(section.getString("spawn2"));
            arena.setSpectator(section.getString("spectator"));
            arena.setEnabled(section.getBoolean("enabled", false));
            if (section.isInt("void-y")) {
                arena.setVoidY(section.getInt("void-y"));
            }
            if (section.isInt("build-limit")) {
                arena.setBuildLimit(section.getInt("build-limit"));
            }
            arena.getTypes().clear();
            for (String type : section.getStringList("types")) {
                arena.getTypes().add(type.toLowerCase(Locale.ROOT));
            }
            ConfigurationSection points = section.getConfigurationSection("points");
            if (points != null) {
                for (String point : points.getKeys(false)) {
                    arena.getPoints().put(point, points.getString(point));
                }
            }
            ConfigurationSection regions = section.getConfigurationSection("regions");
            if (regions != null) {
                for (String region : regions.getKeys(false)) {
                    arena.getRegionCorners().put(region, new String[]{
                            regions.getString(region + ".pos1"), regions.getString(region + ".pos2")});
                }
            }
            File snapshotFile = snapshotFile(key);
            if (snapshotFile.isFile()) {
                try {
                    arena.setSnapshot(ArenaSnapshot.load(snapshotFile));
                } catch (IOException exception) {
                    plugin.logSevere("Could not load the snapshot of arena " + key + "; run /duels admin arena save " + key, exception);
                }
            }
            arenas.put(key.toLowerCase(Locale.ROOT), arena);
        }
    }

    public void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Arena arena : arenas.values()) {
            String base = "arenas." + arena.getName() + ".";
            yaml.set(base + "enabled", arena.isEnabled());
            yaml.set(base + "types", new ArrayList<>(arena.getTypes()));
            yaml.set(base + "region", arena.getRegion() == null ? null : arena.getRegion().write());
            yaml.set(base + "pos1", arena.getPos1());
            yaml.set(base + "pos2", arena.getPos2());
            yaml.set(base + "spawn1", arena.getSpawn1());
            yaml.set(base + "spawn2", arena.getSpawn2());
            yaml.set(base + "spectator", arena.getSpectator());
            yaml.set(base + "void-y", arena.getVoidY());
            yaml.set(base + "build-limit", arena.getBuildLimit());
            arena.getPoints().forEach((key, value) -> yaml.set(base + "points." + key, value));
            arena.getRegionCorners().forEach((key, corners) -> {
                yaml.set(base + "regions." + key + ".pos1", corners[0]);
                yaml.set(base + "regions." + key + ".pos2", corners[1]);
            });
        }
        try {
            yaml.save(file);
        } catch (IOException exception) {
            plugin.logSevere("Could not save arenas.yml", exception);
        }
        // Any arena may have changed; copies built from an older version are replaced.
        instances.refresh();
    }

    private File snapshotFile(String name) {
        return new File(snapshots, name.toLowerCase(Locale.ROOT) + ".snapshot");
    }

    // ---- lookup -------------------------------------------------------------------------

    /** The saved arena named {@code name}, or null. Match copies are not included. */
    public Arena get(String name) {
        return name == null ? null : arenas.get(name.toLowerCase(Locale.ROOT));
    }

    /** The saved arena or match copy named {@code name}, or null. */
    public Arena getAny(String name) {
        Arena saved = get(name);
        if (saved != null || name == null) {
            return saved;
        }
        for (Arena instance : instances.all()) {
            if (instance.getName().equalsIgnoreCase(name)) {
                return instance;
            }
        }
        return null;
    }

    public Collection<Arena> all() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    public List<String> names() {
        List<String> out = new ArrayList<>();
        for (Arena arena : arenas.values()) {
            out.add(arena.getName());
        }
        Collections.sort(out);
        return out;
    }

    /** The match copy in use whose region holds {@code location}, or null. */
    public Arena activeAt(Location location) {
        for (Arena arena : instances.all()) {
            if (arena.isInUse() && arena.getRegion() != null && arena.getRegion().contains(location)) {
                return arena;
            }
        }
        return null;
    }

    /** The saved arena or match copy whose region holds {@code location}, in use or not, or null. */
    public Arena arenaAt(Location location) {
        for (Arena arena : instances.all()) {
            if (arena.getRegion() != null && arena.getRegion().contains(location)) {
                return arena;
            }
        }
        for (Arena arena : arenas.values()) {
            if (arena.getRegion() != null && arena.getRegion().contains(location)) {
                return arena;
            }
        }
        return null;
    }

    /** Whether a saved arena can host {@code mode}, so copies can be built for it. */
    public boolean hasArenaFor(Mode mode) {
        for (Arena arena : arenas.values()) {
            if (instances.eligible(arena, mode)) {
                return true;
            }
        }
        return false;
    }

    // ---- editing ------------------------------------------------------------------------

    public Arena create(String name) {
        Arena arena = new Arena(name);
        arenas.put(name.toLowerCase(Locale.ROOT), arena);
        save();
        return arena;
    }

    public void delete(Arena arena) throws IOException {
        arenas.remove(arena.getName().toLowerCase(Locale.ROOT));
        // The snapshot is a copy of blocks still standing in the world, so it can be remade.
        Files.deleteIfExists(snapshotFile(arena.getName()).toPath());
        save();
    }

    /** Sets {@code pos1}/{@code pos2}; the region exists once both are set in one world. */
    public void setCorner(Arena arena, boolean first, Location location) {
        if (first) {
            arena.setPos1(Locations.write(location.getBlock().getLocation()));
        } else {
            arena.setPos2(Locations.write(location.getBlock().getLocation()));
        }
        Location a = Locations.read(arena.getPos1());
        Location b = Locations.read(arena.getPos2());
        if (a != null && b != null && a.getWorld().equals(b.getWorld())) {
            arena.setRegion(Cuboid.of(a, b));
        }
        save();
    }

    /**
     * Captures the region's blocks as the arena's clean state and writes them to disk.
     * The capture runs on the main thread; the file is written in the background.
     */
    public CompletableFuture<Integer> saveSnapshot(Arena arena) {
        World world = arena.world();
        if (world == null || arena.getRegion() == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Arena has no region"));
        }
        ArenaSnapshot snapshot = ArenaSnapshot.capture(world, arena.getRegion());
        arena.setSnapshot(snapshot);
        instances.refresh();
        File target = snapshotFile(arena.getName());
        return CompletableFuture.supplyAsync(() -> {
            try {
                snapshot.save(target);
                return snapshot.size();
            } catch (IOException exception) {
                throw new IllegalStateException(exception);
            }
        });
    }

    /**
     * Copies an arena {@code dx}/{@code dz} blocks away under a new name: its blocks are
     * pasted from the snapshot, and every spawn, point and region is shifted the same amount.
     */
    public Arena cloneArena(Arena source, String name, int dx, int dz, Runnable done) {
        Arena copy = new Arena(name);
        copy.getTypes().clear();
        copy.getTypes().addAll(source.getTypes());
        copy.setRegion(source.getRegion().shift(dx, dz));
        copy.setPos1(shift(source.getPos1(), dx, dz));
        copy.setPos2(shift(source.getPos2(), dx, dz));
        copy.setSpawn1(shift(source.getSpawn1(), dx, dz));
        copy.setSpawn2(shift(source.getSpawn2(), dx, dz));
        copy.setSpectator(shift(source.getSpectator(), dx, dz));
        copy.setVoidY(source.getVoidY());
        copy.setBuildLimit(source.getBuildLimit());
        source.getPoints().forEach((key, value) -> copy.getPoints().put(key, shift(value, dx, dz)));
        source.getRegionCorners().forEach((key, corners) ->
                copy.getRegionCorners().put(key, new String[]{shift(corners[0], dx, dz), shift(corners[1], dx, dz)}));
        copy.setRestoring(true);
        arenas.put(name.toLowerCase(Locale.ROOT), copy);
        save();
        World world = source.world();
        Cuboid region = copy.getRegion();
        source.getSnapshot().paste(world, region.minX(), region.minY(), region.minZ(),
                plugin.getMainConfig().restoreBlocksPerTick(), () -> {
                    copy.setRestoring(false);
                    saveSnapshot(copy).whenComplete((size, error) -> {
                        if (error != null) {
                            plugin.logSevere("Could not save the snapshot of arena " + name, error);
                        }
                    });
                    done.run();
                });
        return copy;
    }

    private static String shift(String location, int dx, int dz) {
        Location read = Locations.read(location);
        return read == null ? location : Locations.write(read.add(dx, 0, dz));
    }

    // ---- matches ------------------------------------------------------------------------

    /**
     * Reserves a random idle match copy that can host {@code mode}, or returns null. With none
     * idle, a copy is queued for building; {@link ArenaInstances#await} runs code once it is ready.
     */
    public Arena reserve(Mode mode) {
        Arena chosen = instances.take(mode);
        if (chosen != null) {
            drops.begin(chosen);
        }
        return chosen;
    }

    /** Clears a match copy of leftovers and restores its blocks; it is free again once done. */
    public void release(Arena arena) {
        if (arena.isInstance()) {
            instances.release(arena);
        } else {
            reset(arena, () -> arena.setInUse(false));
        }
    }

    /** Removes dropped items, projectiles, crystals and the like, then restores every changed block. */
    public void reset(Arena arena, Runnable done) {
        World world = arena.world();
        if (world == null || arena.getSnapshot() == null || arena.getRegion() == null) {
            done.run();
            return;
        }
        arena.setRestoring(true);
        clearEntities(arena);
        Cuboid region = arena.getRegion();
        arena.getSnapshot().paste(world, region.minX(), region.minY(), region.minZ(),
                plugin.getMainConfig().restoreBlocksPerTick(), () -> {
                    clearEntities(arena);
                    arena.setRestoring(false);
                    done.run();
                });
    }

    /**
     * Frees every match copy and unloads the instance world. Copies are not restored: the
     * world is wiped on the next start. For plugin shutdown, once players have left it.
     */
    public void shutdown() {
        for (Arena arena : instances.all()) {
            drops.clear(arena);
            arena.setInUse(false);
            arena.setRestoring(false);
        }
        instances.shutdown();
    }

    /** Tags items dropped during matches; registered as a listener by the plugin. */
    public ArenaDrops drops() {
        return drops;
    }

    /** Removes the arena's match drops wherever they landed, then other leftovers inside the region. */
    public void clearEntities(Arena arena) {
        drops.clear(arena);
        World world = arena.world();
        if (world == null || arena.getRegion() == null) {
            return;
        }
        for (Entity entity : world.getNearbyEntities(arena.getRegion().box())) {
            if (entity instanceof Player || entity instanceof ArmorStand || entity instanceof Hanging
                    || entity instanceof Display || entity instanceof Interaction || entity instanceof Marker
                    || entity.getScoreboardTags().contains(KEEP_TAG) || entity.hasMetadata("NPC")) {
                continue;
            }
            entity.remove();
        }
    }

    /** Whether a block position is inside the region of {@code arena}. */
    public static boolean inside(Arena arena, Block block) {
        return arena.getRegion() != null && arena.getRegion().contains(block.getLocation());
    }
}
