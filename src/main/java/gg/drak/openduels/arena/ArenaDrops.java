package gg.drak.openduels.arena;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.util.Tasks;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Tracks items dropped during a match so the arena reset removes them wherever they landed.
 *
 * <p>Every item that spawns inside an in-use arena, that a fighter throws, or that falls from a
 * fighter's death is tagged with the arena and the match's token. A reset removes every loaded
 * item with that arena's tag, not only those inside the region box, and items in chunks that
 * were unloaded at the time are removed as soon as the chunk loads with a stale token.
 */
public final class ArenaDrops implements Listener {
    /** Death drops spawn within this distance of the body. */
    private static final double DEATH_RADIUS_SQUARED = 4.0 * 4.0;

    private final OpenDuels plugin;
    private final NamespacedKey key;
    /** Arena key → token of the match it currently hosts. */
    private final Map<String, String> tokens = new ConcurrentHashMap<>();

    /** Arena and body location of a fighter dying this tick; their drops spawn right after the event. */
    private Arena dyingArena;
    private Location dyingAt;

    public ArenaDrops(OpenDuels plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "match-drop");
    }

    private static String arenaKey(Arena arena) {
        return arena.getName().toLowerCase(Locale.ROOT);
    }

    /** Starts a new match token for {@code arena}; items tagged by earlier matches become stale. */
    public void begin(Arena arena) {
        tokens.put(arenaKey(arena), UUID.randomUUID().toString());
    }

    private void tag(Item item, Arena arena) {
        String token = tokens.get(arenaKey(arena));
        if (token != null) {
            item.getPersistentDataContainer().set(key, PersistentDataType.STRING, arenaKey(arena) + "/" + token);
        }
    }

    /** The arena key a tagged item belongs to, or null for an untagged item. */
    private String arenaOf(Item item) {
        String value = item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (value == null) {
            return null;
        }
        int slash = value.indexOf('/');
        return slash < 0 ? value : value.substring(0, slash);
    }

    /** Whether a tagged item belongs to a match that is no longer running. */
    private boolean stale(Item item) {
        String value = item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
        if (value == null) {
            return false;
        }
        String arenaKey = arenaOf(item);
        Arena arena = plugin.getArenas().getAny(arenaKey);
        String token = tokens.get(arenaKey);
        return arena == null || !arena.isInUse() || token == null || !value.equals(arenaKey + "/" + token);
    }

    /** Removes every loaded item tagged with {@code arena}, wherever it lies in the arena's world. */
    public void clear(Arena arena) {
        World world = arena.world();
        if (world == null) {
            return;
        }
        String arenaKey = arenaKey(arena);
        for (Item item : world.getEntitiesByClass(Item.class)) {
            if (arenaKey.equals(arenaOf(item))) {
                item.remove();
            }
        }
    }

    // ---- tagging ------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(ItemSpawnEvent event) {
        Item item = event.getEntity();
        Arena arena = plugin.getArenas().activeAt(item.getLocation());
        if (arena == null && dyingArena != null && dyingAt != null
                && dyingAt.getWorld() == item.getWorld() && dyingAt.distanceSquared(item.getLocation()) <= DEATH_RADIUS_SQUARED) {
            arena = dyingArena;
        }
        if (arena != null) {
            tag(item, arena);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Match match = plugin.getMatches().fighting(event.getPlayer());
        if (match != null) {
            tag(event.getItemDrop(), match.getArena());
        }
    }

    /** Remembers the body so drops that fall outside the region are still tagged. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Match match = plugin.getMatches().fighting(player);
        if (match == null) {
            return;
        }
        dyingArena = match.getArena();
        dyingAt = player.getLocation();
        Tasks.later(() -> {
            dyingArena = null;
            dyingAt = null;
        }, 1L);
    }

    // ---- stale drops --------------------------------------------------------------------

    /** Items left in chunks that were unloaded during the reset are removed when they load. */
    @EventHandler
    public void onLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof Item && stale((Item) entity)) {
                entity.remove();
            }
        }
    }
}
