package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.gui.CustomKitsMenu;
import gg.drak.openduels.gui.KitEditorMenu;
import gg.drak.openduels.gui.LeaderboardMenu;
import gg.drak.openduels.gui.QueueMenu;
import gg.drak.openduels.gui.StatsMenu;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.items.PdcTags;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/**
 * The lobby: its spawn, the hotbar items players use to reach every duel feature, and the
 * protections that keep players outside a match from fighting, building or losing items.
 *
 * <p>Hotbar items are registered with BOU's item factory as {@code lobby-<action>}, so other
 * plugins can fetch them through {@code ItemFactory}.
 */
public final class LobbyService implements Listener {
    private static final List<String> LOBBY_ACTIONS = List.of("unranked", "ranked", "kit-editor", "custom-kits", "stats", "leaderboards");

    private final OpenDuels plugin;
    private final NamespacedKey actionKey;

    public LobbyService(OpenDuels plugin) {
        this.plugin = plugin;
        this.actionKey = PdcTags.key(plugin, "lobby_action");
        for (String action : MainConfig.LOBBY_ITEMS) {
            plugin.registerFactory("lobby-" + action, () -> item(action));
        }
    }

    // ---- moving players -----------------------------------------------------------------

    public void onJoin(Player player) {
        if (plugin.getMainConfig().teleportOnJoin()) {
            send(player);
        } else {
            Profile profile = plugin.getProfiles().get(player);
            if (profile != null) {
                profile.clearActivity();
            }
            PlayerReset.reset(player, GameMode.ADVENTURE);
            giveLobbyItems(player);
        }
    }

    /** Back to the lobby: a clean player at the spawn with the lobby hotbar. */
    public void send(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        if (profile != null) {
            profile.clearActivity();
        }
        if (player.isDead()) {
            player.spigot().respawn();
        }
        PlayerReset.reset(player, GameMode.ADVENTURE);
        Location spawn = plugin.getMainConfig().lobbySpawn();
        if (spawn != null) {
            player.teleport(spawn);
        }
        giveLobbyItems(player);
    }

    public void giveLobbyItems(Player player) {
        player.getInventory().clear();
        for (String action : LOBBY_ACTIONS) {
            place(player, action);
        }
        player.updateInventory();
    }

    public void giveQueueItems(Player player) {
        player.getInventory().clear();
        place(player, "leave-queue");
        player.updateInventory();
    }

    private void place(Player player, String action) {
        MainConfig config = plugin.getMainConfig();
        if (!config.lobbyItemEnabled(action)) {
            return;
        }
        int slot = config.lobbyItemSlot(action);
        if (slot >= 0 && slot < 36) {
            player.getInventory().setItem(slot, item(action));
        }
    }

    /** The configured hotbar item for {@code action}, tagged so clicks can be recognised. */
    public ItemStack item(String action) {
        MainConfig config = plugin.getMainConfig();
        Material material = Material.matchMaterial(config.lobbyItemMaterial(action));
        ItemStack stack = new ItemStack(material == null || !material.isItem() ? Material.PAPER : material);
        stack.editMeta(meta -> {
            meta.displayName(Text.item(config.lobbyItemName(action)));
            meta.lore(Text.items(config.lobbyItemLore(action)));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
            meta.setUnbreakable(true);
        });
        PdcTags.setString(stack, actionKey, action);
        return stack;
    }

    private String action(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return null;
        }
        return PdcTags.getString(stack, actionKey);
    }

    private void run(Player player, String action) {
        switch (action) {
            case "unranked":
                new QueueMenu(player, false).open();
                break;
            case "ranked":
                new QueueMenu(player, true).open();
                break;
            case "kit-editor":
                new KitEditorMenu(player).open();
                break;
            case "custom-kits":
                new CustomKitsMenu(player).open();
                break;
            case "stats":
                new StatsMenu(player, player.getName(), plugin.getProfiles().get(player).getStats()).open();
                break;
            case "leaderboards":
                new LeaderboardMenu(player, null, null).open();
                break;
            case "leave-queue":
                plugin.getQueues().leave(player, true);
                break;
            default:
                break;
        }
    }

    // ---- protection ---------------------------------------------------------------------

    /** In the lobby or a queue: protected and limited to the hotbar items. */
    private boolean idle(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        return profile != null && (profile.getState() == ProfileState.LOBBY || profile.getState() == ProfileState.QUEUED);
    }

    private boolean protect(Player player) {
        return idle(player) && plugin.getMainConfig().protectLobby();
    }

    /** Builders: lobby protection never stops a creative-mode admin. */
    private static boolean builder(Player player) {
        return player.getGameMode() == GameMode.CREATIVE && player.hasPermission("openduels.admin.build");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (!idle(player)) {
            return;
        }
        String action = action(event.getItem());
        if (action != null) {
            event.setCancelled(true);
            if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                run(player, action);
            }
        } else if (protect(player) && !builder(player) && event.getAction() == Action.PHYSICAL) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && protect(player)) {
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                toSpawn(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && protect(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (protect(event.getPlayer()) && !builder(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && protect(player) && !builder(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        Player player = event.getWhoClicked() instanceof Player ? (Player) event.getWhoClicked() : null;
        if (player != null && protect(player) && !builder(player)
                && event.getClickedInventory() == player.getInventory()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (protect(event.getPlayer()) && !builder(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (protect(event.getPlayer()) && !builder(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (protect(event.getPlayer()) && !builder(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo().getY() < plugin.getMainConfig().lobbyVoidY() && idle(event.getPlayer())) {
            toSpawn(event.getPlayer());
        }
    }

    private void toSpawn(Player player) {
        Location spawn = plugin.getMainConfig().lobbySpawn();
        if (spawn != null) {
            player.setFallDistance(0F);
            player.teleport(spawn);
        }
    }

    /** Anyone dying outside a match comes back to the lobby with a fresh hotbar. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Profile profile = plugin.getProfiles().get(event.getEntity());
        if (profile != null && (profile.getState() == ProfileState.LOBBY || profile.getState() == ProfileState.QUEUED
                || profile.getState() == ProfileState.EDITING)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Profile profile = plugin.getProfiles().get(player);
        Match match = profile == null ? null : profile.getMatch();
        if (profile == null || profile.getState() == ProfileState.MATCH || match != null) {
            return;
        }
        Location spawn = plugin.getMainConfig().lobbySpawn();
        if (spawn != null) {
            event.setRespawnLocation(spawn);
        }
        Tasks.later(() -> {
            if (player.isOnline()) {
                plugin.getEditors().cancel(player, false);
                plugin.getQueues().leave(player, false);
                send(player);
            }
        }, 1L);
    }
}
