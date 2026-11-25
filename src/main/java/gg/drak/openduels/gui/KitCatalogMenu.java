package gg.drak.openduels.gui;

import gg.drak.openduels.kit.ItemCatalog;
import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.profile.EditSession;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The custom kit editor's item browser: categories along the top row, the category's items
 * (28 a page) below. Opened from an empty kit slot it fills that slot and returns to the
 * editor; opened from Add Items it keeps adding to the first free storage slots.
 */
public final class KitCatalogMenu extends Menu implements EditorScreen {
    private static final int PAGE_SIZE = 28;
    private static final int PREVIOUS = 27;
    private static final int NEXT = 35;

    /** The kit position to fill, or {@link EditSession#NONE} to add to free storage slots. */
    private final int target;
    private ItemCatalog.Category category = ItemCatalog.Category.WEAPONS;
    private int page;

    public KitCatalogMenu(Player player, int target) {
        super(player, target == EditSession.NONE ? "Add Items" : "Pick an Item", "<aqua>", 6);
        this.target = target;
    }

    private EditSession session() {
        return plugin.getEditors().custom(getPlayer());
    }

    @Override
    protected void draw() {
        ItemCatalog.Category[] categories = ItemCatalog.Category.values();
        for (int i = 0; i < categories.length && i < 9; i++) {
            ItemCatalog.Category cat = categories[i];
            boolean active = cat == category;
            ItemStack icon = Buttons.make(cat.getIcon(), Buttons.title(active ? "<yellow>" : "<white>", cat.getLabel()),
                    "", Buttons.line("<gray>", "Items", ItemCatalog.items(cat).size()),
                    "", active ? "<green>Currently browsing" : "<yellow>Click to browse");
            set(i, EditorButtons.glint(icon, active), Click.of(() -> {
                EditorButtons.click(getPlayer());
                if (category != cat) {
                    page = 0;
                }
                category = cat;
                refresh();
            }));
        }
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
            set(slots[i], icon(template), event -> click(template, event));
        }
        drawPaging(pages);
        set(bottomCentre(), EditorButtons.back("Return to the kit editor"), Click.of(() -> {
            EditorButtons.click(getPlayer());
            plugin.getEditors().reopen(getPlayer());
        }));
    }

    private void drawPaging(int pages) {
        if (pages <= 1) {
            return;
        }
        String where = "<white>Page " + (page + 1) + "/" + pages;
        if (page > 0) {
            set(PREVIOUS, Buttons.make(Material.ARROW, Buttons.title("<yellow>", "Previous Page"),
                    "<white>Click: previous page", "<white>Shift click: first page", "", where), event -> {
                page = event.getClick().isShiftClick() ? 0 : page - 1;
                EditorButtons.click(getPlayer());
                refresh();
            });
        }
        if (page < pages - 1) {
            set(NEXT, Buttons.make(Material.SPECTRAL_ARROW, Buttons.title("<yellow>", "Next Page"),
                    "<white>Click: next page", "<white>Shift click: last page", "", where), event -> {
                page = event.getClick().isShiftClick() ? pages - 1 : page + 1;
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

    private ItemStack icon(ItemStack template) {
        List<String> lore = new ArrayList<>();
        lore.add("<green>Left click: add one");
        if (stackable(template)) {
            lore.add("<green>Shift click: add a full stack");
            lore.add("<yellow>Right click: choose an amount");
        } else if (enchantable(template)) {
            lore.add("<yellow>Right click: enchant, then add");
        }
        return EditorButtons.show(template, lore);
    }

    private void click(ItemStack template, InventoryClickEvent event) {
        Player player = getPlayer();
        ItemStack stack = template.clone();
        Runnable here = this::open;
        if (Click.right(event)) {
            if (stackable(template)) {
                EditorButtons.click(player);
                stack.setAmount(stack.getMaxStackSize());
                new QuantityMenu(player, stack, this::addThenReturn, here).open();
            } else if (enchantable(template)) {
                EditorButtons.click(player);
                new EnchantMenu(player, stack, this::addThenReturn, here).open();
            } else {
                EditorButtons.deny(player);
            }
            return;
        }
        stack.setAmount(event.getClick().isShiftClick() ? stack.getMaxStackSize() : 1);
        if (add(stack) && target != EditSession.NONE) {
            plugin.getEditors().reopen(player);
        }
    }

    /** Adds an item chosen in a sub-menu, then shows the editor or this browser again. */
    private void addThenReturn(ItemStack item) {
        if (add(item) && target != EditSession.NONE) {
            plugin.getEditors().reopen(getPlayer());
        } else {
            open();
        }
    }

    /**
     * Puts the item in the target slot when it is still empty and the item fits there,
     * otherwise adds it to the kit's storage. False, telling the player, when it did not fit.
     */
    private boolean add(ItemStack item) {
        Player player = getPlayer();
        EditSession session = session();
        if (session == null) {
            return false;
        }
        if (target != EditSession.NONE && KitItems.empty(session.get(target))) {
            if (target >= EditSession.ARMOR_START && target < EditSession.OFFHAND
                    && KitItems.armorSlot(item.getType()) != target - EditSession.ARMOR_START) {
                EditorButtons.deny(player);
                plugin.getMessages().send(player, "editor.wrong-armor-slot", "slot", CustomKitEditorMenu.positionName(target));
                return false;
            }
            ItemStack placed = item.clone();
            if (target >= EditSession.ARMOR_START && target < EditSession.OFFHAND) {
                placed.setAmount(1);
            }
            session.put(target, placed);
            EditorButtons.confirm(player);
            return true;
        }
        if (!KitItems.add(session.getStorage(), item)) {
            EditorButtons.deny(player);
            plugin.getMessages().send(player, "editor.inventory-full");
            return false;
        }
        EditorButtons.confirm(player);
        return true;
    }
}
