package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.plugin.PluginManager;

/**
 * Keeps other plugins' player features out of duels. Fighters are {@link #suppress suppressed}
 * when their match starts and {@link #release released} when their survival state is restored.
 *
 * <p>Only fighters are suppressed: spectators are in spectator mode, which needs flight and
 * which neither mcMMO nor FlyingAllowed acts on. The TAB hook follows game mode changes
 * itself, so duel spectators never show as spectators in other players' tab lists.
 *
 * <p>Nothing suppressed here needs to survive a restart. Permission attachments end with the
 * player's session, mcMMO forgets ability and god mode on quit, and walk and fly speed are
 * saved in the stash itself, so a crash leaves nothing behind that a later join would miss.
 *
 * <p>Some hooks only act per event: AxGraves, GSit and Corpse (a NeoForge mod on hybrid
 * servers) are stopped from spawning graves, seats or corpses for players in a duel. Hooks can
 * also keep player state outside the vanilla inventory (Curios' slots, Pehkui's scales, Origins' origins) in the stash, empty it
 * with every reset, and copy it for current-inventory duels.
 *
 * <p>OpenDonut needs no hook: it reads OpenDuels' player states itself and ignores god mode,
 * staff flight, combat tags, pacifism and double jump for players in a duel.
 */
public final class HookService implements Listener {
    /** Vanilla defaults; a kit fight is played at the speeds every player starts with. */
    private static final float WALK_SPEED = 0.2F;
    private static final float FLY_SPEED = 0.1F;

    private final OpenDuels plugin;
    private final List<DuelHook> hooks = new ArrayList<>();

    public HookService(OpenDuels plugin) {
        this.plugin = plugin;
        PluginManager plugins = Bukkit.getPluginManager();
        if (plugins.isPluginEnabled("mcMMO")) {
            add(new McMMOHook(plugin));
        }
        if (plugins.isPluginEnabled("FlyingAllowed")) {
            add(new FlyingAllowedHook(plugin, plugins.getPlugin("FlyingAllowed")));
        }
        if (plugins.isPluginEnabled("TAB")) {
            add(new TabHook(plugin));
        }
        if (plugins.isPluginEnabled("GeneralPVP")) {
            add(new GeneralPvpHook(plugin, plugins.getPlugin("GeneralPVP")));
        }
        if (plugins.isPluginEnabled("xMarriage")) {
            add(new XMarriageHook(plugin, plugins.getPlugin("xMarriage")));
        }
        if (plugins.isPluginEnabled("AxGraves")) {
            try {
                hooks.add(new AxGravesHook(plugin, plugins.getPlugin("AxGraves")));
                plugin.logInfo("Hooked into AxGraves: no graves spawn for players in a duel or editor.");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not hook into AxGraves; graves may spawn in duels.", exception);
            }
        }
        // GSitPro is the premium build of GSit: a different plugin name over the same
        // dev.geco.gsit API and events, so one hook serves both.
        for (String gSit : new String[] { "GSit", "GSitPro" }) {
            if (!plugins.isPluginEnabled(gSit)) {
                continue;
            }
            try {
                hooks.add(new GSitHook(plugin, plugins.getPlugin(gSit)));
                plugin.logInfo("Hooked into " + gSit + ": no sitting, posing or crawling for players in a duel or editor.");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not hook into " + gSit + "; players may sit in duels.", exception);
            }
        }
        // Corpse and Curios are NeoForge mods, not plugins: their hooks find them, and
        // NeoForge, by class, and do not exist when a class is missing.
        try {
            hooks.add(new CorpseHook(plugin));
            plugin.logInfo("Hooked into Corpse: no corpses spawn for players in a duel or editor.");
        } catch (ClassNotFoundException absent) {
            // Not a NeoForge server, or Corpse is not installed.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not hook into Corpse; corpses may spawn in duels.", exception);
        }
        try {
            hooks.add(new CuriosHook(plugin));
            plugin.logInfo("Hooked into Curios: curios are stashed and only current-inventory duels keep them.");
        } catch (ClassNotFoundException absent) {
            // Not a NeoForge server, or Curios is not installed.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not hook into Curios; curios stay equipped in duels.", exception);
        }
        // Neo Origins, the NeoForge port of Origins, found by its API class.
        try {
            hooks.add(new OriginsHook(plugin));
            plugin.logInfo("Hooked into Origins: origins are stashed and only current-inventory duels keep them.");
        } catch (ClassNotFoundException absent) {
            // Neo Origins is not installed.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not hook into Origins; origin powers stay on in duels.", exception);
        }
        // Pehkui is a mod too (Fabric, Forge or NeoForge), found by its API classes.
        try {
            hooks.add(new PehkuiHook(plugin));
            plugin.logInfo("Hooked into Pehkui: scales are stashed and set to normal in duels.");
        } catch (ClassNotFoundException absent) {
            // Pehkui is not installed.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not hook into Pehkui; Pehkui scales stay as they are in duels.", exception);
        }
        plugin.registerListener(this);
    }

    private void add(DuelHook hook) {
        hooks.add(hook);
        if (hook instanceof Listener) {
            plugin.registerListener((Listener) hook);
        }
        plugin.logInfo("Hooked into " + hook.name() + ": its features are off for players in a duel.");
    }

    /** Cleans the items about to be stashed for a match, spectating or a kit editor. */
    public void beforeStash(Player player) {
        for (DuelHook hook : hooks) {
            try {
                hook.beforeStash(player);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not prepare " + player.getName() + "'s items for " + hook.name() + ".", exception);
            }
        }
    }

    /** Puts a fighter on even terms before their first round. */
    public void suppress(Player player) {
        player.setWalkSpeed(WALK_SPEED);
        player.setFlySpeed(FLY_SPEED);
        for (DuelHook hook : hooks) {
            try {
                hook.suppress(player);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not switch off " + hook.name() + " for " + player.getName() + ".", exception);
            }
        }
    }

    /** Gives back whatever {@link #suppress} took. Safe to call for any player, any number of times. */
    public void release(Player player) {
        for (DuelHook hook : hooks) {
            try {
                hook.release(player);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not switch " + hook.name() + " back on for " + player.getName() + ".", exception);
            }
        }
    }

    /**
     * Adds every hook's extra player state to a stash about to be written. Throws when any
     * fails, so the stash is not written and the player is left untouched.
     */
    public void save(Player player, YamlConfiguration stash) {
        for (DuelHook hook : hooks) {
            hook.save(player, stash);
        }
    }

    /** Empties every hook's extra player state, alongside the inventory. */
    public void reset(Player player) {
        for (DuelHook hook : hooks) {
            try {
                hook.reset(player);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not clear " + player.getName() + "'s " + hook.name() + " items.", exception);
            }
        }
    }

    /** Restores every hook's extra player state from a stash. Throws when any fails, so the stash is kept. */
    public void load(Player player, YamlConfiguration stash) {
        for (DuelHook hook : hooks) {
            hook.load(player, stash);
        }
    }

    /** Copies every hook's extra player state for a current-inventory duel. */
    public Map<String, Object> capture(Player player) {
        Map<String, Object> captured = new HashMap<>();
        for (DuelHook hook : hooks) {
            try {
                Object state = hook.capture(player);
                if (state != null) {
                    captured.put(hook.name(), state);
                }
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not copy " + player.getName() + "'s " + hook.name() + " items.", exception);
            }
        }
        return captured;
    }

    /** Gives a fighter the state {@link #capture} copied. */
    public void equip(Player player, Map<String, Object> captured) {
        if (captured == null || captured.isEmpty()) {
            return;
        }
        for (DuelHook hook : hooks) {
            Object state = captured.get(hook.name());
            if (state == null) {
                continue;
            }
            try {
                hook.equip(player, state);
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not give " + player.getName() + " their " + hook.name() + " items.", exception);
            }
        }
    }

    /** Removes every hook's registrations outside Bukkit, which Bukkit does not clean up. */
    public void shutdown() {
        for (DuelHook hook : hooks) {
            try {
                hook.shutdown();
            } catch (RuntimeException | LinkageError exception) {
                plugin.logSevere("Could not shut down the " + hook.name() + " hook.", exception);
            }
        }
    }

    /**
     * Fighters never fly, whichever plugin granted it: OpenDuels gives no mode flight, and the
     * stash puts the player's own flight back afterwards.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFly(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        if (!event.isFlying() || plugin.getMatches().fighting(player) == null) {
            return;
        }
        if (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE) {
            event.setCancelled(true);
            player.setAllowFlight(false);
        }
    }

    /** A player who quits dead is not restored until they rejoin; their hooks end now. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        release(event.getPlayer());
    }
}
