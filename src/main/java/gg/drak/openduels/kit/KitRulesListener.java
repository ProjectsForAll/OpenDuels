package gg.drak.openduels.kit;

import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.match.MatchState;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.util.Tasks;
import org.bukkit.Material;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * The match rules that come from PeakPVP Practice's custom kit settings: crafting,
 * durability, block drops, unlimited blocks, ender pearl and golden apple cooldowns and
 * extra damage. The {@link Rules} defaults leave vanilla play alone, so preset modes are
 * unaffected unless {@code modes.yml} sets these.
 */
public final class KitRulesListener implements Listener {
    private final OpenDuels plugin;

    public KitRulesListener(OpenDuels plugin) {
        this.plugin = plugin;
    }

    private Rules rules(Player player) {
        Match match = plugin.getMatches().fighting(player);
        return match == null ? null : match.getRules();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        Rules rules = event.getWhoClicked() instanceof Player ? rules((Player) event.getWhoClicked()) : null;
        if (rules != null && !rules.isCrafting()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWorkbench(InventoryOpenEvent event) {
        Rules rules = event.getPlayer() instanceof Player ? rules((Player) event.getPlayer()) : null;
        if (rules != null && !rules.isCrafting() && event.getInventory().getType() == InventoryType.WORKBENCH) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDurability(PlayerItemDamageEvent event) {
        Rules rules = rules(event.getPlayer());
        if (rules != null && !rules.isDurability()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDrop(BlockDropItemEvent event) {
        Rules rules = rules(event.getPlayer());
        if (rules != null && !rules.isBlockDrops()) {
            event.getItems().clear();
        }
    }

    /** Unlimited blocks and blocks marked infinite in the editor are topped up after placing. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Rules rules = rules(player);
        ItemStack hand = event.getItemInHand();
        if (rules == null || !hand.getType().isBlock() || !(rules.isUnlimitedBlocks() || KitItems.isInfinite(hand))) {
            return;
        }
        EquipmentSlot slot = event.getHand();
        ItemStack refill = hand.clone();
        Tasks.later(() -> {
            if (!player.isOnline() || rules(player) != rules) {
                return;
            }
            ItemStack now = player.getInventory().getItem(slot);
            if (KitItems.empty(now) || now.isSimilar(refill)) {
                player.getInventory().setItem(slot, refill);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPearl(PlayerLaunchProjectileEvent event) {
        Projectile projectile = event.getProjectile();
        Player player = event.getPlayer();
        Rules rules = rules(player);
        if (rules == null || !(projectile instanceof EnderPearl) || rules.getEnderPearlCooldown() < 0) {
            return;
        }
        int ticks = rules.getEnderPearlCooldown() * 20;
        // The vanilla cooldown is set after this event, so the configured one follows a tick later.
        Tasks.later(() -> {
            if (player.isOnline()) {
                player.setCooldown(Material.ENDER_PEARL, ticks);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        Rules rules = rules(player);
        Material type = event.getItem().getType();
        if (rules == null || rules.getGoldenAppleCooldown() <= 0
                || type != Material.GOLDEN_APPLE && type != Material.ENCHANTED_GOLDEN_APPLE) {
            return;
        }
        if (player.hasCooldown(type)) {
            event.setCancelled(true);
            return;
        }
        int ticks = rules.getGoldenAppleCooldown() * 20;
        Tasks.later(() -> {
            if (player.isOnline()) {
                player.setCooldown(Material.GOLDEN_APPLE, ticks);
                player.setCooldown(Material.ENCHANTED_GOLDEN_APPLE, ticks);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player) {
            attacker = (Player) event.getDamager();
        } else if (event.getDamager() instanceof Projectile && ((Projectile) event.getDamager()).getShooter() instanceof Player) {
            attacker = (Player) ((Projectile) event.getDamager()).getShooter();
        }
        Match match = attacker == null ? null : plugin.getMatches().fighting(attacker);
        if (match == null || match.getState() != MatchState.FIGHTING || match.getRules().getDamageIncrease() <= 0) {
            return;
        }
        event.setDamage(event.getDamage() * (1.0 + match.getRules().getDamageIncrease() / 100.0));
    }
}
