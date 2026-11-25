package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.plugin.Plugin;

/**
 * xMarriage's perks are off for fighters: no regeneration near a partner, no speed near
 * adopted family and no pregnancy slowness during a match.
 *
 * <p>xMarriage raises no events of its own. A repeating task hands out every perk as a short
 * potion effect through {@code Player.addPotionEffect}, so the hook cancels plugin-caused
 * effects on fighters whose caller is one of xMarriage's classes. Kit start effects, golden
 * heads and potions come from OpenDuels or vanilla and are left alone. Effects already running
 * when the match starts are cleared with the rest by the player reset, and the ones saved in
 * the stash come back with it.
 */
final class XMarriageHook implements DuelHook, Listener {
    private static final StackWalker WALKER = StackWalker.getInstance();

    private final OpenDuels plugin;
    /** xMarriage's root package, taken from its main class, with a trailing dot. */
    private final String prefix;

    XMarriageHook(OpenDuels plugin, Plugin xMarriage) {
        this.plugin = plugin;
        String main = xMarriage.getClass().getName();
        int dot = main.lastIndexOf('.');
        this.prefix = dot < 0 ? main : main.substring(0, dot + 1);
    }

    @Override
    public String name() {
        return "xMarriage";
    }

    @Override
    public void suppress(Player player) {
    }

    @Override
    public void release(Player player) {
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        if (event.getCause() != EntityPotionEffectEvent.Cause.PLUGIN || event.getNewEffect() == null
                || !(event.getEntity() instanceof Player)
                || plugin.getMatches().fighting((Player) event.getEntity()) == null) {
            return;
        }
        if (fromXMarriage()) {
            event.setCancelled(true);
        }
    }

    private boolean fromXMarriage() {
        return WALKER.walk(frames -> frames.anyMatch(frame -> frame.getClassName().startsWith(prefix)));
    }
}
