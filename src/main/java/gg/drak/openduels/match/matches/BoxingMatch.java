package gg.drak.openduels.match.matches;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Boxing: nobody takes damage. Each full-strength sword hit scores one, and the first to
 * {@code hits-to-win} takes the round.
 */
public final class BoxingMatch extends Match {
    private final int[] hits = new int[2];

    public BoxingMatch(OpenDuels plugin, int id, Mode mode, Arena arena, boolean ranked, Player first, Player second) {
        super(plugin, id, mode, arena, ranked, first, second);
    }

    @Override
    protected void onRoundSetup() {
        hits[0] = 0;
        hits[1] = 0;
    }

    @Override
    public void onDamage(EntityDamageEvent event, Player victim, Player attacker) {
        if (!(event instanceof EntityDamageByEntityEvent) || attacker == null
                || ((EntityDamageByEntityEvent) event).getDamager() != attacker) {
            event.setCancelled(true);
            return;
        }
        // Zero damage still applies knockback, which is the point of boxing.
        event.setDamage(0);
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        if (!weapon.getType().name().endsWith("_SWORD") || attacker.getAttackCooldown() < 0.9F) {
            return;
        }
        int side = sideOf(attacker);
        hits[side]++;
        showHits();
        if (hits[side] >= getRules().getHitsToWin()) {
            endRound(side);
        }
    }

    @Override
    protected void onSecond() {
        showHits();
    }

    private void showHits() {
        for (int side = 0; side < 2; side++) {
            Player player = player(side);
            if (player != null) {
                messages().actionBar(player, "boxing.hits", "hits", hits[side], "opponent", hits[1 - side],
                        "target", getRules().getHitsToWin());
            }
        }
    }
}
