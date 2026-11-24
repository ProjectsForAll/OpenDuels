package gg.drak.openduels.editor;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.gui.PaletteMenu;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.EditSession;
import gg.drak.openduels.profile.PlayerReset;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Text;
import java.util.regex.Pattern;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;

/**
 * The two in-inventory editors. The layout editor gives a preset kit to rearrange; saving
 * records only the arrangement. The custom kit builder starts from an empty (or the saved)
 * kit and fills it from the {@link PaletteMenu}; dropping an item deletes it.
 *
 * <p>Editing happens in the player's real inventory, so while editing they cannot use,
 * place or pick up anything, and a layout can only be saved when it holds exactly the kit.
 */
public final class EditorService implements Listener {
    private static final Pattern KIT_NAME = Pattern.compile("[A-Za-z0-9 _-]{1,24}");

    private final OpenDuels plugin;

    public EditorService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    public static boolean validName(String name) {
        return name != null && KIT_NAME.matcher(name).matches() && !name.isBlank();
    }

    private Profile editing(Player player) {
        Profile profile = plugin.getProfiles().get(player);
        return profile != null && profile.getState() == ProfileState.EDITING && profile.getEdit() != null ? profile : null;
    }

    private boolean ready(Player player, Profile profile) {
        if (profile == null || !profile.isInLobby()) {
            plugin.getMessages().send(player, "general.must-be-in-lobby");
            return false;
        }
        if (!profile.isLoaded() && plugin.getData().isAvailable()) {
            plugin.getMessages().send(player, "general.data-loading");
            return false;
        }
        return true;
    }

    // ---- layouts ------------------------------------------------------------------------

    public void startLayout(Player player, Mode mode) {
        Profile profile = plugin.getProfiles().get(player);
        if (!ready(player, profile)) {
            return;
        }
        profile.setState(ProfileState.EDITING);
        profile.setEdit(EditSession.layout(mode));
        PlayerReset.reset(player, GameMode.ADVENTURE);
        mode.kit().apply(player, profile.getLayouts().get(mode.getId()));
        plugin.getMessages().send(player, "editor.layout-started", "mode", Text.raw(mode.getDisplayName()));
    }

    // ---- custom kits --------------------------------------------------------------------

    /** Opens the builder for {@code slot}, starting from the saved kit there if any. */
    public void startCustom(Player player, int slot, String name) {
        Profile profile = plugin.getProfiles().get(player);
        if (!ready(player, profile)) {
            return;
        }
        CustomKit existing = profile.customKit(slot);
        if (existing == null && profile.getCustomKits().size() >= plugin.getMainConfig().maxCustomKits()) {
            plugin.getMessages().send(player, "editor.custom-limit", "max", plugin.getMainConfig().maxCustomKits());
            return;
        }
        String kitName = existing != null ? existing.getName() : name;
        profile.setState(ProfileState.EDITING);
        profile.setEdit(EditSession.custom(slot, kitName));
        PlayerReset.reset(player, GameMode.ADVENTURE);
        if (existing != null) {
            existing.getKit().apply(player, null);
        }
        plugin.getMessages().send(player, "editor.custom-started", "name", kitName);
        new PaletteMenu(player).open();
    }

    /** The first free custom kit slot, or -1 when the player has the maximum. */
    public int freeSlot(Profile profile) {
        int max = plugin.getMainConfig().maxCustomKits();
        for (int slot = 1; slot <= max; slot++) {
            if (profile.customKit(slot) == null) {
                return slot;
            }
        }
        return -1;
    }

    // ---- save / reset / cancel ----------------------------------------------------------

    public void save(Player player) {
        Profile profile = editing(player);
        if (profile == null) {
            plugin.getMessages().send(player, "editor.not-editing");
            return;
        }
        EditSession session = profile.getEdit();
        if (session.getType() == EditSession.Type.LAYOUT) {
            Mode mode = session.getMode();
            Layout layout = Layout.capture(player, mode.kit());
            if (layout == null) {
                plugin.getMessages().send(player, "editor.layout-invalid");
                return;
            }
            plugin.getProfiles().saveLayout(profile, mode.getId(), layout);
            plugin.getMessages().send(player, "editor.layout-saved", "mode", Text.raw(mode.getDisplayName()));
        } else {
            player.setItemOnCursor(null);
            Kit kit = Kit.of(player);
            if (kit.isEmpty()) {
                plugin.getMessages().send(player, "editor.custom-empty");
                return;
            }
            CustomKit existing = profile.customKit(session.getSlot());
            CustomKit saved = existing != null ? existing
                    : new CustomKit(player.getUniqueId(), session.getSlot(), session.getName(), kit, CustomKit.defaultRules());
            saved.setKit(kit);
            plugin.getProfiles().saveCustomKit(profile, saved);
            plugin.getMessages().send(player, "editor.custom-saved", "name", saved.getName());
        }
        plugin.getLobby().send(player);
    }

    /** Layout editor only: back to the default arrangement, and forget the saved one. */
    public void reset(Player player) {
        Profile profile = editing(player);
        if (profile == null || profile.getEdit().getType() != EditSession.Type.LAYOUT) {
            plugin.getMessages().send(player, "editor.not-editing");
            return;
        }
        Mode mode = profile.getEdit().getMode();
        plugin.getProfiles().deleteLayout(profile, mode.getId());
        mode.kit().apply(player, null);
        plugin.getMessages().send(player, "editor.layout-reset", "mode", Text.raw(mode.getDisplayName()));
    }

    /** Leaves the editor without saving; with {@code toLobby}, also returns to the lobby. */
    public void cancel(Player player, boolean toLobby) {
        Profile profile = editing(player);
        if (profile == null) {
            if (toLobby) {
                plugin.getMessages().send(player, "editor.not-editing");
            }
            return;
        }
        profile.setEdit(null);
        profile.setState(ProfileState.LOBBY);
        if (toLobby) {
            plugin.getMessages().send(player, "editor.cancelled");
            plugin.getLobby().send(player);
        }
    }

    public boolean isBuildingCustom(Player player) {
        Profile profile = editing(player);
        return profile != null && profile.getEdit().getType() == EditSession.Type.CUSTOM;
    }

    // ---- editor protection --------------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (editing(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (editing(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Profile profile = editing(event.getPlayer());
        if (profile == null) {
            return;
        }
        if (profile.getEdit().getType() == EditSession.Type.CUSTOM) {
            // Palette items are free, so a dropped item is simply removed from the kit.
            event.getItemDrop().remove();
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && editing(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && editing(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        Player player = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;
        if (player != null && editing(player) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        Player player = event.getPlayer() instanceof Player ? (Player) event.getPlayer() : null;
        if (player != null && editing(player) != null
                && event.getInventory().getType() != InventoryType.CHEST) {
            // Menus are chests; anything else (ender chests, crafting stations) could store or create items.
            event.setCancelled(true);
        }
    }
}
