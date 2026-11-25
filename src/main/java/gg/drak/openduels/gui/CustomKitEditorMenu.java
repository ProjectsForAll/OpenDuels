package gg.drak.openduels.gui;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.profile.EditSession;
import java.util.List;
import java.util.Locale;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The custom kit editor, laid out like PeakPVP Practice's: the whole kit sits in one chest.
 * <ul>
 *   <li>top row: helmet, chestplate, leggings, boots, off hand, and the controls guide;</li>
 *   <li>rows 2-4: the 27 main inventory slots; row 5: the hotbar;</li>
 *   <li>bottom row: Back, Kit Settings, Load Template, Add Items, Save &amp; Exit, Trash Can,
 *       Clear All, Discard, Set Icon.</li>
 * </ul>
 * Clicking an empty slot opens the item browser for it. Left click picks an item up and
 * places or swaps it; right click opens its options (enchantments, potion durations,
 * quantity, delete). Shift click, or dropping the item on the Trash Can, deletes it; Q over
 * an item removes one, Ctrl+Q the stack. The player's own inventory stays empty.
 */
public final class CustomKitEditorMenu extends Menu implements EditorScreen {
    private static final int MAIN_START = 9;
    private static final int HOTBAR_START = 36;
    private static final int OFFHAND_SLOT = 5;
    private static final int INFO = 8;
    private static final int BACK = 45;
    private static final int SETTINGS = 46;
    private static final int TEMPLATE = 47;
    private static final int ADD_ITEMS = 48;
    private static final int SAVE = 49;
    private static final int TRASH = 50;
    private static final int CLEAR = 51;
    private static final int DISCARD = 52;
    private static final int ICON = 53;
    /** Top row slots 0-3 show the helmet down to the boots; values index {@code getArmorContents}. */
    private static final int[] ARMOR_INDEX = {3, 2, 1, 0};
    private static final String[] ARMOR_NAMES = {"Boots", "Leggings", "Chestplate", "Helmet"};

    public CustomKitEditorMenu(Player player) {
        super(player, "Custom Kit " + slotOf(player), "<green>", 6);
    }

    private static int slotOf(Player player) {
        EditSession session = OpenDuels.getInstance().getEditors().custom(player);
        return session == null ? 0 : session.getSlot();
    }

    private EditorService editors() {
        return plugin.getEditors();
    }

    private EditSession session() {
        return editors().custom(getPlayer());
    }

    /** The kit position a menu slot edits, or {@link EditSession#NONE}. */
    private static int position(int slot) {
        if (slot >= 0 && slot < 4) {
            return EditSession.ARMOR_START + ARMOR_INDEX[slot];
        }
        if (slot == OFFHAND_SLOT) {
            return EditSession.OFFHAND;
        }
        if (slot >= MAIN_START && slot < HOTBAR_START) {
            return slot;
        }
        if (slot >= HOTBAR_START && slot < HOTBAR_START + 9) {
            return slot - HOTBAR_START;
        }
        return EditSession.NONE;
    }

    private static boolean isArmor(int position) {
        return position >= EditSession.ARMOR_START && position < EditSession.OFFHAND;
    }

    /** A kit position's name in messages: "helmet", "off hand", "slot 12". */
    static String positionName(int position) {
        if (isArmor(position)) {
            return ARMOR_NAMES[position - EditSession.ARMOR_START].toLowerCase(Locale.ROOT);
        }
        return position == EditSession.OFFHAND ? "off hand" : "slot " + (position + 1);
    }

    @Override
    protected void draw() {
        EditSession session = session();
        if (session == null) {
            return;
        }
        for (int slot = 0; slot < HOTBAR_START + 9; slot++) {
            int position = position(slot);
            if (position == EditSession.NONE) {
                set(slot, EditorButtons.filler());
            } else {
                set(slot, kitIcon(slot, session.get(position)), event -> clickKit(position, event));
            }
        }
        set(INFO, guide(session));
        drawControls(session);
    }

    // ---- kit slots --------------------------------------------------------------------------

    private static ItemStack kitIcon(int slot, ItemStack item) {
        if (!KitItems.empty(item)) {
            return EditorButtons.show(item, List.of("<gray>Left click: pick up", "<yellow>Right click: enchant / edit",
                    "<red>Shift click: delete"));
        }
        if (slot < 4 || slot == OFFHAND_SLOT) {
            String label = slot == OFFHAND_SLOT ? "Off Hand" : ARMOR_NAMES[ARMOR_INDEX[slot]];
            return Buttons.make(Material.CYAN_STAINED_GLASS_PANE, Buttons.title("<aqua>", label),
                    "", "<yellow>Click to pick an item", "<white>or click while holding one.");
        }
        Material pane = slot >= HOTBAR_START ? Material.LIGHT_BLUE_STAINED_GLASS_PANE : Material.LIGHT_GRAY_STAINED_GLASS_PANE;
        return Buttons.make(pane, Buttons.title("<gray>", slot >= HOTBAR_START ? "Hotbar Slot" : "Empty Slot"),
                "", "<yellow>Click to pick an item");
    }

    private void clickKit(int position, InventoryClickEvent event) {
        Player player = getPlayer();
        EditSession session = session();
        if (session == null) {
            return;
        }
        ClickType click = event.getClick();
        // Number keys, the off hand key, middle and double clicks would act like a left click.
        if (click != ClickType.LEFT && click != ClickType.RIGHT && click != ClickType.SHIFT_LEFT
                && click != ClickType.SHIFT_RIGHT && click != ClickType.DROP && click != ClickType.CONTROL_DROP) {
            return;
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack current = session.get(position);
        boolean hasCursor = !KitItems.empty(cursor);
        boolean hasCurrent = !KitItems.empty(current);

        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            if (hasCurrent && !hasCursor) {
                if (click == ClickType.CONTROL_DROP || current.getAmount() <= 1) {
                    session.put(position, null);
                } else {
                    current.setAmount(current.getAmount() - 1);
                }
                trashed(player);
                refresh();
            }
            return;
        }
        if (click.isShiftClick() && !hasCursor) {
            if (hasCurrent) {
                session.put(position, null);
                trashed(player);
                refresh();
            } else {
                EditorButtons.deny(player);
            }
            return;
        }
        if (!hasCursor) {
            if (hasCurrent && Click.right(event)) {
                EditorButtons.click(player);
                new ItemOptionsMenu(player, current, item -> {
                    session.put(position, item);
                    editors().reopen(player);
                }).open();
            } else if (hasCurrent) {
                player.setItemOnCursor(current.clone());
                session.put(position, null);
                session.setHeldFrom(position);
                EditorButtons.click(player);
                refresh();
            } else {
                EditorButtons.click(player);
                new KitCatalogMenu(player, position).open();
            }
            return;
        }
        if (isArmor(position) && KitItems.armorSlot(cursor.getType()) != position - EditSession.ARMOR_START) {
            EditorButtons.deny(player);
            plugin.getMessages().send(player, "editor.wrong-armor-slot", "slot", positionName(position));
            return;
        }
        int limit = isArmor(position) ? 1 : cursor.getMaxStackSize();
        int wanted = Click.right(event) ? 1 : cursor.getAmount();
        if (!hasCurrent || (current.isSimilar(cursor) && current.getAmount() < limit)) {
            int already = hasCurrent ? current.getAmount() : 0;
            int moved = Math.min(wanted, limit - already);
            ItemStack placed = cursor.clone();
            placed.setAmount(already + moved);
            session.put(position, placed);
            ItemStack rest = null;
            if (cursor.getAmount() > moved) {
                rest = cursor.clone();
                rest.setAmount(cursor.getAmount() - moved);
            } else {
                session.setHeldFrom(EditSession.NONE);
            }
            player.setItemOnCursor(rest);
        } else if (cursor.getAmount() > limit) {
            EditorButtons.deny(player);
            return;
        } else {
            session.put(position, cursor.clone());
            player.setItemOnCursor(current.clone());
            session.setHeldFrom(position);
        }
        EditorButtons.click(player);
        refresh();
    }

    private static void trashed(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_LAVA_EXTINGUISH, 0.4F, 1.6F);
    }

    // ---- control row ----------------------------------------------------------------------

    /** Puts any held item back in the kit before leaving this screen for another. */
    private void leave(EditSession session) {
        editors().returnCursor(getPlayer(), session);
    }

    private void drawControls(EditSession session) {
        Player player = getPlayer();
        set(BACK, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Back"),
                "<white>Save and return to your kits"), Click.of(() -> {
            leave(session);
            closeThen(() -> editors().saveAndList(player));
        }));
        set(SETTINGS, Buttons.make(Material.COMPARATOR, Buttons.title("<light_purple>", "Kit Settings"),
                "<white>Rename, match rules,", "<white>share or delete this kit.", "", "<yellow>Click to open"), Click.of(() -> {
            leave(session);
            EditorButtons.click(player);
            new KitOptionsMenu(player).open();
        }));
        set(TEMPLATE, Buttons.make(Material.BOOKSHELF, Buttons.title("<gold>", "Load Template"),
                "<white>Start from a preset kit:", "<white>its items and its rules.", "", "<yellow>Click to browse"), Click.of(() -> {
            leave(session);
            EditorButtons.click(player);
            new KitTemplateMenu(player).open();
        }));
        set(ADD_ITEMS, Buttons.make(Material.CHEST, Buttons.title("<aqua>", "Add Items"),
                "<white>Browse items by category;", "<white>they fill your free slots.", "", "<yellow>Click to browse"), Click.of(() -> {
            leave(session);
            EditorButtons.click(player);
            new KitCatalogMenu(player, EditSession.NONE).open();
        }));
        set(SAVE, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Save & Exit"), "", "<white>Save and close the editor."),
                Click.of(() -> {
                    EditorButtons.confirm(player);
                    leave(session);
                    closeThen(() -> editors().save(player));
                }));
        set(TRASH, Buttons.make(Material.CAULDRON, Buttons.title("<red>", "Trash Can"),
                "<white>Click while holding an item", "<white>to delete it from the kit.", "",
                "<gray>Shift click a kit item", "<gray>to delete it directly."), Click.of(() -> {
            if (KitItems.empty(player.getItemOnCursor())) {
                EditorButtons.deny(player);
                return;
            }
            player.setItemOnCursor(null);
            session.setHeldFrom(EditSession.NONE);
            trashed(player);
        }));
        set(CLEAR, Buttons.make(Material.TNT, Buttons.title("<red>", "Clear All"),
                "<white>Remove every item, armour", "<white>piece and the off hand.", "", "<red>Click to clear"), Click.of(() -> {
            player.setItemOnCursor(null);
            session.clearItems();
            trashed(player);
            refresh();
        }));
        set(DISCARD, Buttons.make(Material.RED_WOOL, Buttons.title("<red>", "Discard Changes"),
                "", "<white>Return to your kits without saving.", "", "<red>Click to discard"), Click.of(() -> {
            EditorButtons.click(player);
            closeThen(() -> editors().discardAndList(player));
        }));
        Material icon = session.getIcon() != null ? session.getIcon() : Material.ITEM_FRAME;
        set(ICON, Buttons.make(icon, Buttons.title("<aqua>", "Set Icon"),
                "<white>Pick the item shown for this kit", "<white>in the duel and kit menus.", "", "<yellow>Click to pick"), Click.of(() -> {
            leave(session);
            if (KitIconMenu.kitItems(session).isEmpty()) {
                EditorButtons.deny(player);
                plugin.getMessages().send(player, "editor.icon-needs-items");
                refresh();
                return;
            }
            EditorButtons.click(player);
            new KitIconMenu(player).open();
        }));
    }

    private static ItemStack guide(EditSession session) {
        return Buttons.make(Material.BOOK, Buttons.title("<yellow>", "Controls Guide"),
                "",
                "<white>Click an empty slot: pick an item",
                "<white>Left click an item: pick it up",
                "<white>Click while holding: place / swap",
                "<white>Right click while holding: place one",
                "<white>Right click an item: enchant / edit",
                "<white>Shift click or Trash Can: delete",
                "<white>Q / Ctrl+Q: remove one / the stack",
                "",
                "<gray>Closing the editor saves the kit.",
                "",
                Buttons.line("<yellow>", "Kit", session.getName()));
    }

    // ---- outside the kit ------------------------------------------------------------------

    /**
     * Every click is cancelled: the kit is edited through the slot handlers above, and the
     * player's own inventory below takes no part. Clicking there or outside the window puts
     * a held item back where it came from.
     */
    @Override
    public boolean onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < size()) {
            return false;
        }
        Player player = getPlayer();
        EditSession session = session();
        if (session != null && !KitItems.empty(player.getItemOnCursor())) {
            editors().returnCursor(player, session);
            EditorButtons.click(player);
            refresh();
        }
        return false;
    }

    @Override
    public boolean onDrag(InventoryDragEvent event) {
        event.setCancelled(true);
        return false;
    }
}
