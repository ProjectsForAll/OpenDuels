package gg.drak.openduels.match;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.kit.GoldenHead;
import gg.drak.openduels.mode.MatchType;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Applies each match's rules. Arenas can share a world, so every rule is checked against
 * the player's own match rather than world gamerules.
 */
public final class MatchListener implements Listener {
    private final OpenDuels plugin;

    public MatchListener(OpenDuels plugin) {
        this.plugin = plugin;
    }

    private Match fighting(Player player) {
        return plugin.getMatches().fighting(player);
    }

    /** The player attacking, through a projectile, TNT or a detonated crystal if need be. */
    static Player attacker(EntityDamageEvent event) {
        Entity causing = event.getDamageSource().getCausingEntity();
        if (causing instanceof Player) {
            return (Player) causing;
        }
        if (event instanceof EntityDamageByEntityEvent) {
            Entity damager = ((EntityDamageByEntityEvent) event).getDamager();
            if (damager instanceof Player) {
                return (Player) damager;
            }
            if (damager instanceof Projectile && ((Projectile) damager).getShooter() instanceof Player) {
                return (Player) ((Projectile) damager).getShooter();
            }
        }
        return null;
    }

    // ---- movement -----------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        Match match = plugin.getMatches().involved(player);
        if (match == null) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        Arena arena = match.getArena();
        Cuboid region = arena.getRegion();
        boolean spectator = !match.isFighter(player) || match.isDead(player);
        if (spectator) {
            if (region != null && (!region.containsColumn(to) || to.getY() < arena.effectiveVoidY() - 16)) {
                Location view = arena.spectatorPoint();
                if (view != null) {
                    event.setTo(view);
                }
            }
            return;
        }
        boolean movedColumn = from.getX() != to.getX() || from.getZ() != to.getZ();
        if (match.getState() == MatchState.STARTING && match.getRules().isCountdownFreeze() && movedColumn) {
            Location held = from.clone();
            held.setYaw(to.getYaw());
            held.setPitch(to.getPitch());
            event.setTo(held);
            return;
        }
        if (region != null && !region.containsColumn(to)) {
            event.setTo(region.containsColumn(from) ? from : match.spawnFor(player, match.sideOf(player)));
            return;
        }
        if (to.getY() < arena.effectiveVoidY()) {
            match.handleDeath(player, null, false);
            return;
        }
        if (match.getState() == MatchState.FIGHTING && event.hasChangedBlock()) {
            match.onMove(event, player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE) {
            // Spectators and dead fighters cannot use the spectator menu to leave the arena.
            Match watched = plugin.getMatches().involved(event.getPlayer());
            if (watched != null && watched.getArena().getRegion() != null
                    && !watched.getArena().getRegion().containsColumn(event.getTo())) {
                event.setCancelled(true);
            }
            return;
        }
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                && event.getCause() != PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT) {
            return;
        }
        Match match = fighting(event.getPlayer());
        if (match != null && match.getArena().getRegion() != null && !match.getArena().getRegion().containsColumn(event.getTo())) {
            event.setCancelled(true);
        }
    }

    // ---- damage and death ---------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Player attacker = attacker(event);
        Player victim = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (victim == null) {
            return;
        }
        Match match = plugin.getMatches().involved(victim);
        Match attackerMatch = attacker == null ? null : plugin.getMatches().involved(attacker);
        if (match == null) {
            // Fighters cannot reach anyone outside their match.
            if (attackerMatch != null) {
                event.setCancelled(true);
            }
            return;
        }
        if (!match.isFighter(victim) || match.isDead(victim) || match.getState() != MatchState.FIGHTING) {
            event.setCancelled(true);
            return;
        }
        Rules rules = match.getRules();
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && !rules.isFallDamage()) {
            event.setCancelled(true);
            return;
        }
        if (attacker != null && !attacker.equals(victim)) {
            if (attackerMatch != match || !match.isFighter(attacker) || match.isDead(attacker)) {
                event.setCancelled(true);
                return;
            }
            match.recordHit(victim, attacker);
        }
        match.onDamage(event, victim, attacker);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        event.deathMessage(null);
        event.setKeepInventory(false);
        event.setKeepLevel(false);
        event.setDroppedExp(0);
        event.setShouldDropExperience(false);
        if (!match.getRules().isDropItems() || match.getState() != MatchState.FIGHTING) {
            event.getDrops().clear();
        }
        match.handleDeath(player, player.getKiller(), true);
        Tasks.later(() -> {
            if (player.isOnline() && player.isDead()) {
                player.spigot().respawn();
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        event.setRespawnLocation(match.respawnLocation(player));
        Tasks.later(() -> {
            if (player.isOnline() && fighting(player) == match) {
                match.afterRespawn(player);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null) {
            Match match = fighting(player);
            if (match != null && !match.getRules().isHunger() && event.getFoodLevel() < player.getFoodLevel()) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExhaustion(EntityExhaustionEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player == null) {
            return;
        }
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        Rules rules = match.getRules();
        if (event.getExhaustionReason() == EntityExhaustionEvent.ExhaustionReason.ENCHANTMENT_EFFECT) {
            // Lunge pays for its dash in exhaustion. That cost is part of the spear, not of the
            // match's hunger rules, so it is charged even where those rules stop food or
            // saturation from draining. With both rules on, vanilla charges it as usual.
            if (!rules.isHunger() || !rules.isSaturationLoss()) {
                event.setCancelled(true);
                charge(player, event.getExhaustion());
            }
            return;
        }
        if (!rules.isSaturationLoss()) {
            event.setCancelled(true);
        }
    }

    /** Exhaustion below one food point left over from {@link #charge}, per player. */
    private final Map<Player, Float> leftoverExhaustion = new WeakHashMap<>();

    /**
     * Takes exhaustion from a player the way vanilla does, every 4 points costing one point of
     * saturation, or one of food once saturation is gone. The setters fire no
     * {@link FoodLevelChangeEvent}, so {@link #onFood} leaves the drop in place.
     */
    private void charge(Player player, float exhaustion) {
        Float carried = leftoverExhaustion.get(player);
        float total = exhaustion + (carried == null ? 0F : carried);
        int points = (int) (total / 4F);
        leftoverExhaustion.put(player, total - points * 4F);
        float saturation = player.getSaturation();
        float fromSaturation = Math.min(saturation, points);
        player.setSaturation(saturation - fromSaturation);
        int fromFood = (int) Math.ceil(points - fromSaturation);
        if (fromFood > 0) {
            player.setFoodLevel(Math.max(0, player.getFoodLevel() - fromFood));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player == null) {
            return;
        }
        Match match = fighting(player);
        if (match == null || match.getRules().isNaturalRegen()) {
            return;
        }
        if (event.getRegainReason() == EntityRegainHealthEvent.RegainReason.SATIATED
                || event.getRegainReason() == EntityRegainHealthEvent.RegainReason.REGEN) {
            event.setCancelled(true);
        }
    }

    // ---- items --------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Match match = fighting(event.getPlayer());
        if (match != null && (!match.getRules().isDropItems() || match.getState() != MatchState.FIGHTING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (fighting(event.getPlayer()) != null && event.getItem().getType() == Material.POTION) {
            // Empty bottles only clutter the hotbar mid-fight.
            event.setReplacement(new ItemStack(Material.AIR));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        if (match.isDead(player)) {
            event.setCancelled(true);
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = event.getItem();
        if (GoldenHead.is(item)) {
            event.setCancelled(true);
            if (match.getState() == MatchState.FIGHTING) {
                GoldenHead.consume(player, item);
                if (event.getHand() == EquipmentSlot.OFF_HAND) {
                    player.getInventory().setItemInOffHand(item.getAmount() > 0 ? item : null);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Player player = event.getEntity().getShooter() instanceof Player ? (Player) event.getEntity().getShooter() : null;
        if (player != null) {
            Match match = fighting(player);
            if (match != null && (match.getState() != MatchState.FIGHTING || match.isDead(player))) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        if (player != null && event.getInventory().getType() == InventoryType.ENDER_CHEST
                && plugin.getMatches().involved(player) != null) {
            event.setCancelled(true);
        }
    }

    // ---- blocks -------------------------------------------------------------------------

    /** Whether a fighter may change blocks at all right now, and at this position. */
    private boolean editable(Match match, Player player, Block block) {
        return match.getState() == MatchState.FIGHTING && !match.isDead(player)
                && match.getArena().getRegion() != null && match.getArena().getRegion().contains(block.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        Block block = event.getBlockPlaced();
        if (!editable(match, player, block) || !match.getRules().isPlaceBlocks()) {
            event.setCancelled(true);
            return;
        }
        if (block.getY() > match.getArena().effectiveBuildLimit() || !match.canPlace(block)) {
            event.setCancelled(true);
            plugin.getMessages().send(player, "match.cannot-build-here");
            return;
        }
        match.onPlace(block);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        Block block = event.getBlock();
        if (!editable(match, player, block)) {
            event.setCancelled(true);
            return;
        }
        if (match.onBreak(event, player)) {
            return;
        }
        if (!match.getRules().isBreakBlocks() || !match.canBreak(block)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match == null) {
            return;
        }
        Block block = event.getBlock();
        if (!editable(match, player, block) || !match.getRules().isPlaceBlocks()
                || block.getY() > match.getArena().effectiveBuildLimit() || !match.canPlace(block)) {
            event.setCancelled(true);
            return;
        }
        match.onPlace(block);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Player player = event.getPlayer();
        Match match = fighting(player);
        if (match != null && (!editable(match, player, event.getBlock()) || !match.getRules().isBreakBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        filterExplosion(event.getLocation(), event.blockList());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterExplosion(event.getBlock().getLocation(), event.blockList());
    }

    /**
     * Keeps explosions inside their arena and within its match's rules: nothing outside the
     * region, nothing at all without block breaking, and in Bed and Bridge modes only blocks
     * players placed.
     */
    private void filterExplosion(Location origin, List<Block> blocks) {
        Arena arena = plugin.getArenas().activeAt(origin);
        if (arena == null) {
            return;
        }
        Match match = null;
        for (Match running : plugin.getMatches().all()) {
            if (running.getArena() == arena) {
                match = running;
                break;
            }
        }
        if (match == null || !match.getRules().isBreakBlocks() || match.getState() != MatchState.FIGHTING) {
            blocks.clear();
            return;
        }
        MatchType type = match.getMode().getType();
        boolean placedOnly = type == MatchType.BRIDGE || type == MatchType.BED_FIGHT || type == MatchType.BED_RUSH;
        Iterator<Block> iterator = blocks.iterator();
        while (iterator.hasNext()) {
            Block block = iterator.next();
            if (!arena.getRegion().contains(block.getLocation()) || (placedOnly && !match.wasPlaced(block))) {
                iterator.remove();
            }
        }
    }

    /** Fluids never flow out of an arena. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        Arena arena = plugin.getArenas().activeAt(event.getBlock().getLocation());
        if (arena != null && !arena.getRegion().contains(event.getToBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    /** Whether {@code profile} is mid-match, for listeners elsewhere. */
    public static boolean inMatch(Profile profile) {
        return profile != null && (profile.getState() == ProfileState.MATCH || profile.getState() == ProfileState.SPECTATING);
    }
}
