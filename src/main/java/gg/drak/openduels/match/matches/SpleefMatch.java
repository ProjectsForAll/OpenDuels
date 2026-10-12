package gg.drak.openduels.match.matches;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Spleef: no damage at all; only snow can be broken, with a one in four chance of a
 * snowball. Falling below the arena loses the round.
 */
public final class SpleefMatch extends Match {
    public SpleefMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    @Override
    public void onDamage(EntityDamageEvent event, Player victim, Player attacker) {
        event.setCancelled(true);
    }

    @Override
    public boolean canBreak(Block block) {
        return block.getType() == Material.SNOW_BLOCK;
    }

    @Override
    public boolean onBreak(BlockBreakEvent event, Player player) {
        if (event.getBlock().getType() != Material.SNOW_BLOCK) {
            return false;
        }
        event.setDropItems(false);
        if (ThreadLocalRandom.current().nextInt(4) == 0) {
            player.getInventory().addItem(new ItemStack(Material.SNOWBALL));
        }
        return true;
    }
}
