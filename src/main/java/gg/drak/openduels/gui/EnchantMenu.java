package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.util.Text;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The enchantments an item may carry. Left click adds one (choosing the level when it has
 * more than one) or changes the level of one already on; right click removes it. Done
 * hands the enchanted item back; Back leaves it as it was.
 */
public final class EnchantMenu extends PagedMenu<Enchantment> implements EditorScreen {
    private final ItemStack item;
    private final Consumer<ItemStack> done;
    private final Runnable back;

    public EnchantMenu(Player player, ItemStack item, Consumer<ItemStack> done, Runnable back) {
        super(player, "Enchantments", "<light_purple>", 6);
        this.item = item.clone();
        this.done = done;
        this.back = back;
    }

    ItemStack item() {
        return item;
    }

    @Override
    protected List<Enchantment> entries() {
        List<Enchantment> out = KitEnchants.allowed(item.getType());
        for (Enchantment applied : item.getEnchantments().keySet()) {
            if (!out.contains(applied)) {
                out.add(applied);
            }
        }
        return out;
    }

    static String name(Enchantment enchantment) {
        return Text.pretty(enchantment.getKey().getKey());
    }

    @Override
    protected ItemStack render(Enchantment enchantment) {
        boolean applied = item.containsEnchantment(enchantment);
        List<String> lore = new ArrayList<>();
        lore.add(Buttons.line("<light_purple>", "Max level", KitEnchants.roman(KitEnchants.maxLevel(enchantment))));
        lore.add("");
        if (applied) {
            lore.add(Buttons.line("<green>", "Applied", KitEnchants.roman(item.getEnchantmentLevel(enchantment))));
            lore.add("<yellow>Left click to change the level");
            lore.add("<red>Right click to remove");
        } else {
            lore.add("<yellow>Click to add");
        }
        ItemStack book = Buttons.make(applied ? Material.ENCHANTED_BOOK : Material.BOOK,
                (applied ? "<green>" : "<white>") + Text.smallCaps(name(enchantment)), lore);
        return EditorButtons.glint(book, applied);
    }

    @Override
    protected void click(Enchantment enchantment, InventoryClickEvent event) {
        Player player = getPlayer();
        boolean applied = item.containsEnchantment(enchantment);
        EditorButtons.click(player);
        if (applied && Click.right(event)) {
            item.removeEnchantment(enchantment);
            refresh();
        } else if (!applied && KitEnchants.maxLevel(enchantment) == 1) {
            KitEnchants.apply(item, enchantment, 1);
            refresh();
        } else {
            new EnchantLevelMenu(player, this, enchantment).open();
        }
    }

    @Override
    protected void chrome() {
        Player player = getPlayer();
        set(4, EditorButtons.show(item, List.of()));
        set(45, EditorButtons.back("Go back without enchanting"), Click.of(back));
        set(47, Buttons.make(Material.GRINDSTONE, Buttons.title("<red>", "Remove All"), "<white>Clear every enchantment"), Click.of(() -> {
            EditorButtons.click(player);
            for (Enchantment enchantment : new ArrayList<>(item.getEnchantments().keySet())) {
                item.removeEnchantment(enchantment);
            }
            refresh();
        }));
        set(51, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Done"), "<white>Apply these enchantments"), Click.of(() -> {
            EditorButtons.confirm(player);
            done.accept(item.clone());
        }));
    }
}
