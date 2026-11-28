package gg.drak.openduels.hook;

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

    /** Called when OpenDuels disables, to remove anything registered outside Bukkit. */
    default void shutdown() {
    }
}
