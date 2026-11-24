package gg.drak.openduels.papi;

import gg.drak.openduels.OpenDuels;
import host.plas.bou.compat.papi.expansion.BetterExpansion;
import host.plas.bou.compat.papi.expansion.PlaceholderContext;
import org.jetbrains.annotations.Nullable;

/**
 * {@code %openduels_...%} for PlaceholderAPI, registered through BOU's {@link BetterExpansion}.
 * Only touched when PlaceholderAPI is installed, since this class extends one of its types.
 */
final class DuelsExpansion extends BetterExpansion {
    private DuelsExpansion(OpenDuels plugin) {
        super(plugin, "openduels", "Drak", plugin.getPluginMeta().getVersion(), true, true);
    }

    /** Creates and registers the expansion; returned as {@link Object} so callers never load this class early. */
    static Object create(OpenDuels plugin) {
        return new DuelsExpansion(plugin);
    }

    static void remove(Object expansion) {
        if (expansion instanceof DuelsExpansion) {
            ((DuelsExpansion) expansion).unregister();
        }
    }

    @Override
    public @Nullable String replace(PlaceholderContext context) {
        return Placeholders.resolve(context.getPlayer(), context.getRawParams());
    }
}
