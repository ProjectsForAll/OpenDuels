package gg.drak.openduels.editor;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.gui.CustomKitEditorMenu;
import gg.drak.openduels.gui.CustomKitsMenu;
import gg.drak.openduels.gui.EditorScreen;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.kit.SharedKits;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.EditSession;
import gg.drak.openduels.profile.PlayerReset;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.function.Consumer;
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
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * The two kit editors.
 *
 * <p>The layout editor gives a preset kit to rearrange in the player's inventory; saving
 * records only the arrangement.
 *
 * <p>The custom kit editor works like PeakPVP Practice's: the whole kit (armour, off hand and
 * all 36 storage slots) is laid out in one chest menu, kept in the {@link EditSession}, with
 * items added from a category browser. Closing the editor, Save &amp; Exit, Back or leaving
 * the server saves the kit; Discard throws the changes away.
 *
 * <p>Both editors stash the player's survival state first and give it back when they leave.
 * The layout editor works in the player's real inventory; the custom kit editor keeps it
 * empty. While editing players cannot use, place or pick up anything
 * ({@link gg.drak.openduels.profile.SurvivalGuard} covers containers, entities and commands).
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

    /** The player's open custom kit session, or null. */
    public EditSession custom(Player player) {
        Profile profile = editing(player);
        EditSession session = profile == null ? null : profile.getEdit();
        return session != null && session.isCustom() && !session.isFinished() ? session : null;
    }

    private boolean ready(Player player, Profile profile) {
        if (profile == null || !profile.isFree()) {
            plugin.getMessages().send(player, "general.must-be-free");
            return false;
        }
        if (!profile.isLoaded() && plugin.getData().isAvailable()) {
            plugin.getMessages().send(player, "general.data-loading");
            return false;
        }
        return true;
    }

    // ---- slots --------------------------------------------------------------------------

    /** Slots shown in the custom kit menu. */
    public int shownSlots() {
        return Math.max(1, plugin.getMainConfig().customKitSlots());
    }

    /**
     * Slots this player may use: the configured number for everyone, raised by
     * {@code openduels.customkit.slots.<n>}, and never more than are shown.
     */
    public int allowedSlots(Player player) {
        int shown = shownSlots();
        int allowed = Math.min(shown, Math.max(0, plugin.getMainConfig().maxCustomKits()));
        for (int n = shown; n > allowed; n--) {
            if (player.hasPermission("openduels.customkit.slots." + n)) {
                return n;
            }
        }
        return allowed;
    }

    /** The first allowed slot without a kit, or -1. */
    public int freeSlot(Player player, Profile profile) {
        int max = allowedSlots(player);
        for (int slot = 1; slot <= max; slot++) {
            CustomKit kit = profile.customKit(slot);
            if (kit == null || kit.getKit().isEmpty()) {
                return slot;
            }
        }
        return -1;
    }

    // ---- layouts ------------------------------------------------------------------------

    public void startLayout(Player player, Mode mode) {
        Profile profile = plugin.getProfiles().get(player);
        if (!ready(player, profile)) {
            return;
        }
        if (!plugin.getStashes().stash(player)) {
            plugin.getMessages().send(player, "general.error");
            return;
        }
        profile.setState(ProfileState.EDITING);
        profile.setEdit(EditSession.layout(mode));
        PlayerReset.reset(player, GameMode.ADVENTURE);
        mode.kit().apply(player, profile.getLayouts().get(mode.getId()));
        plugin.getMessages().send(player, "editor.layout-started", "mode", Text.raw(mode.getDisplayName()));
    }

    // ---- custom kits --------------------------------------------------------------------

    /** Opens the custom kit editor for {@code slot}, starting from the kit saved there if any. */
    public void startCustom(Player player, int slot) {
        Profile profile = plugin.getProfiles().get(player);
        if (custom(player) != null) {
            reopen(player);
            return;
        }
        if (!ready(player, profile)) {
            return;
        }
        if (slot < 1 || slot > allowedSlots(player)) {
            plugin.getMessages().send(player, "editor.custom-locked", "slot", slot);
            return;
        }
        if (!plugin.getStashes().stash(player)) {
            plugin.getMessages().send(player, "general.error");
            return;
        }
        CustomKit existing = profile.customKit(slot);
        EditSession session = EditSession.custom(slot, existing);
        profile.setState(ProfileState.EDITING);
        profile.setEdit(session);
        PlayerReset.reset(player, GameMode.ADVENTURE);
        plugin.getMessages().send(player, "editor.custom-started", "name", session.getName());
        CustomKitEditorMenu menu = new CustomKitEditorMenu(player);
        session.setEditor(menu);
        menu.open();
    }

    /** Back to the editor screen, as it was left; ends any chat prompt. */
    public void reopen(Player player) {
        EditSession session = custom(player);
        if (session == null) {
            return;
        }
        session.setPrompt(null);
        collectStrays(player, session);
        CustomKitEditorMenu menu = session.getEditor() instanceof CustomKitEditorMenu
                ? (CustomKitEditorMenu) session.getEditor() : new CustomKitEditorMenu(player);
        session.setEditor(menu);
        menu.open();
    }

    /**
     * Returns the item on the player's cursor to the kit position it was picked up from, or
     * the first free storage slot when that position has been filled since.
     */
    public void returnCursor(Player player, EditSession session) {
        ItemStack cursor = player.getItemOnCursor();
        int from = session.getHeldFrom();
        session.setHeldFrom(EditSession.NONE);
        if (KitItems.empty(cursor)) {
            return;
        }
        player.setItemOnCursor(null);
        if (from != EditSession.NONE && KitItems.empty(session.get(from))) {
            session.put(from, cursor.clone());
        } else if (!KitItems.add(session.getStorage(), cursor)) {
            plugin.getMessages().send(player, "editor.inventory-full");
        }
    }

    /**
     * The custom kit lives in the session and the player's real inventory stays empty, so
     * anything found there (or on the cursor) goes back into the kit. Closing the editor
     * while holding an item moves it into the real inventory, so a lone stray there is the
     * held item and returns to the position it was picked up from.
     */
    private void collectStrays(Player player, EditSession session) {
        PlayerInventory inventory = player.getInventory();
        if (KitItems.empty(player.getItemOnCursor())) {
            ItemStack lone = null;
            int count = 0;
            for (ItemStack item : inventory.getContents()) {
                if (!KitItems.empty(item)) {
                    lone = item;
                    count++;
                }
            }
            if (count == 1) {
                inventory.clear();
                player.setItemOnCursor(lone);
            }
        }
        returnCursor(player, session);
        boolean full = false;
        for (ItemStack item : inventory.getContents()) {
            if (!KitItems.empty(item) && !KitItems.add(session.getStorage(), item)) {
                full = true;
            }
        }
        inventory.clear();
        if (full) {
            plugin.getMessages().send(player, "editor.inventory-full");
        }
    }

    /** The kit as edited so far. */
    public Kit capture(Player player, EditSession session) {
        collectStrays(player, session);
        return new Kit(session.getStorage(), session.getArmor(), session.getOffhand());
    }

    /**
     * Asks the player to type in chat. The editor screen closes until they answer; the
     * answer runs on the main thread, and typing {@code cancel} only reopens the editor.
     */
    public void prompt(Player player, String messageKey, Consumer<String> answer) {
        EditSession session = custom(player);
        if (session == null) {
            return;
        }
        session.setPrompt(answer);
        Tasks.later(() -> {
            if (player.isOnline() && custom(player) == session && session.getPrompt() == answer) {
                player.closeInventory();
                plugin.getMessages().send(player, messageKey);
            }
        }, 1L);
    }

    /** Renames the kit being edited; returns false, telling the player, for an invalid name. */
    public boolean rename(Player player, String name) {
        EditSession session = custom(player);
        if (session == null) {
            return false;
        }
        if (!validName(name)) {
            plugin.getMessages().send(player, "editor.custom-name-invalid");
            return false;
        }
        session.setName(name);
        plugin.getMessages().send(player, "editor.custom-renamed", "name", name);
        return true;
    }

    /** Replaces the kit being edited with a preset mode's kit and rules. */
    public void loadTemplate(Player player, Mode mode) {
        EditSession session = custom(player);
        if (session == null) {
            return;
        }
        Kit kit = mode.kit();
        player.setItemOnCursor(null);
        session.clearItems();
        for (int i = 0; i < Kit.STORAGE; i++) {
            ItemStack item = kit.slot(i);
            session.getStorage()[i] = item == null ? null : item.clone();
        }
        ItemStack[] pieces = kit.getArmor();
        for (int i = 0; i < 4; i++) {
            session.getArmor()[i] = pieces[i] == null ? null : pieces[i].clone();
        }
        session.setOffhand(kit.getOffhand() == null ? null : kit.getOffhand().clone());
        session.setRules(new Rules(mode.getRules()));
        plugin.getMessages().send(player, "editor.template-loaded", "mode", Text.raw(mode.getDisplayName()));
    }

    /** Gives a share code for the kit as it is being edited. */
    public void share(Player player) {
        EditSession session = custom(player);
        if (session == null) {
            return;
        }
        Kit kit = capture(player, session);
        if (kit.isEmpty()) {
            plugin.getMessages().send(player, "customkit.share-empty");
            return;
        }
        String code = SharedKits.share(new CustomKit(player.getUniqueId(), session.getSlot(), session.getName(), kit,
                new Rules(session.getRules()), session.getIcon()));
        plugin.getMessages().send(player, "customkit.share-code", "code", code);
    }

    /** Ends the session, saving the kit unless {@code save} is false, and gives survival back. */
    private void finish(Player player, boolean save, boolean restore) {
        EditSession session = custom(player);
        if (session == null) {
            return;
        }
        Profile profile = editing(player);
        session.setFinished(true);
        session.setPrompt(null);
        if (save) {
            Kit kit = capture(player, session);
            if (kit.isEmpty()) {
                plugin.getMessages().send(player, "editor.custom-empty");
            } else {
                CustomKit existing = profile.customKit(session.getSlot());
                CustomKit saved = existing != null ? existing
                        : new CustomKit(player.getUniqueId(), session.getSlot(), session.getName(), kit, session.getRules());
                saved.setName(session.getName());
                saved.setKit(kit);
                saved.setRules(new Rules(session.getRules()));
                saved.setIcon(session.getIcon());
                plugin.getProfiles().saveCustomKit(profile, saved);
                plugin.getMessages().send(player, "editor.custom-saved", "name", saved.getName());
            }
        } else {
            plugin.getMessages().send(player, "editor.custom-discarded");
        }
        player.setItemOnCursor(null);
        if (restore) {
            plugin.getStashes().restore(player);
        } else {
            profile.setEdit(null);
            profile.setState(ProfileState.FREE);
        }
    }

    /** Deletes the kit in the session's slot and leaves the editor without saving. */
    public void deleteEditing(Player player) {
        EditSession session = custom(player);
        Profile profile = editing(player);
        if (session == null) {
            return;
        }
        CustomKit kit = profile.customKit(session.getSlot());
        session.setFinished(true);
        session.setPrompt(null);
        player.setItemOnCursor(null);
        if (kit != null) {
            plugin.getProfiles().deleteCustomKit(profile, kit);
        }
        plugin.getMessages().send(player, "editor.custom-deleted", "name", session.getName());
        plugin.getStashes().restore(player);
    }

    /** Saves and leaves, then shows the custom kit list (the editor's Back button). */
    public void saveAndList(Player player) {
        finish(player, true, true);
        new CustomKitsMenu(player).open();
    }

    /** Throws the changes away, then shows the custom kit list (the editor's Discard button). */
    public void discardAndList(Player player) {
        finish(player, false, true);
        new CustomKitsMenu(player).open();
    }

    // ---- save / reset / cancel ----------------------------------------------------------

    public void save(Player player) {
        Profile profile = editing(player);
        if (profile == null) {
            plugin.getMessages().send(player, "editor.not-editing");
            return;
        }
        EditSession session = profile.getEdit();
        if (session.isCustom()) {
            finish(player, true, true);
            return;
        }
        Mode mode = session.getMode();
        Layout layout = Layout.capture(player, mode.kit());
        if (layout == null) {
            plugin.getMessages().send(player, "editor.layout-invalid");
            return;
        }
        plugin.getProfiles().saveLayout(profile, mode.getId(), layout);
        plugin.getMessages().send(player, "editor.layout-saved", "mode", Text.raw(mode.getDisplayName()));
        plugin.getStashes().restore(player);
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

    /**
     * Leaves the editor without saving; with {@code restore}, also gives the player their
     * survival state back. Callers passing false restore it themselves.
     */
    public void cancel(Player player, boolean restore) {
        Profile profile = editing(player);
        if (profile == null) {
            if (restore) {
                plugin.getMessages().send(player, "editor.not-editing");
            }
            return;
        }
        if (custom(player) != null) {
            finish(player, false, restore);
            return;
        }
        profile.setEdit(null);
        profile.setState(ProfileState.FREE);
        if (restore) {
            plugin.getMessages().send(player, "editor.cancelled");
            plugin.getStashes().restore(player);
        }
    }

    /**
     * Leaves the editor because the player is quitting. A custom kit is saved, as closing the
     * editor would; a layout is not. The caller gives the survival state back.
     */
    public void leave(Player player) {
        if (custom(player) != null) {
            finish(player, true, false);
        } else {
            cancel(player, false);
        }
    }

    public boolean isBuildingCustom(Player player) {
        return custom(player) != null;
    }

    // ---- closing the editor -------------------------------------------------------------

    /**
     * Closing the editor saves the kit. The check waits a tick: a close caused by opening
     * another editor screen is not the end of the session, and the server hands back the
     * cursor item after the close event.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player) || !(event.getInventory().getHolder(false) instanceof EditorScreen)) {
            return;
        }
        Player player = (Player) event.getPlayer();
        EditSession session = custom(player);
        if (session == null || session.getPrompt() != null) {
            return;
        }
        Tasks.later(() -> {
            if (!player.isOnline() || custom(player) != session || session.getPrompt() != null) {
                return;
            }
            InventoryHolder open = player.getOpenInventory().getTopInventory().getHolder(false);
            if (!(open instanceof EditorScreen)) {
                finish(player, true, true);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        Profile profile = plugin.getProfiles().get(player);
        EditSession session = profile == null ? null : profile.getEdit();
        Consumer<String> answer = session == null ? null : session.getPrompt();
        if (answer == null) {
            return;
        }
        event.setCancelled(true);
        String text = Text.plain(event.message()).trim();
        Tasks.sync(() -> {
            if (!player.isOnline() || custom(player) != session || session.getPrompt() != answer) {
                return;
            }
            session.setPrompt(null);
            if (text.equalsIgnoreCase("cancel")) {
                plugin.getMessages().send(player, "editor.prompt-cancelled");
            } else {
                answer.accept(text);
            }
            reopen(player);
        });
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

    /** The custom kit's off hand is edited in the menu, never in the real off hand slot. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (custom(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Profile profile = editing(event.getPlayer());
        if (profile == null) {
            return;
        }
        if (profile.getEdit().isCustom()) {
            // Catalog items are free, so a dropped item is simply removed from the kit.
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
}
