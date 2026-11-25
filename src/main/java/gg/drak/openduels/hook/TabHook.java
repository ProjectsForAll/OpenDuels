package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Keeps duel spectators (watchers and fighters waiting to respawn) looking like ordinary
 * players in everyone else's tab list, instead of greyed out at the bottom as vanilla shows
 * spectator mode. A player's own view keeps spectator mode, which their client needs.
 *
 * <p>TAB's own spectator fix does this for every spectator on the server. Each viewer's TAB
 * tab list ({@code me.neznamy.tab.shared.platform.TabList}) can instead hide spectator mode
 * for single players through {@code blockSpectator} / {@code unblockSpectator}: it sends the
 * viewer survival mode for that player at once and rewrites later game mode updates. Those
 * methods are internal to TAB rather than part of its API, so they are reached by reflection,
 * and a TAB build that no longer has them turns this hook off with one warning.
 */
final class TabHook implements DuelHook, Listener {
    /** Ticks a joining player's TAB data may take to load before their tab list is touched. */
    private static final long JOIN_DELAY = 40L;

    private final OpenDuels plugin;
    /** Players hidden as spectators in every other player's tab list. */
    private final Set<UUID> hidden = ConcurrentHashMap.newKeySet();
    private Object api;
    private Method getPlayer;
    private Method getTabList;
    private Method block;
    private Method unblock;
    private boolean broken;

    TabHook(OpenDuels plugin) {
        this.plugin = plugin;
        try {
            Class<?> apiClass = Class.forName("me.neznamy.tab.api.TabAPI");
            ClassLoader loader = apiClass.getClassLoader();
            Class<?> tabPlayer = Class.forName("me.neznamy.tab.shared.platform.TabPlayer", false, loader);
            Class<?> tabList = Class.forName("me.neznamy.tab.shared.platform.TabList", false, loader);
            api = apiClass.getMethod("getInstance").invoke(null);
            getPlayer = apiClass.getMethod("getPlayer", UUID.class);
            getTabList = tabPlayer.getMethod("getTabList");
            block = tabList.getMethod("blockSpectator", tabPlayer);
            unblock = tabList.getMethod("unblockSpectator", tabPlayer);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            disable(exception);
        }
    }

    @Override
    public String name() {
        return "TAB";
    }

    private void disable(Throwable cause) {
        if (!broken) {
            broken = true;
            plugin.logWarning("This TAB version has no per-player spectator fix; duel spectators show as spectators in tab ("
                    + cause.getClass().getSimpleName() + ": " + cause.getMessage() + ").");
        }
    }

    /** Fighters only enter spectator mode when they die; {@link #onGameMode} handles that. */
    @Override
    public void suppress(Player player) {
    }

    @Override
    public void release(Player player) {
        later(player);
    }

    /** Whether {@code player} is in spectator mode because of a duel. */
    private boolean duelSpectator(Player player) {
        if (!player.isOnline() || player.getGameMode() != GameMode.SPECTATOR) {
            return false;
        }
        Profile profile = plugin.getProfiles().get(player);
        return profile != null && (profile.getState() == ProfileState.SPECTATING || profile.getState() == ProfileState.MATCH);
    }

    /** Re-checks {@code player} a tick from now, once their game mode and profile state have settled. */
    private void later(Player player) {
        Tasks.later(() -> update(player), 1L);
    }

    private void update(Player player) {
        boolean hide = duelSpectator(player);
        if (hide == hidden.contains(player.getUniqueId())) {
            return;
        }
        if (hide) {
            hidden.add(player.getUniqueId());
        } else {
            hidden.remove(player.getUniqueId());
        }
        Object target = tabPlayer(player.getUniqueId());
        if (target == null) {
            return;
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(player)) {
                apply(viewer, target, hide);
            }
        }
    }

    /** Hides or shows {@code target}'s spectator mode in {@code viewer}'s tab list. */
    private void apply(Player viewer, Object target, boolean hide) {
        if (broken) {
            return;
        }
        Object tabViewer = tabPlayer(viewer.getUniqueId());
        if (tabViewer == null) {
            return;
        }
        try {
            Object list = getTabList.invoke(tabViewer);
            (hide ? block : unblock).invoke(list, target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            disable(exception);
        }
    }

    /** TAB's player object, or null before TAB has loaded them. */
    private Object tabPlayer(UUID uuid) {
        if (broken) {
            return null;
        }
        try {
            return getPlayer.invoke(api, uuid);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            disable(exception);
            return null;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        later(event.getPlayer());
    }

    /** A player joining mid-duel gets every hidden spectator hidden in their own tab list. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player viewer = event.getPlayer();
        Tasks.later(() -> {
            if (!viewer.isOnline()) {
                return;
            }
            for (UUID uuid : hidden) {
                Object target = uuid.equals(viewer.getUniqueId()) ? null : tabPlayer(uuid);
                if (target != null) {
                    apply(viewer, target, true);
                }
            }
            later(viewer);
        }, JOIN_DELAY);
    }

    /** TAB drops a leaving player from every tab list itself. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        hidden.remove(event.getPlayer().getUniqueId());
    }
}
