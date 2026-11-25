package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.storage.PlayerStats;
import gg.drak.openduels.util.Tasks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Online players' profiles. Stored data is loaded during the async pre-login so it is
 * ready at join; a player whose data failed to load can still play, but nothing of theirs
 * is saved (see {@link Profile#isLoaded()}).
 */
public final class ProfileService implements Listener {
    private final OpenDuels plugin;
    private final Map<UUID, Profile> online = new ConcurrentHashMap<>();
    private final Map<UUID, Profile> preloaded = new ConcurrentHashMap<>();

    public ProfileService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    public Profile get(Player player) {
        return player == null ? null : online.get(player.getUniqueId());
    }

    public Profile get(UUID uuid) {
        return uuid == null ? null : online.get(uuid);
    }

    // ---- loading ------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED || !plugin.getData().isAvailable()) {
            return;
        }
        Profile profile = new Profile(event.getUniqueId(), event.getName());
        try {
            load(profile).get(10, TimeUnit.SECONDS);
            preloaded.put(profile.getUuid(), profile);
        } catch (Exception exception) {
            plugin.logWarning("Could not load data for " + event.getName() + "; it will not be saved this session.");
        }
    }

    /** Fills {@code profile} from storage on the storage thread and marks it loaded. */
    private CompletableFuture<Profile> load(Profile profile) {
        int elo = plugin.getMainConfig().defaultElo();
        return plugin.getData().supply(storage -> {
            Map<String, PlayerStats> stats = storage.loadStats(profile.getUuid(), elo);
            Map<String, Layout> layouts = storage.loadLayouts(profile.getUuid());
            List<CustomKit> kits = storage.loadCustomKits(profile.getUuid());
            List<SettingsPreset> presets = storage.loadPresets(profile.getUuid());
            profile.getStats().putAll(stats);
            profile.getLayouts().putAll(layouts);
            profile.getCustomKits().addAll(kits);
            profile.getPresets().addAll(presets);
            profile.setLoaded(true);
            return profile;
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Profile profile = preloaded.remove(player.getUniqueId());
        if (profile == null) {
            profile = new Profile(player.getUniqueId(), player.getName());
            loadLate(profile);
        }
        profile.setName(player.getName());
        online.put(player.getUniqueId(), profile);
        plugin.getStashes().recover(player);
    }

    /** Loads a profile that missed pre-login (a reload, or a slow pre-login) in the background. */
    private void loadLate(Profile profile) {
        if (!plugin.getData().isAvailable()) {
            return;
        }
        Profile staging = new Profile(profile.getUuid(), profile.getName());
        load(staging).thenAccept(loaded -> Tasks.sync(() -> {
            profile.getStats().putAll(loaded.getStats());
            profile.getLayouts().putAll(loaded.getLayouts());
            profile.getCustomKits().addAll(loaded.getCustomKits());
            profile.getPresets().addAll(loaded.getPresets());
            profile.setLoaded(true);
        }));
    }

    /** Creates profiles for players already online, for when the plugin enables mid-session. */
    public void loadOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Profile profile = new Profile(player.getUniqueId(), player.getName());
            online.put(player.getUniqueId(), profile);
            loadLate(profile);
            plugin.getStashes().recover(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Profile profile = online.get(player.getUniqueId());
        if (profile != null) {
            leaveEverything(player, profile);
        }
        online.remove(player.getUniqueId());
        preloaded.remove(player.getUniqueId());
    }

    /**
     * Forfeits any match and leaves any queue, spectating session, editor, arena editor or duel request,
     * then gives back the player's survival state.
     */
    private void leaveEverything(Player player, Profile profile) {
        Match match = profile.getMatch();
        switch (profile.getState()) {
            case MATCH: {
                if (match != null) {
                    match.forfeit(player);
                }
                break;
            }
            case SPECTATING: {
                if (match != null) {
                    match.removeSpectator(player);
                }
                break;
            }
            case QUEUED:
                plugin.getQueues().leave(player, false);
                break;
            case EDITING:
                plugin.getEditors().leave(player);
                break;
            case ARENA_EDITING:
                plugin.getArenaEditor().end(player);
                break;
            default:
                break;
        }
        plugin.getDuels().clear(player);
        profile.clearActivity();
        // Player data is saved straight after quitting, so survival items go back now. A dead
        // player cannot be respawned mid-quit; their stash stays on disk and applies on join.
        if (!player.isDead()) {
            plugin.getStashes().restore(player);
        }
    }

    // ---- saving -------------------------------------------------------------------------

    /** Queues copies of {@code rows} for saving, so later changes on the main thread cannot race the write. */
    public void saveStats(Profile profile, List<PlayerStats> rows) {
        if (!profile.isLoaded()) {
            return;
        }
        List<PlayerStats> copies = new ArrayList<>();
        for (PlayerStats row : rows) {
            PlayerStats copy = new PlayerStats(row.getUuid(), row.getMode(), row.getName(), row.getElo());
            copy.setWins(row.getWins());
            copy.setLosses(row.getLosses());
            copy.setKills(row.getKills());
            copy.setDeaths(row.getDeaths());
            copy.setStreak(row.getStreak());
            copy.setBestStreak(row.getBestStreak());
            copy.setRankedPlayed(row.getRankedPlayed());
            copies.add(copy);
        }
        plugin.getData().run(storage -> {
            for (PlayerStats copy : copies) {
                storage.saveStats(copy);
            }
        });
    }

    public void saveLayout(Profile profile, String mode, Layout layout) {
        profile.getLayouts().put(mode, layout);
        if (profile.isLoaded()) {
            plugin.getData().run(storage -> storage.saveLayout(profile.getUuid(), mode, layout));
        }
    }

    public void deleteLayout(Profile profile, String mode) {
        profile.getLayouts().remove(mode);
        if (profile.isLoaded()) {
            plugin.getData().run(storage -> storage.deleteLayout(profile.getUuid(), mode));
        }
    }

    /** Puts {@code kit} in its slot, replacing whatever was there, and saves a copy of it. */
    public void saveCustomKit(Profile profile, CustomKit kit) {
        CustomKit current = profile.customKit(kit.getSlot());
        if (current != kit) {
            if (current != null) {
                profile.getCustomKits().remove(current);
            }
            profile.getCustomKits().add(kit);
        }
        if (profile.isLoaded()) {
            CustomKit copy = kit.copy();
            plugin.getData().run(storage -> storage.saveCustomKit(copy));
        }
    }

    /** Removes {@code kit} and every setting preset saved for it, so a later kit in its slot starts clean. */
    public void deleteCustomKit(Profile profile, CustomKit kit) {
        profile.getCustomKits().remove(kit);
        String key = SettingsPreset.customKitKey(kit.getSlot());
        profile.getPresets().removeIf(preset -> preset.getKit().equals(key));
        if (profile.isLoaded()) {
            plugin.getData().run(storage -> {
                storage.deleteCustomKit(profile.getUuid(), kit.getSlot());
                storage.deletePresets(profile.getUuid(), key);
            });
        }
    }

    /** Puts {@code preset} in its kit's slot, replacing whatever was there, and saves it. */
    public void savePreset(Profile profile, SettingsPreset preset) {
        if (!SettingsPreset.validSlot(preset.getSlot())) {
            return;
        }
        SettingsPreset current = profile.preset(preset.getKit(), preset.getSlot());
        if (current != null) {
            profile.getPresets().remove(current);
        }
        profile.getPresets().add(preset);
        if (profile.isLoaded()) {
            plugin.getData().run(storage -> storage.savePreset(preset));
        }
    }

    public void deletePreset(Profile profile, String kit, int slot) {
        SettingsPreset current = profile.preset(kit, slot);
        if (current == null) {
            return;
        }
        profile.getPresets().remove(current);
        if (profile.isLoaded()) {
            plugin.getData().run(storage -> storage.deletePreset(profile.getUuid(), kit, slot));
        }
    }

    /** Stats of any player who has played, by name; online players are answered from memory. */
    public CompletableFuture<Map<String, PlayerStats>> lookupStats(String name) {
        Player online = Bukkit.getPlayerExact(name);
        Profile profile = get(online);
        if (profile != null) {
            return CompletableFuture.completedFuture(Map.copyOf(profile.getStats()));
        }
        int elo = plugin.getMainConfig().defaultElo();
        return plugin.getData().supply(storage -> {
            UUID uuid = storage.findUuid(name);
            return uuid == null ? null : storage.loadStats(uuid, elo);
        });
    }

    /** Wipes a player's stats, online or not. */
    public CompletableFuture<Boolean> resetStats(String name) {
        Player player = Bukkit.getPlayerExact(name);
        Profile profile = get(player);
        if (profile != null) {
            profile.getStats().clear();
            UUID uuid = profile.getUuid();
            return plugin.getData().supply(storage -> {
                storage.deleteStats(uuid);
                return true;
            });
        }
        return plugin.getData().supply(storage -> {
            UUID uuid = storage.findUuid(name);
            if (uuid == null) {
                return false;
            }
            storage.deleteStats(uuid);
            return true;
        });
    }
}
