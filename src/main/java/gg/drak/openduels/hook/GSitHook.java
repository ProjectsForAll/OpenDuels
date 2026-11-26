package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.plugin.Plugin;

/**
 * GSit's (or GSitPro's, which shares its API) sitting, posing, crawling and sitting on
 * other players are off for players fighting, spectating or editing. A seat or pose is an entity the player rides, which would let them
 * dodge hits and knockback, carry an opponent on their head, or lie in an arena edit.
 *
 * <p>GSit is not on OpenDuels' compile classpath. Its {@code Pre*} events are cancellable
 * {@link PlayerEvent}s or {@link EntityEvent}s, so they are looked up through GSit's class
 * loader and listened to with {@code registerEvent}; the player comes from the Bukkit
 * superclass. A sit on another player is cancelled when either player is in a duel.
 * {@link #suppress} gets a fighter out of anything they were already sitting, posing or
 * crawling in through {@code GSitAPI}.
 */
final class GSitHook implements DuelHook {
    private static final String API = "dev.geco.gsit.api.";
    private static final String[] EVENTS = {
            "PreEntitySitEvent", "PrePlayerPoseEvent", "PrePlayerCrawlEvent", "PrePlayerPlayerSitEvent"
    };

    private final OpenDuels plugin;
    private final String name;
    /** {@code PrePlayerPlayerSitEvent.getTarget()}, or null when GSit has no such event. */
    private Method getTarget;
    private final List<Consumer<Player>> stops = new ArrayList<>();

    GSitHook(OpenDuels plugin, Plugin gSit) throws ReflectiveOperationException {
        this.plugin = plugin;
        this.name = gSit.getName();
        ClassLoader loader = gSit.getClass().getClassLoader();
        Listener owner = new Listener() { };
        int registered = 0;
        for (String eventName : EVENTS) {
            Class<? extends Event> event;
            try {
                event = Class.forName(API + "event." + eventName, true, loader).asSubclass(Event.class);
            } catch (ClassNotFoundException missing) {
                continue;
            }
            if (eventName.equals("PrePlayerPlayerSitEvent")) {
                getTarget = event.getMethod("getTarget");
            }
            Bukkit.getPluginManager().registerEvent(event, owner, EventPriority.HIGHEST,
                    (listener, fired) -> onEvent(event, fired), plugin, true);
            registered++;
        }
        if (registered == 0) {
            throw new ClassNotFoundException(API + "event.PreEntitySitEvent");
        }
        loadStops(loader);
    }

    @Override
    public String name() {
        return name;
    }

    private void onEvent(Class<? extends Event> type, Event event) {
        if (!type.isInstance(event) || !(event instanceof Cancellable)) {
            return;
        }
        Entity entity = event instanceof PlayerEvent ? ((PlayerEvent) event).getPlayer()
                : event instanceof EntityEvent ? ((EntityEvent) event).getEntity() : null;
        boolean cancel = entity instanceof Player && inDuels((Player) entity);
        if (!cancel && getTarget != null && getTarget.getDeclaringClass().isInstance(event)) {
            try {
                Object target = getTarget.invoke(event);
                cancel = target instanceof Player && inDuels((Player) target);
            } catch (ReflectiveOperationException | RuntimeException exception) {
                plugin.logSevere("Could not check a " + name + " player sit.", exception);
            }
        }
        if (cancel) {
            ((Cancellable) event).setCancelled(true);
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

    /**
     * Binds each {@code GSitAPI} call that ends a seat, pose, crawl or player sit. A call this
     * GSit version lacks is left out; the events still keep new ones from starting.
     */
    private void loadStops(ClassLoader loader) {
        try {
            Class<?> api = Class.forName(API + "GSitAPI", true, loader);
            Class<?> reasons = Class.forName("dev.geco.gsit.model.StopReason", true, loader);
            Object reason = enumValue(reasons, "PLUGIN");
            addStop(api, reasons, reason, "getSeatByEntity", LivingEntity.class, "removeSeat", "dev.geco.gsit.model.Seat", loader);
            addStop(api, reasons, reason, "getPoseByPlayer", Player.class, "removePose", "dev.geco.gsit.model.Pose", loader);
            addStop(api, reasons, reason, "getCrawlByPlayer", Player.class, "stopCrawl", "dev.geco.gsit.model.Crawl", loader);
            Method stopPlayerSit = api.getMethod("stopPlayerSit", Player.class, reasons);
            stops.add(player -> invoke(stopPlayerSit, player, reason));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.logWarning(name + "'s API could not be bound; players already sitting when a match starts stay seated.");
        }
    }

    private void addStop(Class<?> api, Class<?> reasons, Object reason, String find, Class<?> param,
                         String remove, String model, ClassLoader loader) {
        try {
            Method lookup = api.getMethod(find, param);
            Method end = api.getMethod(remove, Class.forName(model, true, loader), reasons);
            stops.add(player -> {
                Object held = invoke(lookup, player);
                if (held != null) {
                    invoke(end, held, reason);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Older GSit builds lack some of these; the matching Pre* event still blocks new ones.
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object enumValue(Class<?> type, String name) {
        return Enum.valueOf((Class) type, name);
    }

    private static Object invoke(Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("GSitAPI." + method.getName() + " failed", exception);
        }
    }

    @Override
    public void suppress(Player player) {
        for (Consumer<Player> stop : stops) {
            stop.accept(player);
        }
    }

    @Override
    public void release(Player player) {
        // Nothing is switched off per player; the events check the player's state each time.
    }
}
