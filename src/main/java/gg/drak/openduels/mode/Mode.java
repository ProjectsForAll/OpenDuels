package gg.drak.openduels.mode;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.Kit;
import lombok.Getter;
import org.bukkit.Material;

/**
 * A duel game mode: its kit, rules and the arenas it can use. Built from {@code modes.yml}
 * by {@link ModeRegistry}; custom kit duels use a one-off mode made by {@link #custom}.
 */
@Getter
public final class Mode {
    /** Stats and leaderboards for custom kit duels are recorded under this id. */
    public static final String CUSTOM_ID = "custom";

    private final String id;
    /** MiniMessage. */
    private final String displayName;
    private final Material icon;
    /** Arenas host a mode when their types include this. */
    private final String mapType;
    private final MatchType type;
    private final boolean ranked;
    private final Rules rules;
    /** The custom kit used by every player, or null for a preset mode. */
    private final Kit fixedKit;

    public Mode(String id, String displayName, Material icon, String mapType, MatchType type,
                boolean ranked, Rules rules, Kit fixedKit) {
        this.id = id;
        this.displayName = displayName;
        this.icon = icon;
        this.mapType = mapType;
        this.type = type;
        this.ranked = ranked;
        this.rules = rules;
        this.fixedKit = fixedKit;
    }

    public static Mode custom(String name, Material icon, Kit kit, Rules rules) {
        return new Mode(CUSTOM_ID, "<green>" + name + "</green>", icon, CUSTOM_ID, MatchType.STANDARD, false, rules, kit);
    }

    public boolean isCustom() {
        return fixedKit != null;
    }

    /** The kit players receive: the custom kit, or the current preset (default or admin-set). */
    public Kit kit() {
        return fixedKit != null ? fixedKit : OpenDuels.getInstance().getKits().kit(id);
    }
}
