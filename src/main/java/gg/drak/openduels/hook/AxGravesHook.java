package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import java.lang.reflect.Method;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/**
 * AxGraves turns a dead player's items into a grave. Kit and copied-inventory items must
 * never become a grave anyone can loot in survival, and arena copies are wiped anyway, so
 * every grave is cancelled for players fighting, spectating or editing, and for any death
 * in the instance or edit world.
 *
 * <p>AxGraves is not on OpenDuels' compile classpath, so its {@code GravePreSpawnEvent}
 * (cancellable, fired on the main thread with the player and grave location) is looked up
 * through AxGraves' own class loader and listened to with {@code registerEvent}.
 */
final class AxGravesHook implements DuelHook {
    private static final String EVENT = "com.artillexstudios.axgraves.api.events.GravePreSpawnEvent";

    private final OpenDuels plugin;
    private final Method getPlayer;
    private final Method getLocation;

    AxGravesHook(OpenDuels plugin, Plugin axGraves) throws ReflectiveOperationException {
        this.plugin = plugin;
        Class<? extends Event> event = Class.forName(EVENT, true, axGraves.getClass().getClassLoader()).asSubclass(Event.class);
        this.getPlayer = event.getMethod("getPlayer");
        this.getLocation = event.getMethod("getLocation");
        Bukkit.getPluginManager().registerEvent(event, new Listener() { }, EventPriority.HIGHEST,
                (listener, fired) -> onGrave(fired), plugin, true);
    }

    @Override
    public String name() {
        return "AxGraves";
    }

    private void onGrave(Event event) {
        if (!(event instanceof Cancellable) || !getPlayer.getDeclaringClass().isInstance(event)) {
            return;
        }
        try {
            Object player = getPlayer.invoke(event);
            Object location = getLocation.invoke(event);
            if ((player instanceof Player && inDuels((Player) player))
                    || (location instanceof Location && duelWorld(((Location) location).getWorld()))) {
                ((Cancellable) event).setCancelled(true);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            plugin.logSevere("Could not check an AxGraves grave.", exception);
        }
    }

    /** Fighting, spectating, or in either kit editor or the arena editor. */
    private boolean inDuels(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null) {
            return false;
        }
        ProfileState state = profile.getState();
        return state != ProfileState.FREE && state != ProfileState.QUEUED;
    }

    private boolean duelWorld(World world) {
        return world != null && (plugin.getArenas().instances().isInstanceWorld(world)
                || world.equals(plugin.getArenas().editWorld()));
    }

    @Override
    public void suppress(Player player) {
        // Graves are checked per death; nothing is switched off for the match.
    }

    @Override
    public void release(Player player) {
    }
}
