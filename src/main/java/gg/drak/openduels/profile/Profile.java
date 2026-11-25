package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.queue.QueueEntry;
import gg.drak.openduels.storage.PlayerStats;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.Getter;
import lombok.Setter;

/** An online player's duel state and their loaded stats, layouts and custom kits. */
@Getter
@Setter
public final class Profile {
    private final UUID uuid;
    private String name;
    /**
     * Whether stored data loaded. When it did not, nothing is written back, so a storage
     * outage can never overwrite real stats with empty ones.
     */
    private volatile boolean loaded;
    private final Map<String, PlayerStats> stats = new ConcurrentHashMap<>();
    private final Map<String, Layout> layouts = new ConcurrentHashMap<>();
    private final List<CustomKit> customKits = new CopyOnWriteArrayList<>();
    /** Saved match settings per kit: defaults and numbered presets. */
    private final List<SettingsPreset> presets = new CopyOnWriteArrayList<>();

    private ProfileState state = ProfileState.FREE;
    /** The match being played, or watched while {@link ProfileState#SPECTATING}. */
    private Match match;
    private QueueEntry queue;
    private EditSession edit;

    public Profile(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    public PlayerStats stats(String mode) {
        return stats.computeIfAbsent(mode, id -> new PlayerStats(uuid, id, name, OpenDuels.getInstance().getMainConfig().defaultElo()));
    }

    public CustomKit customKit(int slot) {
        for (CustomKit kit : customKits) {
            if (kit.getSlot() == slot) {
                return kit;
            }
        }
        return null;
    }

    /** The preset saved for {@code kit} in {@code slot}, or null. */
    public SettingsPreset preset(String kit, int slot) {
        for (SettingsPreset preset : presets) {
            if (preset.getSlot() == slot && preset.getKit().equals(kit)) {
                return preset;
            }
        }
        return null;
    }

    public boolean isFree() {
        return state == ProfileState.FREE;
    }

    /** Back to free survival play, dropping any match, queue or editor reference. */
    public void clearActivity() {
        state = ProfileState.FREE;
        match = null;
        queue = null;
        edit = null;
    }
}
