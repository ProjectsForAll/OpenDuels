package gg.drak.openduels.papi;

import gg.drak.openduels.OpenDuels;
import org.bukkit.Bukkit;

/** Registers the PlaceholderAPI expansion when PlaceholderAPI is enabled. */
public final class PlaceholderHook {
    private Object expansion;

    public void enable(OpenDuels plugin) {
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            expansion = DuelsExpansion.create(plugin);
            plugin.logInfo("Registered PlaceholderAPI placeholders (%openduels_...%).");
        }
    }

    public void disable() {
        if (expansion != null) {
            DuelsExpansion.remove(expansion);
            expansion = null;
        }
    }
}
