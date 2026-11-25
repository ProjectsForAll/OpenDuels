package gg.drak.openduels.arena.edit;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.config.Messages;
import gg.drak.openduels.profile.PlayerReset;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Locations;
import gg.drak.openduels.util.Tasks;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * The arena editor, modelled on PeakPVP Practice's map edit mode. An admin entering edit mode
 * on an arena has their survival state stashed, goes into creative at the arena and gets the
 * editor's tools: a selection wand, a point setter, a clean build mode toggle and the editor
 * menu (regions, points, map types, void and build limits, save and exit).
 *
 * <p>Changes are made to an {@link ArenaEditSession} and only reach the arena on save, which
 * works like {@code /od arena save}: the settings are written and the region's blocks are
 * snapshotted. Matches are played in copies built from the saved snapshot, never in the
 * arena itself, so editing never disturbs a running match; while the session lasts the arena
 * is marked in use and the arena commands refuse to change it. Each save replaces the copies.
 *
 * <p>Wand selections are kept per player, in or out of edit mode, and are only applied to an
 * arena from the editor's regions menu.
 */
public final class ArenaEditService {
    /** Who may use the standalone wand. */
    public static final String WAND_PERMISSION = "openduels.commands.admin.wand";

    private final OpenDuels plugin;
    private final Map<UUID, ArenaEditSession> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();
    private final ArenaEditParticles particles;
    private MyScheduledTask task;

    public ArenaEditService(OpenDuels plugin) {
        this.plugin = plugin;
        this.particles = new ArenaEditParticles(this);
        plugin.registerListener(new ArenaEditListener(plugin, this));
        task = Tasks.timer(particles::tick, 10L, 10L);
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    // ---- API ----------------------------------------------------------------------------

    /**
     * Puts {@code player} into edit mode on {@code arena}. Returns false, having told the
     * player why, when the arena is in use, restoring or edited by someone else, when the
     * player is busy, or when their survival state could not be saved.
     */
    public boolean enter(Player player, Arena arena) {
        return enter(player, arena, false);
    }

    /**
     * Opens the editor on an arena {@code /duels admin arena create} just made. The editor
     * builds it where they stand; leaving before the first save removes the arena again.
     */
    public boolean create(Player player, Arena arena) {
        return enter(player, arena, true);
    }

    private boolean enter(Player player, Arena arena, boolean created) {
        if (arena == null || plugin.getArenas().get(arena.getName()) != arena) {
            messages().send(player, "admin.arena-unknown", "arena", arena == null ? "?" : arena.getName());
            return false;
        }
        ArenaEditSession own = sessions.get(player.getUniqueId());
        if (own != null) {
            messages().send(player, "arena-edit.already-editing", "arena", own.getArena().getName());
            return false;
        }
        ArenaEditSession other = sessionFor(arena);
        if (other != null) {
            Player editor = Bukkit.getPlayer(other.getPlayer());
            messages().send(player, "arena-edit.taken", "arena", arena.getName(),
                    "player", editor == null ? "someone" : editor.getName());
            return false;
        }
        if (arena.isInUse() || arena.isRestoring()) {
            messages().send(player, "arena-edit.in-use", "arena", arena.getName());
            return false;
        }
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null || !profile.isFree()) {
            messages().send(player, "general.must-be-free");
            return false;
        }
        if (!plugin.getStashes().stash(player)) {
            messages().send(player, "general.error");
            return false;
        }

        ArenaEditSession session = new ArenaEditSession(player.getUniqueId(), arena);
        session.setCreated(created);
        if (arena.getSnapshot() == null) {
            // A never-saved arena is enabled by its first complete save, like /od arena save.
            session.setEnabled(true);
        }
        arena.setInUse(true);
        sessions.put(player.getUniqueId(), session);

        profile.setState(ProfileState.ARENA_EDITING);
        PlayerReset.reset(player, GameMode.CREATIVE);
        ArenaTools.giveAll(player, session.getPointTarget());
        Location target = viewpoint(session);
        if (target == null) {
            target = claimSlot(session);
        }
        if (target != null) {
            player.teleport(target);
        }
        player.setAllowFlight(true);
        player.setFlying(true);
        messages().send(player, "arena-edit.entered", "arena", arena.getName());
        return true;
    }

    /**
     * Leaves edit mode without saving and gives back the player's survival state. Blocks they
     * changed stay in the world; matches keep using copies of the last saved snapshot.
     */
    public void exit(Player player) {
        ArenaEditSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            messages().send(player, "arena-edit.not-editing");
            return;
        }
        boolean dirty = session.isDirty();
        boolean removed = release(session);
        restore(player);
        messages().send(player, removed ? "arena-edit.create-cancelled" : dirty ? "arena-edit.discarded" : "arena-edit.exited",
                "arena", session.getArena().getName());
    }

    public boolean isEditing(Player player) {
        return player != null && sessions.containsKey(player.getUniqueId());
    }

    /**
     * Gives the selection wand. Outside edit mode it is the standalone wand, which stays in the
     * survival inventory like any other item; in edit mode the session wand goes back in its slot.
     */
    public void giveWand(Player player) {
        ArenaEditSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            player.getInventory().setItem(ArenaTools.WAND_SLOT, ArenaTools.sessionWand());
            messages().send(player, "arena-edit.wand-given");
            return;
        }
        Profile profile = plugin.getProfiles().get(player);
        ProfileState state = profile == null ? ProfileState.FREE : profile.getState();
        if (state != ProfileState.FREE && state != ProfileState.QUEUED) {
            messages().send(player, "general.must-be-free");
            return;
        }
        ItemStack wand = ArenaTools.standaloneWand();
        if (!player.getInventory().addItem(wand).isEmpty()) {
            messages().send(player, "arena-edit.inventory-full");
            return;
        }
        messages().send(player, "arena-edit.wand-given");
    }

    /** Whether someone is editing {@code arena}. */
    public boolean isEdited(Arena arena) {
        return sessionFor(arena) != null;
    }

    // ---- sessions -----------------------------------------------------------------------

    public ArenaEditSession session(Player player) {
        return player == null ? null : sessions.get(player.getUniqueId());
    }

    public ArenaEditSession sessionFor(Arena arena) {
        for (ArenaEditSession session : sessions.values()) {
            if (session.getArena() == arena) {
                return session;
            }
        }
        return null;
    }

    Collection<ArenaEditSession> sessions() {
        return sessions.values();
    }

    /** The player's wand selection, created on first use. */
    public Selection selection(Player player) {
        return selections.computeIfAbsent(player.getUniqueId(), ignored -> new Selection());
    }

    Selection existingSelection(UUID uuid) {
        return selections.get(uuid);
    }

    Map<UUID, Selection> selections() {
        return selections;
    }

    void forgetSelection(UUID uuid) {
        selections.remove(uuid);
    }

    /** Ends the session of a quitting player. Their survival state is restored by the caller. */
    public void end(Player player) {
        ArenaEditSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            release(session);
        }
    }

    /**
     * Drops the session: the working copy is discarded and the arena is free again. An arena created for the session and never saved is removed; returns
     * whether it was.
     */
    private boolean release(ArenaEditSession session) {
        sessions.remove(session.getPlayer());
        Arena arena = session.getArena();
        arena.setInUse(false);
        if (session.isCreated() && plugin.getArenas().get(arena.getName()) == arena) {
            try {
                plugin.getArenas().delete(arena);
                return true;
            } catch (java.io.IOException exception) {
                plugin.logSevere("Could not remove unsaved arena " + arena.getName(), exception);
            }
        }
        return false;
    }

    /**
     * Gives back the survival state of a player still marked as editing. A missing stash cannot
     * happen through {@link #enter}; if it does, the creative inventory is wiped rather than
     * kept in survival. A player already restored elsewhere (by the shutdown that restores
     * every stash) is left alone.
     */
    private void restore(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile != null && profile.getState() != ProfileState.ARENA_EDITING) {
            return;
        }
        if (!plugin.getStashes().has(player)) {
            PlayerReset.reset(player, GameMode.SURVIVAL);
        }
        plugin.getStashes().restore(player);
        ArenaTools.removeAll(player);
    }

    void stopTimer() {
        Tasks.cancel(task);
    }

    /** Ends every session and restores its editor. For plugin shutdown. */
    void shutdown() {
        stopTimer();
        for (ArenaEditSession session : new ArrayList<>(sessions.values())) {
            release(session);
            Player player = Bukkit.getPlayer(session.getPlayer());
            if (player != null) {
                try {
                    restore(player);
                } catch (Throwable throwable) {
                    plugin.logSevere("Could not restore arena editor " + player.getName() + " on shutdown.", throwable);
                }
            }
        }
    }

    // ---- save / discard -----------------------------------------------------------------

    /**
     * Writes the working copy to the arena and snapshots its region, like {@code /od arena
     * save}; with {@code thenExit}, leaves edit mode once the blocks are captured. The arena is
     * enabled only when it has a region and both spawns and the enabled toggle is on; what each
     * of its map types still needs is listed.
     */
    public void save(Player player, boolean thenExit) {
        ArenaEditSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            messages().send(player, "arena-edit.not-editing");
            return;
        }
        Arena arena = session.getArena();
        if (plugin.getArenas().get(arena.getName()) != arena) {
            removed(player, session);
            return;
        }
        Cuboid edited = session.getRegion();
        if (edited != null && Bukkit.getWorld(edited.world()) == null) {
            // Without its world the region cannot be snapshotted, and a region saved without a
            // matching snapshot would be restored from the wrong blocks.
            messages().send(player, "arena-edit.world-missing", "world", edited.world());
            return;
        }
        List<String> flat = session.missing("flat");
        session.applyTo(arena);
        session.setCreated(false);
        arena.setEnabled(session.isEnabled() && flat.isEmpty());
        plugin.getArenas().save();
        session.setDirty(false);
        for (String type : session.getTypes()) {
            List<String> missing = session.missing(type);
            if (!missing.isEmpty()) {
                messages().send(player, "arena-edit.save-missing", "type", type, "missing", String.join(", ", missing));
            }
        }

        Cuboid region = arena.getRegion();
        World world = arena.world();
        if (region == null || world == null) {
            messages().send(player, "arena-edit.saved-no-region", "arena", arena.getName());
            if (thenExit) {
                exit(player);
            }
            return;
        }
        String state = arena.isEnabled() ? "enabled" : "disabled";
        plugin.getArenas().saveSnapshot(arena).whenComplete((size, error) -> Tasks.sync(() -> {
            if (error != null) {
                plugin.logSevere("Could not save the snapshot of " + arena.getName(), error);
                messages().send(player, "general.error");
            } else {
                messages().send(player, "arena-edit.saved", "arena", arena.getName(), "blocks", size, "state", state);
            }
        }));
        if (thenExit) {
            exit(player);
        }
    }

    /**
     * Leaves edit mode without saving. With {@code restoreBlocks}, the region is also put back
     * to its last saved snapshot, undoing any building done since.
     */
    public void discard(Player player, boolean restoreBlocks) {
        ArenaEditSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            messages().send(player, "arena-edit.not-editing");
            return;
        }
        exit(player);
        Arena arena = session.getArena();
        if (restoreBlocks && arena.getSnapshot() != null && arena.getRegion() != null
                && plugin.getArenas().get(arena.getName()) == arena) {
            messages().send(player, "arena-edit.restoring-blocks", "arena", arena.getName());
            plugin.getArenas().reset(arena, () -> { });
        }
    }

    /** Ends a session whose arena was deleted while it was being edited. */
    void removed(Player player, ArenaEditSession session) {
        release(session);
        restore(player);
        messages().send(player, "arena-edit.arena-removed", "arena", session.getArena().getName());
    }

    // ---- helpers ------------------------------------------------------------------------

    /** Where an editor is put: the spectator point, between the spawns, or the region's centre. */
    Location viewpoint(ArenaEditSession session) {
        Location spectator = session.point("spectator");
        if (spectator != null) {
            return spectator;
        }
        Location a = session.point("spawn1");
        Location b = session.point("spawn2");
        if (a != null && b != null && a.getWorld().equals(b.getWorld())) {
            Location middle = a.clone().add(b).multiply(0.5);
            middle.setWorld(a.getWorld());
            return middle.add(0, 5, 0);
        }
        if (a != null || b != null) {
            return a != null ? a : b;
        }
        Cuboid region = session.getRegion();
        World world = region == null ? null : Bukkit.getWorld(region.world());
        return world == null ? null : region.centre(world);
    }

    /**
     * Holds the first free stretch of the edit world for an arena with nowhere of its own yet
     * and returns where its editor starts, in the empty air of that stretch. A stretch is free
     * when no saved arena and no other session has a region or location in it. Returns null
     * when the edit world is not loaded.
     */
    private Location claimSlot(ArenaEditSession session) {
        World world = plugin.getArenas().editWorld();
        if (world == null) {
            return null;
        }
        int width = plugin.getMainConfig().editSlotWidth();
        Set<Integer> taken = new HashSet<>();
        for (Arena arena : plugin.getArenas().all()) {
            occupied(taken, world, width, arena.getRegion(), arenaLocations(arena));
        }
        for (ArenaEditSession other : sessions.values()) {
            if (other == session) {
                continue;
            }
            occupied(taken, world, width, other.getSlot(), java.util.Collections.<String>emptyList());
            occupied(taken, world, width, other.getRegion(), other.rawLocations());
        }
        int slot = 0;
        while (taken.contains(slot)) {
            slot++;
        }
        int minX = slot * width;
        session.setSlot(new Cuboid(world.getName(), minX, world.getMinHeight(), -width / 2,
                minX + width - 1, world.getMaxHeight() - 1, width / 2 - 1));
        return new Location(world, (double) slot * width + 0.5, EDIT_HEIGHT, 0.5, -90F, 0F);
    }

    /** Height an editor starts at in a fresh stretch of the edit world. */
    private static final double EDIT_HEIGHT = 100;

    /** Adds the stretches of the edit world a region and set of stored locations reach into. */
    private static void occupied(Set<Integer> taken, World world, int width, Cuboid region, List<String> locations) {
        if (region != null && region.world().equals(world.getName())) {
            for (int slot = Math.floorDiv(region.minX(), width); slot <= Math.floorDiv(region.maxX(), width); slot++) {
                taken.add(slot);
            }
        }
        for (String raw : locations) {
            if (!world.getName().equals(Locations.worldOf(raw))) {
                continue;
            }
            Location location = Locations.read(raw);
            if (location != null) {
                taken.add(Math.floorDiv(location.getBlockX(), width));
            }
        }
    }

    private static List<String> arenaLocations(Arena arena) {
        List<String> out = new ArrayList<>();
        out.add(arena.getPos1());
        out.add(arena.getPos2());
        out.add(arena.getSpawn1());
        out.add(arena.getSpawn2());
        out.add(arena.getSpectator());
        out.addAll(arena.getPoints().values());
        for (String[] corners : arena.getRegionCorners().values()) {
            out.add(corners[0]);
            out.add(corners[1]);
        }
        return out;
    }

    /**
     * Whether the location is inside the region being edited, or, while there is no region yet,
     * inside the stretch of the edit world held for the session.
     */
    static boolean inside(ArenaEditSession session, Location location) {
        if (session.getRegion() != null) {
            return session.getRegion().contains(location);
        }
        return session.getSlot() != null && session.getSlot().contains(location);
    }

    OpenDuels plugin() {
        return plugin;
    }
}
