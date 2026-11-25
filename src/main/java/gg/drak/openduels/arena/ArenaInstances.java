package gg.drak.openduels.arena;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.util.Locations;
import gg.drak.openduels.util.Tasks;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.GameRules;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;

/**
 * Match copies of the saved arenas, built at runtime in a void world of their own, the way
 * PeakPVP Practice pastes its maps into arena slots. A saved arena is only a template: its
 * snapshot is pasted into a free stretch of the instance world, and the copy gets every spawn,
 * point and region moved with it. Several matches can then use the same arena at once.
 *
 * <p>Copies are kept and reused: after a match the copy is restored from the snapshot like a
 * fixed arena would be. A copy is only torn down (filled with air, its space freed) once its
 * template is saved again, changed or deleted. Each enabled arena keeps
 * {@code arenas.spare-instances} idle copies built so matches start without waiting.
 *
 * <p>Copies sit side by side along X at {@code z = 0}, {@code arenas.instance-gap} blocks
 * apart, at the template's own heights. Builds and tear-downs run one at a time, spread over
 * ticks. The world's blocks are wiped on every start, so nothing outlives a restart.
 */
public final class ArenaInstances {
    /** Waiters for a copy give up after this long. */
    private static final long WAIT_TICKS = 20L * 60;

    private final OpenDuels plugin;
    private final ArenaService service;
    private final List<Arena> instances = new CopyOnWriteArrayList<>();
    /** Builds and tear-downs not yet started. */
    private final Deque<Job> jobs = new ArrayDeque<>();
    /** Templates with a build queued or running, one entry per build. */
    private final List<Arena> pending = new ArrayList<>();
    private final List<Waiter> waiters = new ArrayList<>();
    /** Freed stretches of X: {start, width}. */
    private final List<int[]> free = new ArrayList<>();
    private int nextX;
    private int counter;
    private boolean working;
    private World world;

    ArenaInstances(OpenDuels plugin, ArenaService service) {
        this.plugin = plugin;
        this.service = service;
    }

    // ---- world --------------------------------------------------------------------------

    /** Creates the instance world, wiping any blocks left from an earlier run, and builds the spares. */
    public void start() {
        String name = plugin.getMainConfig().instanceWorld();
        try {
            world = create(name);
            File folder = world.getWorldFolder();
            if (hasChunks(folder)) {
                // Region files are held open while the world is loaded, so it is unloaded first.
                if (!Bukkit.unloadWorld(world, false)) {
                    throw new IllegalStateException("World " + name + " could not be unloaded to clear it");
                }
                wipe(folder);
                world = create(name);
            }
        } catch (RuntimeException exception) {
            plugin.logSevere("Could not create the arena instance world " + name + "; no match can start.", exception);
            world = null;
            return;
        }
        refresh();
    }

    private World create(String name) {
        World created = new WorldCreator(name)
                .generator(new VoidGenerator())
                .environment(World.Environment.NORMAL)
                .type(WorldType.FLAT)
                .generateStructures(false)
                .createWorld();
        if (created == null) {
            throw new IllegalStateException("The server did not create world " + name);
        }
        configure(created);
        return created;
    }

    /**
     * Arenas used to stand in the survival world, so the copies take that world's difficulty and
     * gamerules. Time, weather and mob spawning are switched off; nothing else happens there.
     */
    private static void configure(World target) {
        World main = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (main != null && main != target) {
            target.setDifficulty(main.getDifficulty());
            for (GameRule<?> rule : Registry.GAME_RULE) {
                try {
                    copy(main, target, rule);
                } catch (RuntimeException ignored) {
                    // A rule this world cannot take (a disabled feature) keeps its default.
                }
            }
        }
        target.setAutoSave(false);
        target.setTime(6000L);
        target.setStorm(false);
        target.setThundering(false);
        target.setGameRule(GameRules.ADVANCE_TIME, false);
        target.setGameRule(GameRules.ADVANCE_WEATHER, false);
        target.setGameRule(GameRules.SPAWN_MOBS, false);
        target.setGameRule(GameRules.SPAWN_MONSTERS, false);
        target.setGameRule(GameRules.SPAWN_PATROLS, false);
        target.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        target.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        target.setGameRule(GameRules.SPAWN_WARDENS, false);
        target.setSpawnLocation(0, 200, 0);
    }

    private static final String[] CHUNK_DATA = {"region", "entities", "poi"};

    /** Whether a world folder holds saved chunks, entities or POIs. */
    private static boolean hasChunks(File folder) {
        if (folder == null) {
            return false;
        }
        for (String part : CHUNK_DATA) {
            String[] files = new File(folder, part).list();
            if (files != null && files.length > 0) {
                return true;
            }
        }
        return false;
    }

    private static <T> void copy(World from, World to, GameRule<T> rule) {
        T value = from.getGameRuleValue(rule);
        if (value != null) {
            to.setGameRule(rule, value);
        }
    }

    /**
     * Deletes the chunk, entity and POI data of a world folder; level settings stay. The data
     * only ever holds match copies, which are rebuilt.
     */
    private void wipe(File folder) {
        for (String part : CHUNK_DATA) {
            Path dir = new File(folder, part).toPath();
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dir)) {
                List<Path> paths = new ArrayList<>();
                walk.forEach(paths::add);
                paths.sort(Comparator.reverseOrder());
                for (Path path : paths) {
                    if (!path.equals(dir)) {
                        Files.deleteIfExists(path);
                    }
                }
            } catch (IOException exception) {
                plugin.logWarning("Could not clear " + dir + ": " + exception.getMessage());
            }
        }
    }

    /** Unloads the instance world without saving. For plugin shutdown, after every player has left it. */
    public void shutdown() {
        jobs.clear();
        pending.clear();
        waiters.clear();
        if (world == null) {
            return;
        }
        World main = Bukkit.getWorlds().get(0);
        for (Player player : world.getPlayers()) {
            player.teleport(main.getSpawnLocation());
        }
        if (!Bukkit.unloadWorld(world, false)) {
            plugin.logWarning("Could not unload " + world.getName() + "; it is wiped on the next start anyway.");
        }
        world = null;
    }

    public World world() {
        return world;
    }

    public boolean isInstanceWorld(World candidate) {
        return world != null && world.equals(candidate);
    }

    public Collection<Arena> all() {
        return Collections.unmodifiableList(instances);
    }

    // ---- templates ----------------------------------------------------------------------

    /** A saved arena copies can be built from for {@code mode}. */
    boolean eligible(Arena template, Mode mode) {
        return eligible(template) && template.supports(mode);
    }

    private boolean eligible(Arena template) {
        return template.isEnabled() && template.getSnapshot() != null && template.getRegion() != null
                && template.getSpawn1() != null && template.getSpawn2() != null
                && service.get(template.getName()) == template;
    }

    /**
     * Everything a copy is built from, so a copy whose template changed since can be told apart.
     * The snapshot is compared by identity: every save makes a new one.
     */
    static String signature(Arena template) {
        StringBuilder out = new StringBuilder();
        out.append(System.identityHashCode(template.getSnapshot())).append('|')
                .append(template.getRegion() == null ? "" : template.getRegion().write()).append('|')
                .append(template.getSpawn1()).append('|').append(template.getSpawn2()).append('|')
                .append(template.getSpectator()).append('|').append(template.getVoidY()).append('|')
                .append(template.getBuildLimit()).append('|').append(template.getTypes()).append('|')
                .append(template.getPoints());
        template.getRegionCorners().forEach((key, corners) ->
                out.append('|').append(key).append('=').append(corners[0]).append(',').append(corners[1]));
        return out.toString();
    }

    /** Whether a copy still matches its template. */
    private boolean current(Arena instance) {
        Arena template = instance.getTemplate();
        return eligible(template) && template.getSnapshot() == instance.getSnapshot()
                && signature(template).equals(instance.getBuiltFrom());
    }

    /**
     * Tears down idle copies whose template changed, was disabled or deleted, and builds
     * spares for every enabled arena. Busy copies are torn down when their match ends. Called
     * on start and whenever {@code arenas.yml} is saved.
     */
    public void refresh() {
        if (world == null) {
            return;
        }
        for (Arena instance : instances) {
            if (!instance.isInUse() && !instance.isRestoring() && !current(instance)) {
                tearDown(instance);
            }
        }
        for (Arena template : service.all()) {
            topUp(template);
        }
    }

    /** Queues builds until the template has its spare copies, within the overall limit. */
    private void topUp(Arena template) {
        if (world == null || !eligible(template)) {
            return;
        }
        int spare = 0;
        for (Arena instance : instances) {
            if (instance.getTemplate() == template && !instance.isInUse() && current(instance)) {
                spare++;
            }
        }
        for (Arena queued : pending) {
            if (queued == template) {
                spare++;
            }
        }
        while (spare < plugin.getMainConfig().spareInstances() && room()) {
            build(template, false);
            spare++;
        }
    }

    private boolean room() {
        return instances.size() + pending.size() < plugin.getMainConfig().maxInstances();
    }

    // ---- matches ------------------------------------------------------------------------

    /**
     * Reserves a random idle copy that can host {@code mode} and queues a replacement spare.
     * Returns null when none is idle; a copy is then queued for building if there is room.
     */
    Arena take(Mode mode) {
        List<Arena> idle = new ArrayList<>();
        for (Arena instance : instances) {
            if (instance.available() && current(instance) && instance.supports(mode)) {
                idle.add(instance);
            }
        }
        if (idle.isEmpty()) {
            request(mode);
            return null;
        }
        Arena chosen = idle.get(ThreadLocalRandom.current().nextInt(idle.size()));
        chosen.setInUse(true);
        topUp(chosen.getTemplate());
        return chosen;
    }

    /**
     * Makes sure a copy for {@code mode} is coming: one is being built, or a busy one will be
     * free after its match. Queues a build ahead of the spares if neither. Returns false when
     * no saved arena can host the mode or every copy that may exist already does.
     */
    boolean request(Mode mode) {
        if (world == null) {
            return false;
        }
        for (Arena queued : pending) {
            if (queued.supports(mode)) {
                return true;
            }
        }
        List<Arena> templates = new ArrayList<>();
        for (Arena template : service.all()) {
            if (eligible(template, mode)) {
                templates.add(template);
            }
        }
        if (templates.isEmpty()) {
            return false;
        }
        if (room()) {
            build(templates.get(ThreadLocalRandom.current().nextInt(templates.size())), true);
            return true;
        }
        for (Arena instance : instances) {
            if (instance.isInUse() && current(instance) && instance.supports(mode)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Runs {@code ready} once a copy that can host {@code mode} becomes idle, or
     * {@code gaveUp} if none does within a minute. Returns false, running neither, when no
     * copy is coming at all (see {@link #request}).
     */
    public boolean await(Mode mode, Runnable ready, Runnable gaveUp) {
        if (!request(mode)) {
            return false;
        }
        Waiter waiter = new Waiter(mode, ready);
        waiters.add(waiter);
        Tasks.later(() -> {
            if (waiters.remove(waiter)) {
                gaveUp.run();
            }
        }, WAIT_TICKS);
        return true;
    }

    /**
     * Tells waiters that {@code instance} is idle; the first one it suits gets the chance to
     * take it. Returns whether one did.
     */
    private boolean idle(Arena instance) {
        Iterator<Waiter> iterator = waiters.iterator();
        while (iterator.hasNext()) {
            Waiter waiter = iterator.next();
            if (instance.supports(waiter.mode)) {
                iterator.remove();
                try {
                    waiter.ready.run();
                } catch (RuntimeException exception) {
                    plugin.logSevere("Could not start a match waiting for arena " + instance.displayName(), exception);
                }
                if (instance.isInUse()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Idle, current copies of {@code template}. */
    private int spares(Arena template) {
        int count = 0;
        for (Arena instance : instances) {
            if (instance.getTemplate() == template && instance.available() && current(instance)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Frees a copy after its match: restored from the snapshot and offered to waiters, or torn
     * down if its template changed meanwhile.
     */
    void release(Arena instance) {
        if (!instances.contains(instance)) {
            return;
        }
        if (!current(instance)) {
            service.clearEntities(instance);
            instance.setInUse(false);
            tearDown(instance);
            topUp(instance.getTemplate());
            return;
        }
        service.reset(instance, () -> {
            instance.setInUse(false);
            if (idle(instance)) {
                return;
            }
            // Spares were built while this copy was busy; extra ones give their space back.
            if (spares(instance.getTemplate()) > plugin.getMainConfig().spareInstances()) {
                tearDown(instance);
            }
        });
    }

    // ---- building -----------------------------------------------------------------------

    private void build(Arena template, boolean urgent) {
        pending.add(template);
        Job job = next -> {
            pending.remove(template);
            if (world == null || !eligible(template)) {
                next.run();
                return;
            }
            Arena instance = copy(template);
            instances.add(instance);
            Cuboid region = instance.getRegion();
            instance.getSnapshot().paste(world, region.minX(), region.minY(), region.minZ(),
                    plugin.getMainConfig().restoreBlocksPerTick(), () -> {
                        instance.setRestoring(false);
                        boolean fresh = current(instance);
                        // The queue moves on first, so a failing waiter cannot stall later builds.
                        next.run();
                        if (fresh) {
                            idle(instance);
                        } else {
                            tearDown(instance);
                        }
                    });
        };
        if (urgent) {
            jobs.addFirst(job);
        } else {
            jobs.addLast(job);
        }
        work();
    }

    /** A copy of {@code template} in a free stretch of the instance world, marked as building. */
    private Arena copy(Arena template) {
        Cuboid source = template.getRegion();
        int width = source.sizeX() + plugin.getMainConfig().instanceGap();
        int startX = allocate(width);
        int dx = startX - source.minX();
        int dz = -source.minZ();
        String target = world.getName();
        Arena copy = new Arena(template.getName() + "#" + (++counter));
        copy.setTemplate(template);
        copy.setBuiltFrom(signature(template));
        copy.setSnapshot(template.getSnapshot());
        copy.getTypes().clear();
        copy.getTypes().addAll(template.getTypes());
        copy.setRegion(source.moved(target, dx, dz));
        copy.setPos1(Locations.moved(template.getPos1(), target, dx, dz));
        copy.setPos2(Locations.moved(template.getPos2(), target, dx, dz));
        copy.setSpawn1(Locations.moved(template.getSpawn1(), target, dx, dz));
        copy.setSpawn2(Locations.moved(template.getSpawn2(), target, dx, dz));
        copy.setSpectator(Locations.moved(template.getSpectator(), target, dx, dz));
        copy.setVoidY(template.getVoidY());
        copy.setBuildLimit(template.getBuildLimit());
        template.getPoints().forEach((key, value) -> copy.getPoints().put(key, Locations.moved(value, target, dx, dz)));
        template.getRegionCorners().forEach((key, corners) -> copy.getRegionCorners().put(key, new String[]{
                Locations.moved(corners[0], target, dx, dz), Locations.moved(corners[1], target, dx, dz)}));
        copy.setEnabled(true);
        copy.setRestoring(true);
        return copy;
    }

    /** Fills a copy with air and frees its stretch of X. The copy is gone at once. */
    private void tearDown(Arena instance) {
        if (!instances.remove(instance)) {
            return;
        }
        instance.setRestoring(true);
        Cuboid region = instance.getRegion();
        int width = region.sizeX() + plugin.getMainConfig().instanceGap();
        jobs.addLast(next -> {
            if (world == null) {
                next.run();
                return;
            }
            service.clearEntities(instance);
            BlockData air = Material.AIR.createBlockData();
            ArenaSnapshot.fill(world, region, air, plugin.getMainConfig().restoreBlocksPerTick(), () -> {
                synchronized (free) {
                    free.add(new int[]{region.minX(), width});
                }
                next.run();
            });
        });
        work();
    }

    /** The start of a free stretch of X at least {@code width} wide: a freed one if it fits, else new space. */
    private int allocate(int width) {
        synchronized (free) {
            for (Iterator<int[]> iterator = free.iterator(); iterator.hasNext(); ) {
                int[] range = iterator.next();
                if (range[1] >= width) {
                    iterator.remove();
                    if (range[1] > width) {
                        free.add(new int[]{range[0] + width, range[1] - width});
                    }
                    return range[0];
                }
            }
        }
        int start = nextX;
        nextX += width;
        return start;
    }

    private void work() {
        if (working) {
            return;
        }
        Job job = jobs.pollFirst();
        if (job == null) {
            return;
        }
        working = true;
        try {
            job.run(() -> {
                working = false;
                work();
            });
        } catch (RuntimeException exception) {
            plugin.logSevere("Could not build or clear an arena copy", exception);
            working = false;
            work();
        }
    }

    // ---- types --------------------------------------------------------------------------

    private interface Job {
        /** Does the work and runs {@code next} on the main thread when finished. */
        void run(Runnable next);
    }

    private static final class Waiter {
        private final Mode mode;
        private final Runnable ready;

        private Waiter(Mode mode, Runnable ready) {
            this.mode = mode;
            this.ready = ready;
        }
    }

    /** Generates nothing: every chunk is empty air. */
    private static final class VoidGenerator extends ChunkGenerator {
        @Override
        public boolean shouldGenerateNoise() {
            return false;
        }

        @Override
        public boolean shouldGenerateSurface() {
            return false;
        }

        @Override
        public boolean shouldGenerateCaves() {
            return false;
        }

        @Override
        public boolean shouldGenerateDecorations() {
            return false;
        }

        @Override
        public boolean shouldGenerateMobs() {
            return false;
        }

        @Override
        public boolean shouldGenerateStructures() {
            return false;
        }
    }
}
