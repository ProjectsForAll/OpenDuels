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
 * GeneralPVP sweeps every online player's inventory a few times a second, dropping stacks
 * beyond its item caps and stripping enchantments and potion levels beyond its limits. Kits
 * (preset loadouts, copied inventories, the kit editors) routinely exceed those survival caps,
 * so players holding kit items get GeneralPVP's three bypass permissions.
 *
 * <p>The bypass is granted in {@link #beforeStash}, which runs for every activity that swaps
 * the survival inventory out (matches, spectating, both kit editors), and removed in
 * {@link #release}, which runs on every restore. The survival inventory therefore stays
 * subject to GeneralPVP's rules the whole time it is in the player's hands.
 *
 * <p>GeneralPVP is not published to any repository, so the configured nodes are read by
 * reflection from {@code GeneralPVP.getMainConfig()}, with its defaults as the fallback.
 */
final class GeneralPvpHook implements DuelHook {
    private static final String[][] NODES = {
            {"getBypassItemCheckPermission", "generalpvp.bypass.item-check"},
            {"getBypassPotionCheckPermission", "generalpvp.bypass.potion-check"},
            {"getBypassEnchantmentCheckPermission", "generalpvp.bypass.enchantment-check"}};

    private final OpenDuels plugin;
    private final Plugin generalPvp;
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();

    GeneralPvpHook(OpenDuels plugin, Plugin generalPvp) {
        this.plugin = plugin;
        this.generalPvp = generalPvp;
    }

    @Override
    public String name() {
        return "GeneralPVP";
    }

    /** GeneralPVP's main config, or null when its API no longer matches. */
    private Object config() {
        try {
            Method getMainConfig = generalPvp.getClass().getMethod("getMainConfig");
            return getMainConfig.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            return null;
        }
    }

    /** Read on every grant, since GeneralPVP's config can be reloaded. */
    private static String node(Object config, String getter, String fallback) {
        if (config != null) {
            try {
                Object node = config.getClass().getMethod(getter).invoke(config);
                if (node instanceof String && !((String) node).isEmpty()) {
                    return (String) node;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
                // An API that no longer matches falls back to the default node.
            }
        }
        return fallback;
    }

    @Override
    public void beforeStash(Player player) {
        UUID uuid = player.getUniqueId();
        if (attachments.containsKey(uuid)) {
            return;
        }
        Object config = config();
        PermissionAttachment attachment = player.addAttachment(plugin);
        for (String[] node : NODES) {
            attachment.setPermission(node(config, node[0], node[1]), true);
        }
        attachments.put(uuid, attachment);
    }

    @Override
    public void suppress(Player player) {
        // beforeStash is skipped when a stash file already exists, so a fighter is granted the
        // bypass here as well, before the first kit is given; granting twice does nothing.
        beforeStash(player);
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
