package gg.drak.openduels.hook;

import com.gmail.nossr50.datatypes.player.McMMOPlayer;
import com.gmail.nossr50.datatypes.skills.PrimarySkillType;
import com.gmail.nossr50.datatypes.skills.SubSkillType;
import com.gmail.nossr50.events.experience.McMMOPlayerPreXpGainEvent;
import com.gmail.nossr50.events.experience.McMMOPlayerXpGainEvent;
import com.gmail.nossr50.events.hardcore.McMMOPlayerDeathPenaltyEvent;
import com.gmail.nossr50.events.hardcore.McMMOPlayerPreDeathPenaltyEvent;
import com.gmail.nossr50.events.items.McMMOItemSpawnEvent;
import com.gmail.nossr50.events.party.McMMOPartyTeleportEvent;
import com.gmail.nossr50.events.skills.abilities.McMMOPlayerAbilityActivateEvent;
import com.gmail.nossr50.events.skills.rupture.McMMOEntityDamageByRuptureEvent;
import com.gmail.nossr50.events.skills.secondaryabilities.SubSkillEvent;
import com.gmail.nossr50.events.skills.unarmed.McMMOPlayerDisarmEvent;
import com.gmail.nossr50.util.player.UserManager;
import com.gmail.nossr50.util.skills.SkillUtils;
import gg.drak.openduels.OpenDuels;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.permissions.PermissionAttachment;

/**
 * mcMMO is off for fighters: no XP, no super abilities, no sub-skills and no hardcore
 * penalties for dying in a duel.
 *
 * <p>Two layers do this. A permission attachment denies every {@code mcmmo.skills.<skill>}
 * and sub-skill node, which is what mcMMO checks before its passive combat bonuses, and the
 * listeners cancel every cancellable event mcMMO raises for a fighter. A super ability or a
 * readied tool already running when the match starts is ended, and mcMMO's own god mode is
 * switched off for the match and back on afterwards.
 */
final class McMMOHook implements DuelHook, Listener {
    private final OpenDuels plugin;
    /** Every node mcMMO checks before a skill or sub-skill acts. */
    private final Set<String> nodes = new LinkedHashSet<>();
    private final Map<UUID, PermissionAttachment> attachments = new ConcurrentHashMap<>();
    private final Set<UUID> godMode = ConcurrentHashMap.newKeySet();

    McMMOHook(OpenDuels plugin) {
        this.plugin = plugin;
        for (PrimarySkillType skill : PrimarySkillType.values()) {
            nodes.add("mcmmo.skills." + skill.name().toLowerCase(Locale.ENGLISH));
        }
        for (SubSkillType subSkill : SubSkillType.values()) {
            nodes.add(subSkill.getPermissionNodeAddress());
        }
    }

    @Override
    public String name() {
        return "mcMMO";
    }

    /**
     * Super Breaker and Giga Drill Breaker raise the efficiency of the held tool until the
     * ability ends. mcMMO strips it from whatever inventory the player holds then, which would
     * be a kit, so the boost is taken off and the ability ended before the real tool is saved.
     */
    @Override
    public void beforeStash(Player player) {
        SkillUtils.removeAbilityBoostsFromInventory(player);
        McMMOPlayer mmo = UserManager.getPlayer(player);
        if (mmo != null) {
            mmo.resetAbilityMode();
            mmo.resetToolPrepMode();
        }
    }

    @Override
    public void suppress(Player player) {
        UUID uuid = player.getUniqueId();
        if (!attachments.containsKey(uuid)) {
            PermissionAttachment attachment = player.addAttachment(plugin);
            for (String node : nodes) {
                attachment.setPermission(node, false);
            }
            attachments.put(uuid, attachment);
        }
        McMMOPlayer mmo = UserManager.getPlayer(player);
        if (mmo == null) {
            return;
        }
        mmo.resetAbilityMode();
        mmo.resetToolPrepMode();
        if (mmo.getGodMode()) {
            mmo.toggleGodMode();
            godMode.add(uuid);
        }
    }

    @Override
    public void release(Player player) {
        UUID uuid = player.getUniqueId();
        PermissionAttachment attachment = attachments.remove(uuid);
        if (attachment != null) {
            try {
                player.removeAttachment(attachment);
            } catch (IllegalArgumentException alreadyGone) {
                // The attachment belonged to an earlier session of this player.
            }
        }
        if (godMode.remove(uuid) && player.isOnline()) {
            McMMOPlayer mmo = UserManager.getPlayer(player);
            if (mmo != null && !mmo.getGodMode()) {
                mmo.toggleGodMode();
            }
        }
    }

    private boolean fighting(Player player) {
        return player != null && plugin.getMatches().fighting(player) != null;
    }

    private boolean fighting(Entity entity) {
        return entity instanceof Player && fighting((Player) entity);
    }

    private static Player player(McMMOPlayer mmo) {
        return mmo == null ? null : mmo.getPlayer();
    }

    // ---- experience -----------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPreXp(McMMOPlayerPreXpGainEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onXp(McMMOPlayerXpGainEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ---- skills ---------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAbility(McMMOPlayerAbilityActivateEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Also covers {@code SubSkillBlockEvent}, which shares this event's handler list. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSubSkill(SubSkillEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDisarm(McMMOPlayerDisarmEvent event) {
        if (fighting(event.getPlayer()) || fighting(event.getDefender())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRupture(McMMOEntityDamageByRuptureEvent event) {
        if (fighting(player(event.getDamager())) || fighting(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(McMMOItemSpawnEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ---- hardcore mode ----------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPreDeathPenalty(McMMOPlayerPreDeathPenaltyEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Also covers vampirism, which shares this event's handler list. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeathPenalty(McMMOPlayerDeathPenaltyEvent event) {
        if (fighting(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ---- parties ----------------------------------------------------------------------------

    /** Nobody party-teleports out of a match, or into an arena to a fighter or spectator. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPartyTeleport(McMMOPartyTeleportEvent event) {
        Player target = event.getTarget();
        if (fighting(event.getPlayer()) || target != null && plugin.getMatches().involved(target) != null) {
            event.setCancelled(true);
        }
    }
}
