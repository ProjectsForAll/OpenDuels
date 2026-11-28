package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.util.Tasks;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
 * <p>The listeners go on {@code NeoForge.EVENT_BUS} through {@link NeoForgeBus}.
 */
final class CorpseHook implements DuelHook {
    private static final String CORPSE_ENTITY = "de.maxhenkel.corpse.entities.CorpseEntity";
    private static final String DROPS_EVENT = "net.neoforged.neoforge.event.entity.living.LivingDropsEvent";
    private static final String JOIN_EVENT = "net.neoforged.neoforge.event.entity.EntityJoinLevelEvent";

    private final NeoForgeBus bus;
    private final Method dropsEntity;
    private final Method getDrops;
    private final Method joinEntity;
    private final Method setCanceled;
    /** Drops taken out of a duel death's event until it finishes, by the dead player's id. */
    private final Map<UUID, List<Object>> hidden = new HashMap<>();

    /**
     * @throws ClassNotFoundException when the server is not NeoForge-based or Corpse is not
     *     installed; the hook then simply does not exist
     */
    CorpseHook(OpenDuels plugin) throws ReflectiveOperationException {
        NeoForgeBus.find(CORPSE_ENTITY);
        this.bus = new NeoForgeBus(plugin, "Corpse");
        Class<?> drops = NeoForgeBus.find(DROPS_EVENT);
        Class<?> join = NeoForgeBus.find(JOIN_EVENT);
        this.dropsEntity = drops.getMethod("getEntity");
        this.getDrops = drops.getMethod("getDrops");
        this.joinEntity = join.getMethod("getEntity");
        this.setCanceled = join.getMethod("setCanceled", boolean.class);
        try {
            bus.listen(drops, "LOW", false, this::hide);
            bus.listen(join, "HIGHEST", false, this::onJoin);
            bus.listen(drops, "LOWEST", true, this::restore);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            bus.shutdown();
            throw exception;
        }
    }

    @Override
    public String name() {
        return "Corpse";
    }

    private void hide(Object event) {
        Player player = bus.player(NeoForgeBus.invoke(dropsEntity, event));
        if (player == null || !bus.inDuels(player)) {
            return;
        }
        UUID id = player.getUniqueId();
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
        Object entity = NeoForgeBus.invoke(joinEntity, event);
        if (entity != null && entity.getClass().getName().equals(CORPSE_ENTITY)) {
            NeoForgeBus.invoke(setCanceled, event, true);
        }
    }

    private void restore(Object event) {
        if (hidden.isEmpty()) {
            return;
        }
        UUID id = bus.uuid(NeoForgeBus.invoke(dropsEntity, event));
        List<Object> held = id == null ? null : hidden.remove(id);
        if (held != null) {
            drops(event).addAll(held);
        }
    }

    @SuppressWarnings("unchecked")
    private Collection<Object> drops(Object event) {
        return (Collection<Object>) NeoForgeBus.invoke(getDrops, event);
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
        bus.shutdown();
        hidden.clear();
    }
}
