package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;

/**
 * Listens on {@code NeoForge.EVENT_BUS} by reflection, for hooks into NeoForge mods on hybrid
 * servers (Youer, Mohist, and the like). Mod and NeoForge classes are not on OpenDuels'
 * compile classpath; they are found through the server's class loader, which loads the game
 * layer. The bus outlives the plugin, so {@link #shutdown} unregisters every listener.
 *
 * <p>Every listener is guarded: nothing it throws reaches the bus, where it would break the
 * event (often a death) for every player.
 */
final class NeoForgeBus {
    private static final String NEOFORGE = "net.neoforged.neoforge.common.NeoForge";
    private static final String PRIORITY = "net.neoforged.bus.api.EventPriority";
    private static final String BUS = "net.neoforged.bus.api.IEventBus";

    private final OpenDuels plugin;
    private final String owner;
    private final Object bus;
    private final Class<?> priority;
    private final Method addListener;
    private final Method unregister;
    private final List<Consumer<Object>> listeners = new ArrayList<>();
    private Method getUUID;

    /** @throws ClassNotFoundException when the server is not NeoForge-based */
    NeoForgeBus(OpenDuels plugin, String owner) throws ReflectiveOperationException {
        this.plugin = plugin;
        this.owner = owner;
        this.priority = find(PRIORITY);
        Class<?> busType = find(BUS);
        this.bus = find(NEOFORGE).getField("EVENT_BUS").get(null);
        this.addListener = busType.getMethod("addListener", priority, boolean.class, Class.class, Consumer.class);
        this.unregister = busType.getMethod("unregister", Object.class);
    }

    /** Finds a game-layer class through the server's loader, falling back to the thread's. */
    static Class<?> find(String name) throws ClassNotFoundException {
        ClassNotFoundException missing = null;
        for (ClassLoader loader : new ClassLoader[] {
                Bukkit.getServer().getClass().getClassLoader(), Thread.currentThread().getContextClassLoader() }) {
            if (loader == null) {
                continue;
            }
            try {
                return Class.forName(name, false, loader);
            } catch (ClassNotFoundException exception) {
                missing = exception;
            }
        }
        throw missing != null ? missing : new ClassNotFoundException(name);
    }

    /** Adds {@code handler} for {@code event} at a NeoForge {@code EventPriority} name. */
    @SuppressWarnings({ "unchecked", "rawtypes" })
    void listen(Class<?> event, String level, boolean receiveCanceled, Consumer<Object> handler)
            throws ReflectiveOperationException {
        Consumer<Object> guarded = fired -> {
            if (!plugin.isEnabled()) {
                return;
            }
            try {
                handler.accept(fired);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not handle a " + owner + " event.", exception);
            }
        };
        addListener.invoke(bus, Enum.valueOf((Class) priority, level), receiveCanceled, event, guarded);
        listeners.add(guarded);
    }

    void shutdown() {
        for (Consumer<Object> listener : listeners) {
            try {
                unregister.invoke(bus, listener);
            } catch (ReflectiveOperationException | RuntimeException exception) {
                plugin.logSevere("Could not unregister a " + owner + " listener.", exception);
            }
        }
        listeners.clear();
    }

    /** A Minecraft entity's id; 26.x runs unobfuscated, so {@code getUUID} keeps its name. */
    UUID uuid(Object entity) {
        if (entity == null) {
            return null;
        }
        if (getUUID == null) {
            try {
                getUUID = entity.getClass().getMethod("getUUID");
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Minecraft entities have no getUUID()", exception);
            }
        }
        Object id = invoke(getUUID, entity);
        return id instanceof UUID ? (UUID) id : null;
    }

    /** The online player a Minecraft entity is, or null. */
    Player player(Object entity) {
        UUID id = uuid(entity);
        return id == null ? null : Bukkit.getPlayer(id);
    }

    static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not call " + method.getName(), exception);
        }
    }

    /**
     * Fighting, spectating or in an editor, or standing in the instance or edit world: the
     * players whose deaths must leave nothing behind for survival.
     */
    boolean inDuels(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile != null && profile.getState() != ProfileState.FREE && profile.getState() != ProfileState.QUEUED) {
            return true;
        }
        World world = player.getWorld();
        return world != null && (plugin.getArenas().instances().isInstanceWorld(world)
                || world.equals(plugin.getArenas().editWorld()));
    }
}
