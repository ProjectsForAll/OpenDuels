package gg.drak.openduels.hook;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Switches another plugin's features off for a fighter while their match runs. Each
 * implementation references that plugin's classes, so it is only constructed once the
 * plugin is enabled.
 */
interface DuelHook {
    /** The other plugin's name, for log messages. */
    String name();

    /**
     * Called just before any player's survival state is stashed (a match, spectating or a kit
     * editor), to take temporary effects off items that would otherwise be saved with them, or
     * to change anything that must hold from the stash until {@link #release}.
     */
    default void beforeStash(Player player) {
    }

    /** Called once the fighter's survival state is stashed, before they enter the arena. */
    void suppress(Player player);

    /** Undoes {@link #suppress}. Called for every restored player, so it must ignore strangers. */
    void release(Player player);

    /**
     * Adds player state the hook's plugin keeps outside the vanilla inventory to a stash, so
     * {@link #load} can put it back. A failure must throw: the stash is then not written.
     */
    default void save(Player player, YamlConfiguration stash) {
    }

    /** Empties that state, wherever OpenDuels empties a player's inventory. */
    default void reset(Player player) {
    }

    /**
     * Puts saved state back from a stash being restored, replacing whatever the player has.
     * State absent from the stash is left alone. A failure must throw: the stash is then kept.
     */
    default void load(Player player, YamlConfiguration stash) {
    }

    /** A copy of that state for a current-inventory duel, taken before stashing, or null. */
    default Object capture(Player player) {
        return null;
    }

    /** Gives a fighter a {@link #capture}d copy, after their round's reset and kit. */
    default void equip(Player player, Object captured) {
    }

    /** Called when OpenDuels disables, to remove anything registered outside Bukkit. */
    default void shutdown() {
    }
}
