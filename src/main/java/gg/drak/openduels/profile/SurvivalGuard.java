package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.edit.ArenaTools;
import gg.drak.openduels.util.Tasks;
import host.plas.bou.gui.screens.ScreenInstance;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Keeps duel and editor items out of survival. Kit items, palette items and copied
 * inventories only exist while a player is fighting or editing, and every way they could be
 * handed on is closed here: other plugins' commands, containers, item frames and armour
 * stands, and arena regions reached from outside a match.
 */
public final class SurvivalGuard implements Listener {
    /** Screens that only craft or combine; whatever is left in them goes back to the player on close. */
    private static final Set<InventoryType> NON_STORAGE = EnumSet.of(
            InventoryType.PLAYER, InventoryType.CRAFTING, InventoryType.WORKBENCH, InventoryType.ANVIL,
            InventoryType.SMITHING, InventoryType.GRINDSTONE, InventoryType.STONECUTTER, InventoryType.LOOM,
            InventoryType.CARTOGRAPHY, InventoryType.ENCHANTING);

    private final OpenDuels plugin;

    public SurvivalGuard(OpenDuels plugin) {
        this.plugin = plugin;
    }

    private ProfileState state(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        return profile == null ? ProfileState.FREE : profile.getState();
    }

    /** Fighting or editing: the player is holding items that must not reach survival. */
    private boolean holdingKit(Player player) {
        ProfileState state = state(player);
        return state == ProfileState.MATCH || state == ProfileState.EDITING;
    }

    private boolean busy(Player player) {
        ProfileState state = state(player);
        return state == ProfileState.MATCH || state == ProfileState.EDITING || state == ProfileState.SPECTATING
                || state == ProfileState.ARENA_EDITING;
    }

    private static boolean builder(Player player) {
        return player.hasPermission("openduels.admin.build");
    }

    // ---- commands -----------------------------------------------------------------------

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (!busy(player) || player.hasPermission("openduels.admin.bypass-commands")) {
            return;
        }
        String label = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        int namespace = label.indexOf(':');
        if (namespace >= 0) {
            label = label.substring(namespace + 1);
        }
        List<String> allowed = plugin.getMainConfig().allowedCommands();
        for (String command : allowed) {
            if (command.equalsIgnoreCase(label)) {
                return;
            }
        }
        event.setCancelled(true);
        plugin.getMessages().send(player, "general.command-blocked");
    }

    // ---- editors ------------------------------------------------------------------------

    /** Kit editors die with nothing to drop and come back to their survival state. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        if (state(event.getEntity()) == ProfileState.EDITING) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            event.setShouldDropExperience(false);
            event.setKeepInventory(false);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (state(player) != ProfileState.EDITING) {
            return;
        }
        Tasks.later(() -> {
            if (player.isOnline() && state(player) == ProfileState.EDITING) {
                plugin.getEditors().cancel(player, false);
                plugin.getStashes().restore(player);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEditorAttack(EntityDamageByEntityEvent event) {
        Player attacker = event.getDamager() instanceof Player ? (Player) event.getDamager() : null;
        if (attacker != null && state(attacker) == ProfileState.EDITING) {
            event.setCancelled(true);
        }
    }

    // ---- items leaving fighters and editors ---------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        if (player == null) {
            return;
        }
        InventoryHolder holder = event.getInventory().getHolder(false);
        if (holder instanceof ScreenInstance) {
            return;
        }
        ProfileState state = state(player);
        if (state == ProfileState.EDITING
                || state == ProfileState.MATCH && !NON_STORAGE.contains(event.getInventory().getType())) {
            event.setCancelled(true);
            return;
        }
        if (state == ProfileState.FREE || state == ProfileState.QUEUED) {
            Location location = event.getInventory().getLocation();
            if (location != null && plugin.getArenas().arenaAt(location) != null && !builder(player)) {
                // Arena containers are only reachable by fighters, whose items never leave the arena.
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        Entity clicked = event.getRightClicked();
        if (state(player) == ProfileState.EDITING
                || holdingKit(player) && (clicked instanceof ItemFrame || clicked instanceof ArmorStand)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (holdingKit(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    /** Frames and stands survive the arena cleanup, so fighters cannot leave items in them. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHang(HangingPlaceEvent event) {
        if (event.getPlayer() != null && holdingKit(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        if (event.getPlayer() != null && event.getEntity() instanceof ArmorStand && holdingKit(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    // ---- arenas from outside ------------------------------------------------------------

    /** Anyone not in a match cannot take items lying in an arena. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player == null) {
            return;
        }
        ProfileState state = state(player);
        if (state == ProfileState.EDITING || state == ProfileState.SPECTATING
                || state != ProfileState.MATCH && plugin.getArenas().arenaAt(event.getItem().getLocation()) != null && !builder(player)) {
            event.setCancelled(true);
        }
    }

    /** Hoppers and hopper minecarts in an arena never collect match drops. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHopper(InventoryPickupItemEvent event) {
        if (plugin.getArenas().arenaAt(event.getItem().getLocation()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArenaInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (event.getClickedBlock() == null || builder(player)) {
            return;
        }
        ProfileState state = state(player);
        if ((state == ProfileState.FREE || state == ProfileState.QUEUED)
                && plugin.getArenas().arenaAt(event.getClickedBlock().getLocation()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArenaEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        ProfileState state = state(player);
        if ((state == ProfileState.FREE || state == ProfileState.QUEUED) && !builder(player)) {
            Arena arena = plugin.getArenas().arenaAt(event.getRightClicked().getLocation());
            if (arena != null) {
                event.setCancelled(true);
            }
        }
    }

    // ---- arena editor tools -------------------------------------------------------------

    /*
     * Arena editor session tools ({@link ArenaTools#isSessionTool}) belong to an edit session
     * and are removed wherever else they turn up: a container, the ground, or the inventory of
     * someone not editing. The standalone wand carries a different key and is never touched;
     * it is an ordinary survival item. Limits on editors themselves live in the arena editor.
     */

    private boolean arenaEditing(Player player) {
        return state(player) == ProfileState.ARENA_EDITING;
    }

    /** After stash recovery on join, anything left from an interrupted edit session goes. */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onJoinSweep(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!arenaEditing(player)) {
            ArenaTools.removeAll(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onToolInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!arenaEditing(player) && ArenaTools.isSessionTool(event.getItem())) {
            event.setCancelled(true);
            ArenaTools.removeAll(player);
        }
    }

    /** Whether the inventory belongs to an arena editor, as when someone views it with an inventory viewer. */
    private boolean editorsInventory(org.bukkit.inventory.Inventory inventory) {
        InventoryHolder holder = inventory.getHolder(false);
        return holder instanceof Player && arenaEditing((Player) holder);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onToolClick(InventoryClickEvent event) {
        Player player = event.getWhoClicked() instanceof Player ? (Player) event.getWhoClicked() : null;
        if (player == null || arenaEditing(player)
                || event.getClickedInventory() != null && editorsInventory(event.getClickedInventory())) {
            return;
        }
        if (ArenaTools.isSessionTool(event.getCurrentItem()) || ArenaTools.isSessionTool(event.getCursor())) {
            event.setCancelled(true);
            if (ArenaTools.isSessionTool(event.getCurrentItem())) {
                event.setCurrentItem(null);
            }
            ArenaTools.removeAll(player);
        }
    }

    /** Containers never hold session tools; any found are removed as the container opens. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToolContainer(InventoryOpenEvent event) {
        if (event.getInventory().getHolder(false) instanceof ScreenInstance || editorsInventory(event.getInventory())) {
            return;
        }
        ItemStack[] contents = event.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (ArenaTools.isSessionTool(contents[slot])) {
                event.getInventory().setItem(slot, null);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onToolPickup(EntityPickupItemEvent event) {
        if (ArenaTools.isSessionTool(event.getItem().getItemStack())) {
            event.setCancelled(true);
            event.getItem().remove();
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onToolHopper(InventoryPickupItemEvent event) {
        if (ArenaTools.isSessionTool(event.getItem().getItemStack())) {
            event.setCancelled(true);
            event.getItem().remove();
        }
    }
}
