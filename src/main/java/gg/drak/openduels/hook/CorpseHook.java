package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * The Corpse mod (henkelmax) turns a dead player's drops into a corpse entity on NeoForge
 * hybrid servers (Youer, Mohist, and the like). Kit and copied-inventory items must never
 * become a corpse anyone can loot in survival, so no corpse spawns for players fighting,
 * spectating or editing, or for any death in the instance or edit world. Match drops still
 * fall as items, the way they do without Corpse, and {@code ArenaDrops} tags them as usual.
 *
 * <p>Corpse spawns its corpse from corelib's {@code PlayerDeathEvent}, which corelib (shaded
 * into Corpse as {@code de.maxhenkel.corpse.corelib}) posts from a {@code LivingDropsEvent}
 * listener at {@code LOWEST} priority; it then clears the event's drops. Neither event can be
 * cancelled without side effects: cancelling the drops event drops nothing and leaves corelib's
 * per-player death record behind forever. Instead, for a duel death:
 * <ol>
 *   <li>at {@code LOW}, the drops are taken out of the event, so corelib records and clears
 *       an empty list;</li>
 *   <li>while they are held, any {@code CorpseEntity} joining a level is cancelled (it still
 *       carries the player's equipment, which corelib copies separately);</li>
 *   <li>at {@code LOWEST}, registered long after corelib's listener and so run after it, the
 *       drops go back into the event, and the server spawns them.</li>
 * </ol>
 *
 * <p>None of this is on OpenDuels' compile classpath. NeoForge and Corpse classes are looked
 * up through the server's class loader, which loads the game layer, and the listeners are
 * added to {@code NeoForge.EVENT_BUS} by reflection. The bus outlives the plugin, so
 * {@link #shutdown} unregisters them.
 */
final class CorpseHook implements DuelHook {
    private static final String CORPSE_ENTITY = "de.maxhenkel.corpse.entities.CorpseEntity";
    private static final String NEOFORGE = "net.neoforged.neoforge.common.NeoForge";
    private static final String DROPS_EVENT = "net.neoforged.neoforge.event.entity.living.LivingDropsEvent";
    private static final String JOIN_EVENT = "net.neoforged.neoforge.event.entity.EntityJoinLevelEvent";
    private static final String PRIORITY = "net.neoforged.bus.api.EventPriority";
    private static final String BUS = "net.neoforged.bus.api.IEventBus";

    private final OpenDuels plugin;
    private final Object bus;
    private final Method unregister;
    private final Method dropsEntity;
    private final Method getDrops;
    private final Method joinEntity;
    private final Method setCanceled;
    private final List<Consumer<Object>> listeners = new ArrayList<>();
    /** Drops taken out of a duel death's event until it finishes, by the dead player's id. */
    private final Map<UUID, List<Object>> hidden = new HashMap<>();
    private Method getUUID;

    /**
     * @throws ClassNotFoundException when the server is not NeoForge-based or Corpse is not
     *     installed; the hook then simply does not exist
     */
    CorpseHook(OpenDuels plugin) throws ReflectiveOperationException {
        this.plugin = plugin;
        find(CORPSE_ENTITY);
        Class<?> drops = find(DROPS_EVENT);
        Class<?> join = find(JOIN_EVENT);
        Class<?> priority = find(PRIORITY);
        Class<?> busType = find(BUS);
        this.bus = find(NEOFORGE).getField("EVENT_BUS").get(null);
        this.unregister = busType.getMethod("unregister", Object.class);
        this.dropsEntity = drops.getMethod("getEntity");
        this.getDrops = drops.getMethod("getDrops");
        this.joinEntity = join.getMethod("getEntity");
        this.setCanceled = join.getMethod("setCanceled", boolean.class);
        Method addListener = busType.getMethod("addListener", priority, boolean.class, Class.class, Consumer.class);
        listen(addListener, priority, "LOW", false, drops, this::hide);
        listen(addListener, priority, "HIGHEST", false, join, this::onJoin);
        listen(addListener, priority, "LOWEST", true, drops, this::restore);
    }

    @Override
    public String name() {
        return "Corpse";
    }

    /** Finds a game-layer class through the server's loader, falling back to the thread's. */
    private static Class<?> find(String name) throws ClassNotFoundException {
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

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private void listen(Method addListener, Class<?> priority, String level, boolean receiveCanceled,
            Class<?> event, Consumer<Object> handler) throws ReflectiveOperationException {
        Consumer<Object> guarded = fired -> {
            if (!plugin.isEnabled()) {
                return;
            }
            try {
                handler.accept(fired);
            } catch (RuntimeException | LinkageError exception) {
                // Anything thrown here would break death handling for every player.
                plugin.logSevere("Could not check a Corpse death.", exception);
            }
        };
        addListener.invoke(bus, Enum.valueOf((Class) priority, level), receiveCanceled, event, guarded);
        listeners.add(guarded);
    }

    private void hide(Object event) {
        UUID id = uuid(invoke(dropsEntity, event));
        Player player = id == null ? null : Bukkit.getPlayer(id);
        if (player == null || !(inDuels(player) || duelWorld(player.getWorld()))) {
            return;
        }
        Collection<Object> drops = drops(event);
        hidden.put(id, new ArrayList<>(drops));
        drops.clear();
        // An event aborted by a throwing listener never reaches restore; this ends the window.
        Tasks.later(() -> hidden.remove(id), 1L);
    }

    private void onJoin(Object event) {
        if (hidden.isEmpty()) {
            return;
        }
        Object entity = invoke(joinEntity, event);
        if (entity != null && entity.getClass().getName().equals(CORPSE_ENTITY)) {
            invoke(setCanceled, event, true);
        }
    }

    private void restore(Object event) {
        if (hidden.isEmpty()) {
            return;
        }
        UUID id = uuid(invoke(dropsEntity, event));
        List<Object> held = id == null ? null : hidden.remove(id);
        if (held != null) {
            drops(event).addAll(held);
        }
    }

    @SuppressWarnings("unchecked")
    private Collection<Object> drops(Object event) {
        return (Collection<Object>) invoke(getDrops, event);
    }

    private UUID uuid(Object entity) {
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

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not call " + method.getName(), exception);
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
        // Corpses are checked per death; nothing is switched off for the match.
    }

    @Override
    public void release(Player player) {
    }

    @Override
    public void shutdown() {
        for (Consumer<Object> listener : listeners) {
            try {
                unregister.invoke(bus, listener);
            } catch (ReflectiveOperationException | RuntimeException exception) {
                plugin.logSevere("Could not unregister a Corpse listener.", exception);
            }
        }
        listeners.clear();
        hidden.clear();
    }
}
