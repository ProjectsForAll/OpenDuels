package gg.drak.openduels.gui;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The custom kit item palette: every item a custom kit may hold. Clicking gives the item to
 * the builder's inventory, where it can be arranged after closing the menu.
 */
public final class PaletteMenu extends PagedMenu<ItemStack> {
    public PaletteMenu(Player player) {
        super(player, "Item Palette", "<aqua>", 6);
    }

    @Override
    protected List<ItemStack> entries() {
        return plugin.getKits().palette();
    }

    @Override
    protected ItemStack render(ItemStack item) {
        List<String> lore = item.getMaxStackSize() > 1
                ? List.of("", "<white>Left click to take a stack", "<white>Right click to take one", "<gray>Drop an item to remove it")
                : List.of("", "<white>Click to take this item", "<gray>Drop an item to remove it");
        return Buttons.withLore(item, lore);
    }

    @Override
    protected void click(ItemStack item, InventoryClickEvent event) {
        if (!plugin.getEditors().isBuildingCustom(getPlayer())) {
            closeThen(null);
            return;
        }
        ItemStack given = item.clone();
        if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
            given.setAmount(1);
        }
        getPlayer().getInventory().addItem(given);
    }

    @Override
    protected void chrome() {
        set(bottomCentre() - 3, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Save Kit"),
                "<white>Save the items in your inventory"), Click.of(() -> closeThen(() -> plugin.getEditors().save(getPlayer()))));
        set(bottomCentre() + 3, Buttons.make(Material.RED_DYE, Buttons.title("<red>", "Cancel"),
                "<white>Leave without saving"), Click.of(() -> closeThen(() -> plugin.getEditors().cancel(getPlayer(), true))));
        set(bottomCentre(), Buttons.make(Material.CHEST, Buttons.title("<aqua>", "Arrange Items"),
                "<white>Close this menu to move items around",
                "<white>Reopen it with /customkit palette"), Click.of(() -> closeThen(null)));
    }
}
