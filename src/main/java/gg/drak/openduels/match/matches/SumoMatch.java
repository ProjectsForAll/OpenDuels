package gg.drak.openduels.match.matches;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/** Sumo: hits only knock back. Touching water or falling below the arena loses the round. */
public final class SumoMatch extends Match {
    public SumoMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    @Override
    public void onDamage(EntityDamageEvent event, Player victim, Player attacker) {
        if (event instanceof EntityDamageByEntityEvent && attacker != null) {
            event.setDamage(0);
        } else {
            event.setCancelled(true);
        }
    }

    @Override
    public void onMove(PlayerMoveEvent event, Player player) {
        Block feet = event.getTo().getBlock();
        if (feet.getType() == Material.WATER || feet.isLiquid()) {
            handleDeath(player, null, false);
        }
    }
}
