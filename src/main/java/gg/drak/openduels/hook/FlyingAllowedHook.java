package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;

/**
 * FlyingAllowed switches flight on by itself whenever a player moves or teleports into a
 * claim, region or world where they may fly. It raises no events, but it skips that step for
 * anyone holding its auto-toggle-on bypass permission, so fighters are given that permission
 * for the match. Flight granted any other way (its {@code /fly} aimed at a fighter) is
 * stopped by {@link HookService}'s flight guard.
 *
 * <p>FlyingAllowed is not published to any repository, so the configured bypass node is read
 * by reflection from {@code FlyingAllowed.getMainConfig().getAutoToggleOnBypassPerm()}, with
 * its default as the fallback. FlyingAllowed keeps no per-player flight state of its own; the
 * stash already holds the player's flight flags.
 */
final class FlyingAllowedHook implements DuelHook {
    private static final String DEFAULT_BYPASS = "flyingallowed.bypass.toggle-on";

    private final OpenDuels plugin;
    private final Plugin flyingAllowed;
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();

    FlyingAllowedHook(OpenDuels plugin, Plugin flyingAllowed) {
        this.plugin = plugin;
        this.flyingAllowed = flyingAllowed;
    }

    @Override
    public String name() {
        return "FlyingAllowed";
    }

    /** Read on every match, since FlyingAllowed's config can be reloaded. */
    private String bypassNode() {
        try {
            Method getMainConfig = flyingAllowed.getClass().getMethod("getMainConfig");
            Object config = getMainConfig.invoke(null);
            if (config != null) {
                Object node = config.getClass().getMethod("getAutoToggleOnBypassPerm").invoke(config);
                if (node instanceof String && !((String) node).isEmpty()) {
                    return (String) node;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            // An API that no longer matches falls back to the default node.
        }
        return DEFAULT_BYPASS;
    }

    @Override
    public void suppress(Player player) {
        UUID uuid = player.getUniqueId();
        if (attachments.containsKey(uuid)) {
            return;
        }
        PermissionAttachment attachment = player.addAttachment(plugin);
        attachment.setPermission(bypassNode(), true);
        attachments.put(uuid, attachment);
    }

    @Override
    public void release(Player player) {
        PermissionAttachment attachment = attachments.remove(player.getUniqueId());
        if (attachment == null) {
            return;
        }
        try {
            player.removeAttachment(attachment);
        } catch (IllegalArgumentException alreadyGone) {
            // The attachment belonged to an earlier session of this player.
        }
    }
}
