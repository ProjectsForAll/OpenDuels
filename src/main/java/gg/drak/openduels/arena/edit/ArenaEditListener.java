package gg.drak.openduels.arena.edit;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.config.Messages;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import host.plas.bou.gui.screens.ScreenInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * The arena editor's tools and the limits on an editor in creative.
 *
 * <p>An editor builds, breaks and uses blocks, entities and containers only inside the region
 * they are editing, so nothing made in creative can be left where survival reaches it. They
 * cannot drop or pick up items, hurt players, or move a session tool into any container.
 * Commands are limited by {@link gg.drak.openduels.profile.SurvivalGuard} as for fighters.
 */
final class ArenaEditListener implements Listener {
    /** A right click on a block can be followed by a right click on air for the same press. */
    private static final long AIR_AFTER_BLOCK_MILLIS = 150L;

    private final OpenDuels plugin;
    private final ArenaEditService service;
    private final Map<UUID, Long> lastBlockClick = new ConcurrentHashMap<>();

    ArenaEditListener(OpenDuels plugin, ArenaEditService service) {
        this.plugin = plugin;
        this.service = service;
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    private ArenaEditSession session(Player player) {
        return service.session(player);
    }

    /** Tells an editor why a block outside the region is off limits. */
    private void outside(Player player, ArenaEditSession session) {
        messages().actionBar(player, session.getRegion() == null ? "arena-edit.no-region" : "arena-edit.outside-region");
    }

    // ---- tools --------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() == Action.PHYSICAL) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (echo(player, event.getAction())) {
            if (ArenaTools.isWand(item) || ArenaTools.isSessionTool(item)) {
                event.setCancelled(true);
            }
            return;
        }
        ArenaEditSession session = session(player);
        if (session == null) {
            if (ArenaTools.isStandaloneWand(item) && player.hasPermission(ArenaEditService.WAND_PERMISSION) && free(player)) {
                event.setCancelled(true);
                wand(player, event, null);
            }
            return;
        }
        String tool = ArenaTools.tool(item);
        if (tool == null && ArenaTools.isStandaloneWand(item)) {
            tool = ArenaTools.WAND;
        }
        if (tool == null) {
            Block block = event.getClickedBlock();
            if (block != null && !ArenaEditService.inside(session, block.getLocation())) {
                event.setCancelled(true);
                outside(player, session);
            }
            return;
        }
        event.setCancelled(true);
        switch (tool) {
            case ArenaTools.WAND:
                wand(player, event, session);
                break;
            case ArenaTools.POINTS:
                points(player, event, session);
                break;
            case ArenaTools.CLEAN: {
                session.setClean(true);
                ArenaTools.stow(player);
                messages().send(player, "arena-edit.clean-on");
                break;
            }
            case ArenaTools.RESTORE: {
                session.setClean(false);
                ArenaTools.giveAll(player, session.getPointTarget());
                messages().send(player, "arena-edit.clean-off");
                break;
            }
            case ArenaTools.MENU:
                new ArenaEditMenu(service, player).open();
                break;
            default:
                break;
        }
    }

    /** Whether this is the right click on air that echoes a right click on a block just handled. */
    private boolean echo(Player player, Action action) {
        long now = System.currentTimeMillis();
        if (action == Action.RIGHT_CLICK_BLOCK) {
            lastBlockClick.put(player.getUniqueId(), now);
            return false;
        }
        Long last = lastBlockClick.get(player.getUniqueId());
        return action == Action.RIGHT_CLICK_AIR && last != null && now - last < AIR_AFTER_BLOCK_MILLIS;
    }

    private boolean free(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        ProfileState state = profile == null ? ProfileState.FREE : profile.getState();
        return state == ProfileState.FREE || state == ProfileState.QUEUED;
    }

    /** Left click a block for position 1, right click for position 2; sneak + right click air opens the regions menu. */
    private void wand(Player player, PlayerInteractEvent event, ArenaEditSession session) {
        Action action = event.getAction();
        Block block = event.getClickedBlock();
        if (action == Action.RIGHT_CLICK_AIR && player.isSneaking()) {
            if (session != null) {
                new ArenaRegionsMenu(service, player).open();
            } else {
                describe(player, service.selection(player));
            }
            return;
        }
        if (block == null || (action != Action.LEFT_CLICK_BLOCK && action != Action.RIGHT_CLICK_BLOCK)) {
            return;
        }
        boolean first = action == Action.LEFT_CLICK_BLOCK;
        Selection selection = service.selection(player);
        boolean cleared = selection.set(first, block.getLocation());
        messages().send(player, "arena-edit.wand-pos", "corner", first ? 1 : 2,
                "x", block.getX(), "y", block.getY(), "z", block.getZ());
        if (cleared) {
            messages().send(player, "arena-edit.wand-world", "corner", first ? 2 : 1);
        }
        if (selection.complete()) {
            describe(player, selection);
        }
    }

    private void describe(Player player, Selection selection) {
        if (!selection.complete()) {
            messages().send(player, "arena-edit.no-selection");
            return;
        }
        gg.drak.openduels.arena.Cuboid box = selection.cuboid();
        messages().send(player, "arena-edit.selection", "sx", box.sizeX(), "sy", box.sizeY(), "sz", box.sizeZ(),
                "blocks", box.volume());
    }

    /** Right click sets the target point here, left click goes there; sneaking cycles the target. */
    private void points(Player player, PlayerInteractEvent event, ArenaEditSession session) {
        boolean right = event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK;
        String target = ArenaTools.pointOf(event.getItem());
        if (target == null) {
            target = session.getPointTarget();
        }
        List<String> keys = new ArrayList<>(session.pointKeys());
        if (!keys.contains(target)) {
            // A point picked in the menu that the arena's types do not need still joins the cycle.
            keys.add(target);
        }
        if (player.isSneaking()) {
            int index = keys.indexOf(target);
            int next = right ? (index + 1) % keys.size() : (index - 1 + keys.size()) % keys.size();
            target = keys.get(next);
            session.setPointTarget(target);
            player.getInventory().setItem(player.getInventory().getHeldItemSlot(), ArenaTools.pointSetter(target));
            messages().send(player, "arena-edit.point-target", "point", target);
            return;
        }
        session.setPointTarget(target);
        if (right) {
            session.setPoint(target, player.getLocation());
            Location set = session.point(target);
            messages().send(player, "arena-edit.point-set", "point", target,
                    "x", set.getBlockX(), "y", set.getBlockY(), "z", set.getBlockZ());
            return;
        }
        Location point = session.point(target);
        if (point == null) {
            messages().send(player, "arena-edit.point-unset", "point", target);
        } else {
            player.teleport(point);
        }
    }

    // ---- building only inside the region ------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        ArenaEditSession session = session(player);
        ItemStack held = player.getInventory().getItemInMainHand();
        if (session == null) {
            if (ArenaTools.isStandaloneWand(held) && player.hasPermission(ArenaEditService.WAND_PERMISSION) && free(player)) {
                event.setCancelled(true);
            }
            return;
        }
        if (ArenaTools.isSessionTool(held) || ArenaTools.isStandaloneWand(held)) {
            event.setCancelled(true);
        } else if (!ArenaEditService.inside(session, event.getBlock().getLocation())) {
            event.setCancelled(true);
            outside(player, session);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        ArenaEditSession session = session(event.getPlayer());
        if (session != null && !ArenaEditService.inside(session, event.getBlock().getLocation())) {
            event.setCancelled(true);
            outside(event.getPlayer(), session);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        ArenaEditSession session = session(event.getPlayer());
        if (session != null && !ArenaEditService.inside(session, event.getBlock().getLocation())) {
            event.setCancelled(true);
            outside(event.getPlayer(), session);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        ArenaEditSession session = session(event.getPlayer());
        if (session != null && !ArenaEditService.inside(session, event.getBlock().getLocation())) {
            event.setCancelled(true);
            outside(event.getPlayer(), session);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHang(HangingPlaceEvent event) {
        Player player = event.getPlayer();
        ArenaEditSession session = player == null ? null : session(player);
        if (session != null && !ArenaEditService.inside(session, event.getBlock().getLocation())) {
            event.setCancelled(true);
            outside(player, session);
        }
    }

    // ---- entities -----------------------------------------------------------------------

    /** Covers item frames, armour stands, name tags, leads and mounts: only inside the region, never with a tool. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        entity(event.getPlayer(), event.getRightClicked(), event);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        entity(event.getPlayer(), event.getRightClicked(), event);
    }

    private void entity(Player player, Entity clicked, PlayerInteractEntityEvent event) {
        ArenaEditSession session = session(player);
        if (session == null) {
            return;
        }
        ItemStack held = event.getHand() == EquipmentSlot.OFF_HAND
                ? player.getInventory().getItemInOffHand() : player.getInventory().getItemInMainHand();
        if (ArenaTools.isSessionTool(held) || !ArenaEditService.inside(session, clicked.getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        ArenaEditSession session = session(event.getPlayer());
        if (session != null && (ArenaTools.isSessionTool(event.getPlayerItem())
                || !ArenaEditService.inside(session, event.getRightClicked().getLocation()))) {
            event.setCancelled(true);
        }
    }

    /** Editors are in creative; they never hurt players, and only hit entities inside their region. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        Player attacker = attacker(event.getDamager());
        ArenaEditSession session = attacker == null ? null : session(attacker);
        if (session != null && (event.getEntity() instanceof Player
                || !ArenaEditService.inside(session, event.getEntity().getLocation()))) {
            event.setCancelled(true);
        }
    }

    /** The player behind a hit: the damager itself, a projectile's shooter, or whoever lit the TNT. */
    private static Player attacker(Entity damager) {
        if (damager instanceof Player) {
            return (Player) damager;
        }
        if (damager instanceof Projectile && ((Projectile) damager).getShooter() instanceof Player) {
            return (Player) ((Projectile) damager).getShooter();
        }
        if (damager instanceof TNTPrimed && ((TNTPrimed) damager).getSource() instanceof Player) {
            return (Player) ((TNTPrimed) damager).getSource();
        }
        return null;
    }

    // ---- items --------------------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (session(event.getPlayer()) != null) {
            event.setCancelled(true);
            messages().actionBar(event.getPlayer(), "arena-edit.drop-blocked");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player && session((Player) event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    /**
     * Editors open menus, their own inventory, and containers inside their region only. Ender
     * chests are survival storage and stay shut.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        ArenaEditSession session = player == null ? null : session(player);
        if (session == null) {
            return;
        }
        Inventory inventory = event.getInventory();
        if (inventory.getHolder(false) instanceof ScreenInstance || own(inventory)) {
            return;
        }
        Location location = inventory.getLocation();
        if (inventory.getType() == InventoryType.ENDER_CHEST || location == null || !ArenaEditService.inside(session, location)) {
            event.setCancelled(true);
            messages().actionBar(player, "arena-edit.container-blocked");
        }
    }

    private static boolean own(Inventory inventory) {
        return inventory.getType() == InventoryType.PLAYER || inventory.getType() == InventoryType.CRAFTING
                || inventory.getType() == InventoryType.CREATIVE;
    }

    /** Session tools never go into a container, by any kind of click. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Player player = event.getWhoClicked() instanceof Player ? (Player) event.getWhoClicked() : null;
        if (player == null || session(player) == null) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        InventoryHolder holder = top.getHolder(false);
        if (holder instanceof ScreenInstance || own(top)) {
            return;
        }
        boolean tool = ArenaTools.isSessionTool(event.getCurrentItem()) || ArenaTools.isSessionTool(event.getCursor());
        if (!tool && event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0) {
            tool = ArenaTools.isSessionTool(player.getInventory().getItem(event.getHotbarButton()));
        }
        if (!tool && event.getClick() == ClickType.SWAP_OFFHAND) {
            tool = ArenaTools.isSessionTool(player.getInventory().getItemInOffHand());
        }
        if (tool) {
            event.setCancelled(true);
            messages().actionBar(player, "arena-edit.tool-locked");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        Player player = event.getWhoClicked() instanceof Player ? (Player) event.getWhoClicked() : null;
        if (player == null || session(player) == null || !ArenaTools.isSessionTool(event.getOldCursor())) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder(false) instanceof ScreenInstance || own(top)) {
            return;
        }
        for (int slot : event.getRawSlots()) {
            if (slot < top.getSize()) {
                event.setCancelled(true);
                messages().actionBar(player, "arena-edit.tool-locked");
                return;
            }
        }
    }

    // ---- death, quit, shutdown ----------------------------------------------------------

    /** Editors die with nothing to drop and leave edit mode on respawn. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        if (session(event.getEntity()) != null) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            event.setShouldDropExperience(false);
            event.setKeepInventory(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (session(player) == null) {
            return;
        }
        Tasks.later(() -> {
            if (player.isOnline() && service.isEditing(player)) {
                service.exit(player);
            }
        }, 1L);
    }

    /**
     * The session itself ends in {@link gg.drak.openduels.profile.ProfileService}'s quit
     * handler, before the survival state is restored. Here only the selection is forgotten,
     * and any session left behind is closed.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (service.isEditing(player)) {
            service.end(player);
        }
        service.forgetSelection(player.getUniqueId());
        lastBlockClick.remove(player.getUniqueId());
    }

    /**
     * Restores editors and releases their arenas when OpenDuels is disabled. Arenas are safe
     * whichever runs first, this or the shutdown that restores in-use arenas, because an edited
     * arena's snapshot is parked in its session.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) {
            service.shutdown();
        }
    }
}
