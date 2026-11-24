package gg.drak.openduels.gui;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.kit.ItemCatalog;
import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.profile.EditSession;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * The custom kit editor, laid out like PeakPVP Practice's:
 * <ul>
 *   <li>top row: item categories;</li>
 *   <li>middle: the category's items (28 a page), the kit options, or the icon picker;</li>
 *   <li>bottom row: Back, the four armour slots, the off hand, Kit Settings, Save &amp; Exit, Discard.</li>
 * </ul>
 * The player's own inventory below is the kit's storage. Left-clicking an item puts one on
 * the cursor; right-clicking picks an amount or enchants it. In the inventory, shift-click
 * removes an item, Q removes one, Ctrl+Q the stack, and middle-click opens its options.
 * Clicking outside the menu throws the cursor item away.
 */
public final class CustomKitEditorMenu extends Menu implements EditorScreen {
    private static final int PAGE_SIZE = 28;
    private static final int PREVIOUS = 27;
    private static final int NEXT = 35;
    private static final int BACK = 45;
    /** Helmet, chestplate, leggings, boots from left to right; values index {@code getArmorContents}. */
    private static final int[] ARMOR_INDEX = {3, 2, 1, 0};
    private static final String[] ARMOR_NAMES = {"Helmet", "Chestplate", "Leggings", "Boots"};
    private static final int ARMOR_START = 46;
    private static final int OFFHAND = 50;
    private static final int SETTINGS = 51;
    private static final int SAVE = 52;
    private static final int DISCARD = 53;

    private View view = View.ITEMS;
    private ItemCatalog.Category category = ItemCatalog.Category.WEAPONS;
    private int page;
    private int iconPage;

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

    @Override
    protected void draw() {
        EditSession session = session();
        if (session == null) {
            return;
        }
        ItemCatalog.Category[] categories = ItemCatalog.Category.values();
        for (int i = 0; i < categories.length && i < 9; i++) {
            ItemCatalog.Category cat = categories[i];
            boolean active = view == View.ITEMS && cat == category;
            ItemStack icon = Buttons.make(cat.getIcon(), Buttons.title(active ? "<yellow>" : "<white>", cat.getLabel()),
                    "", active ? "<green>Currently browsing" : "<yellow>Click to browse");
            set(i, EditorButtons.glint(icon, active), Click.of(() -> {
                EditorButtons.click(getPlayer());
                if (view != View.ITEMS || category != cat) {
                    page = 0;
                }
                view = View.ITEMS;
                category = cat;
                refresh();
            }));
        }
        switch (view) {
            case OPTIONS:
                drawOptions(session);
                break;
            case ICON:
                drawIconPicker(session);
                break;
            default:
                drawItems();
                break;
        }
        drawControls(session);
    }

    // ---- items ----------------------------------------------------------------------------

    private void drawItems() {
        List<ItemStack> items = ItemCatalog.items(category);
        int pages = Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pages - 1));
        int[] slots = innerSlots(6);
        for (int i = 0; i < slots.length; i++) {
            int index = page * PAGE_SIZE + i;
            if (index >= items.size()) {
                break;
            }
            ItemStack template = items.get(index);
            set(slots[i], browserIcon(template), event -> clickItem(template, event));
        }
        drawPaging(page, pages, value -> page = value);
    }

    private void drawPaging(int current, int pages, Consumer<Integer> setter) {
        if (pages <= 1) {
            return;
        }
        String where = "<white>Page " + (current + 1) + "/" + pages;
        if (current > 0) {
            set(PREVIOUS, Buttons.make(Material.ARROW, Buttons.title("<yellow>", "Previous Page"),
                    "<white>Click: previous page", "<white>Shift click: first page", "", where), event -> {
                setter.accept(event.getClick().isShiftClick() ? 0 : current - 1);
                EditorButtons.click(getPlayer());
                refresh();
            });
        }
        if (current < pages - 1) {
            set(NEXT, Buttons.make(Material.SPECTRAL_ARROW, Buttons.title("<yellow>", "Next Page"),
                    "<white>Click: next page", "<white>Shift click: last page", "", where), event -> {
                setter.accept(event.getClick().isShiftClick() ? pages - 1 : current + 1);
                EditorButtons.click(getPlayer());
                refresh();
            });
        }
    }

    private static boolean stackable(ItemStack item) {
        return item.getMaxStackSize() > 1;
    }

    private static boolean enchantable(ItemStack item) {
        return !stackable(item) && KitEnchants.canEdit(item);
    }

    private ItemStack browserIcon(ItemStack template) {
        List<String> lore = new ArrayList<>();
        lore.add("<green>Left click: take one");
        if (stackable(template)) {
            lore.add("<yellow>Right click: choose an amount");
        } else if (enchantable(template)) {
            lore.add("<yellow>Right click: enchant");
        }
        return EditorButtons.show(template, lore);
    }

    private void clickItem(ItemStack template, InventoryClickEvent event) {
        Player player = getPlayer();
        if (Click.right(event)) {
            if (stackable(template)) {
                EditorButtons.click(player);
                ItemStack stack = template.clone();
                stack.setAmount(stack.getMaxStackSize());
                new QuantityMenu(player, stack, item -> giveToKit(player, item), () -> editors().reopen(player)).open();
            } else if (enchantable(template)) {
                EditorButtons.click(player);
                new EnchantMenu(player, template.clone(), item -> giveToKit(player, item), () -> editors().reopen(player)).open();
            } else {
                EditorButtons.deny(player);
            }
            return;
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack one = template.clone();
        one.setAmount(1);
        if (KitItems.empty(cursor)) {
            player.setItemOnCursor(one);
            EditorButtons.click(player);
        } else if (one.isSimilar(cursor) && cursor.getAmount() < cursor.getMaxStackSize()) {
            ItemStack more = cursor.clone();
            more.setAmount(cursor.getAmount() + 1);
            player.setItemOnCursor(more);
            EditorButtons.click(player);
        } else {
            EditorButtons.deny(player);
        }
    }

    /** Adds an item to the kit's storage (the player's inventory), then returns to the editor. */
    static void giveToKit(Player player, ItemStack item) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] storage = inventory.getStorageContents();
        if (!KitItems.add(storage, item)) {
            OpenDuels.getInstance().getMessages().send(player, "editor.inventory-full");
        }
        inventory.setStorageContents(storage);
        OpenDuels.getInstance().getEditors().reopen(player);
    }

    // ---- kit options ----------------------------------------------------------------------

    private void drawOptions(EditSession session) {
        Player player = getPlayer();
        Material icon = session.getIcon() != null ? session.getIcon() : Material.ITEM_FRAME;
        set(21, Buttons.make(icon, Buttons.title("<aqua>", "Set Icon"),
                "<white>Pick the item shown for this kit", "<white>in the duel and kit menus.", "", "<yellow>Click to pick"), Click.of(() -> {
            if (kitItems(session).isEmpty()) {
                EditorButtons.deny(player);
                plugin.getMessages().send(player, "editor.icon-needs-items");
                return;
            }
            EditorButtons.click(player);
            view = View.ICON;
            iconPage = 0;
            refresh();
        }));
        set(22, Buttons.make(Material.NAME_TAG, Buttons.title("<gold>", "Rename Kit"),
                Buttons.line("<gold>", "Current", session.getName()), "", "<yellow>Click to rename"), Click.of(() -> {
            EditorButtons.click(player);
            editors().prompt(player, "editor.prompt-rename", name -> editors().rename(player, name));
        }));
        set(23, Buttons.make(Material.COMPARATOR, Buttons.title("<light_purple>", "Match Settings"),
                "<white>Configure the match rules", "<white>for this custom kit.", "", "<yellow>Click to configure"), Click.of(() -> {
            EditorButtons.click(player);
            new CustomKitSettingsMenu(player, session.getRules(), () -> { }, () -> editors().reopen(player)).open();
        }));
        set(30, Buttons.make(Material.BOOKSHELF, Buttons.title("<yellow>", "Load Template"),
                "<white>Start from a preset kit:", "<white>its items and its rules.", "", "<yellow>Click to browse"), Click.of(() -> {
            EditorButtons.click(player);
            new KitTemplateMenu(player).open();
        }));
        set(31, Buttons.make(Material.ECHO_SHARD, Buttons.title("<aqua>", "Share Kit"),
                "<white>Get a 5 minute share code", "<white>that gives this kit to friends.", "", "<yellow>Click to share"), Click.of(() -> {
            EditorButtons.confirm(player);
            editors().share(player);
        }));
        set(32, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Delete Kit"),
                "<white>Permanently remove this kit", "<white>and free up the slot.", "", "<red>Shift click to delete"), event -> {
            if (!event.getClick().isShiftClick()) {
                EditorButtons.deny(player);
                return;
            }
            closeThen(() -> {
                editors().deleteEditing(player);
                new CustomKitsMenu(player).open();
            });
        });
    }

    /** Distinct item types in the kit: storage, then armour from the helmet down, then the off hand. */
    private List<ItemStack> kitItems(EditSession session) {
        List<ItemStack> out = new ArrayList<>();
        Set<Material> seen = new HashSet<>();
        for (ItemStack item : getPlayer().getInventory().getStorageContents()) {
            if (!KitItems.empty(item) && seen.add(item.getType())) {
                out.add(item);
            }
        }
        for (int i = 3; i >= 0; i--) {
            ItemStack piece = session.getArmor()[i];
            if (!KitItems.empty(piece) && seen.add(piece.getType())) {
                out.add(piece);
            }
        }
        if (!KitItems.empty(session.getOffhand()) && seen.add(session.getOffhand().getType())) {
            out.add(session.getOffhand());
        }
        return out;
    }

    private void drawIconPicker(EditSession session) {
        List<ItemStack> items = kitItems(session);
        int pages = Math.max(1, (items.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        iconPage = Math.max(0, Math.min(iconPage, pages - 1));
        int[] slots = innerSlots(6);
        for (int i = 0; i < slots.length; i++) {
            int index = iconPage * PAGE_SIZE + i;
            if (index >= items.size()) {
                break;
            }
            ItemStack item = items.get(index).clone();
            item.setAmount(1);
            Material type = item.getType();
            set(slots[i], EditorButtons.show(item, List.of("<yellow>Click to set as kit icon")), Click.of(() -> {
                EditorButtons.confirm(getPlayer());
                session.setIcon(type);
                view = View.OPTIONS;
                refresh();
            }));
        }
        drawPaging(iconPage, pages, value -> iconPage = value);
    }

    // ---- control row ----------------------------------------------------------------------

    private void drawControls(EditSession session) {
        Player player = getPlayer();
        set(BACK, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Back"),
                "<white>Save and return to your kits"), Click.of(() -> closeThen(() -> editors().saveAndList(player))));
        for (int i = 0; i < 4; i++) {
            int index = ARMOR_INDEX[i];
            String label = ARMOR_NAMES[i];
            ItemStack piece = session.getArmor()[index];
            ItemStack icon = KitItems.empty(piece)
                    ? Buttons.make(i == 1 ? Material.CYAN_STAINED_GLASS_PANE : i == 3 ? Material.PURPLE_STAINED_GLASS_PANE
                            : Material.GRAY_STAINED_GLASS_PANE, Buttons.title("<aqua>", label + " Slot"),
                    "", "<white>Click while holding armour", "<white>to equip it.")
                    : EditorButtons.show(piece, List.of("<gray>Left click: pick up", "<gray>Right click: edit", "<gray>Shift click: remove"));
            set(ARMOR_START + i, icon, event -> clickArmor(event, index, label));
        }
        ItemStack offhand = session.getOffhand();
        set(OFFHAND, KitItems.empty(offhand)
                ? Buttons.make(Material.BLACK_STAINED_GLASS_PANE, Buttons.title("<aqua>", "Offhand Slot"),
                "", "<white>Click while holding an item", "<white>to set the off hand.")
                : EditorButtons.show(offhand, List.of("<gray>Left click: pick up", "<gray>Right click: edit", "<gray>Shift click: remove")),
                event -> clickOffhand(event));
        String hint = view == View.OPTIONS ? "Click to return to items" : view == View.ICON ? "Click to return to kit options" : "Click for kit options";
        set(SETTINGS, EditorButtons.glint(Buttons.make(Material.BOOK, Buttons.title("<yellow>", "Kit Settings"), "", "<gray>" + hint),
                view != View.ITEMS), Click.of(() -> {
            EditorButtons.click(player);
            view = view == View.ICON ? View.OPTIONS : view == View.OPTIONS ? View.ITEMS : View.OPTIONS;
            refresh();
        }));
        set(SAVE, Buttons.make(Material.LIME_WOOL, Buttons.title("<green>", "Save & Exit"), "", "<gray>Save and close the editor."),
                Click.of(() -> {
                    EditorButtons.confirm(player);
                    closeThen(() -> editors().save(player));
                }));
        set(DISCARD, Buttons.make(Material.RED_WOOL, Buttons.title("<red>", "Discard Changes"),
                "", "<gray>Return to your kits without saving.", "", "<red>Click to discard"), Click.of(() -> {
            EditorButtons.click(player);
            closeThen(() -> editors().discardAndList(player));
        }));
    }

    private void clickArmor(InventoryClickEvent event, int index, String label) {
        Player player = getPlayer();
        EditSession session = session();
        if (session == null) {
            return;
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack current = session.getArmor()[index];
        boolean hasCursor = !KitItems.empty(cursor);
        boolean hasCurrent = !KitItems.empty(current);
        if (event.getClick().isShiftClick() && !hasCursor) {
            if (hasCurrent && toStorage(player, current)) {
                session.getArmor()[index] = null;
                EditorButtons.click(player);
                refresh();
            } else {
                EditorButtons.deny(player);
            }
        } else if (Click.right(event) && !hasCursor && hasCurrent) {
            EditorButtons.click(player);
            new ItemOptionsMenu(player, current, item -> {
                session.getArmor()[index] = item;
                editors().reopen(player);
            }).open();
        } else if (hasCursor && KitItems.armorSlot(cursor.getType()) != index) {
            EditorButtons.deny(player);
            plugin.getMessages().send(player, "editor.wrong-armor-slot", "slot", label.toLowerCase(Locale.ROOT));
        } else if (hasCursor && cursor.getAmount() > 1 && hasCurrent) {
            EditorButtons.deny(player);
        } else {
            ItemStack equip = null;
            ItemStack rest = hasCurrent ? current.clone() : null;
            if (hasCursor) {
                equip = cursor.clone();
                equip.setAmount(1);
                if (cursor.getAmount() > 1) {
                    rest = cursor.clone();
                    rest.setAmount(cursor.getAmount() - 1);
                }
            }
            session.getArmor()[index] = equip;
            player.setItemOnCursor(rest);
            EditorButtons.click(player);
            refresh();
        }
    }

    private void clickOffhand(InventoryClickEvent event) {
        Player player = getPlayer();
        EditSession session = session();
        if (session == null) {
            return;
        }
        ItemStack cursor = player.getItemOnCursor();
        ItemStack current = session.getOffhand();
        boolean hasCursor = !KitItems.empty(cursor);
        boolean hasCurrent = !KitItems.empty(current);
        if (event.getClick().isShiftClick() && !hasCursor) {
            if (hasCurrent && toStorage(player, current)) {
                session.setOffhand(null);
                EditorButtons.click(player);
                refresh();
            } else {
                EditorButtons.deny(player);
            }
        } else if (Click.right(event) && !hasCursor && hasCurrent) {
            EditorButtons.click(player);
            new ItemOptionsMenu(player, current, item -> {
                session.setOffhand(item);
                editors().reopen(player);
            }).open();
        } else {
            session.setOffhand(hasCursor ? cursor.clone() : null);
            player.setItemOnCursor(hasCurrent ? current.clone() : null);
            EditorButtons.click(player);
            refresh();
        }
    }

    /** Moves an item into the first empty storage slot; false, telling the player, when there is none. */
    private boolean toStorage(Player player, ItemStack item) {
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < 36; i++) {
            if (KitItems.empty(inventory.getItem(i))) {
                inventory.setItem(i, item.clone());
                return true;
            }
        }
        plugin.getMessages().send(player, "editor.inventory-full");
        return false;
    }

    // ---- the player's inventory -------------------------------------------------------------

    @Override
    public boolean onClick(InventoryClickEvent event) {
        Player player = getPlayer();
        int raw = event.getRawSlot();
        if (raw < 0) {
            event.setCancelled(true);
            if (!KitItems.empty(player.getItemOnCursor())) {
                player.setItemOnCursor(null);
                EditorButtons.click(player);
            }
            return false;
        }
        if (raw < size() || event.getClickedInventory() != player.getInventory()) {
            return false;
        }
        int slot = event.getSlot();
        ClickType click = event.getClick();
        PlayerInventory inventory = player.getInventory();
        ItemStack current = slot < 36 ? inventory.getItem(slot) : null;
        if (click.isShiftClick()) {
            event.setCancelled(true);
            if (!KitItems.empty(current)) {
                inventory.setItem(slot, null);
                EditorButtons.click(player);
            }
        } else if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            event.setCancelled(true);
            if (!KitItems.empty(current)) {
                if (click == ClickType.CONTROL_DROP || current.getAmount() <= 1) {
                    inventory.setItem(slot, null);
                } else {
                    ItemStack less = current.clone();
                    less.setAmount(current.getAmount() - 1);
                    inventory.setItem(slot, less);
                }
                EditorButtons.click(player);
            }
        } else if (click == ClickType.MIDDLE) {
            event.setCancelled(true);
            if (!KitItems.empty(current) && KitItems.empty(player.getItemOnCursor())) {
                EditorButtons.click(player);
                ItemStack original = current.clone();
                new ItemOptionsMenu(player, original, item -> {
                    ItemStack now = inventory.getItem(slot);
                    if (item == null) {
                        if (original.isSimilar(now)) {
                            inventory.setItem(slot, null);
                        }
                        editors().reopen(player);
                    } else if (original.isSimilar(now)) {
                        inventory.setItem(slot, item);
                        editors().reopen(player);
                    } else {
                        giveToKit(player, item);
                    }
                }).open();
            }
        } else if (click == ClickType.NUMBER_KEY || click == ClickType.SWAP_OFFHAND || slot >= 36) {
            event.setCancelled(true);
        }
        return false;
    }

    /** Drags may spread items over the inventory, never into the menu. */
    @Override
    public boolean onDrag(InventoryDragEvent event) {
        for (int raw : event.getRawSlots()) {
            if (raw < size()) {
                return false;
            }
        }
        return true;
    }

    private enum View {
        ITEMS,
        OPTIONS,
        ICON
    }
}
