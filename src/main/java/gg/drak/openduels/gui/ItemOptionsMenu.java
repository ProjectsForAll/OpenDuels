package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.kit.KitItems;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * What can be done to one item of a custom kit: enchant it, change its potion durations,
 * change its quantity, or delete it. {@code apply} receives the changed item, or null for
 * delete, and returns to the editor.
 */
public final class ItemOptionsMenu extends Menu implements EditorScreen {
    private final ItemStack item;
    private final Consumer<ItemStack> apply;

    public ItemOptionsMenu(Player player, ItemStack item, Consumer<ItemStack> apply) {
        super(player, "Item Options", "<dark_aqua>", 3);
        this.item = item.clone();
        this.apply = apply;
    }

    @Override
    protected void draw() {
        Player player = getPlayer();
        Runnable here = this::open;
        set(4, EditorButtons.show(item, List.of()));
        if (KitEnchants.canEdit(item)) {
            set(11, EditorButtons.glint(Buttons.make(Material.ENCHANTED_BOOK, Buttons.title("<light_purple>", "Edit Enchantments"),
                    "<white>Add or remove enchantments", "", "<yellow>Click to edit"), true), Click.of(() -> {
                EditorButtons.click(player);
                new EnchantMenu(player, item, apply, here).open();
            }));
        }
        if (KitItems.hasPotionEffects(item)) {
            List<String> lore = new ArrayList<>();
            for (PotionEffect effect : KitItems.potionEffects(item)) {
                lore.add("<white>" + PotionEffectsMenu.effectName(effect.getType()) + ": " + KitItems.duration(effect.getDuration()));
            }
            lore.add("");
            lore.add("<yellow>Click to edit");
            set(12, Buttons.make(Material.CLOCK, Buttons.title("<aqua>", "Edit Potion Duration"), lore), Click.of(() -> {
                EditorButtons.click(player);
                new PotionDurationMenu(player, item, apply, here).open();
            }));
        }
        boolean stackable = item.getMaxStackSize() > 1;
        set(13, Buttons.make(Material.ARROW, Buttons.title(stackable ? "<green>" : "<gray>", "Edit Quantity"),
                stackable ? Buttons.lore(Buttons.line("<green>", "Current", item.getAmount() + "/" + item.getMaxStackSize()), "", "<yellow>Click to adjust")
                        : Buttons.lore("<red>This item cannot be stacked")), Click.of(() -> {
            if (!stackable) {
                EditorButtons.deny(player);
                return;
            }
            EditorButtons.click(player);
            new QuantityMenu(player, item, apply, here).open();
        }));
        set(15, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Delete Item"),
                "<white>Remove this item from the kit", "", "<red>Click to delete"), Click.of(() -> {
            EditorButtons.click(player);
            apply.accept(null);
        }));
        set(18, EditorButtons.back("Return to the kit editor"), Click.of(() -> plugin.getEditors().reopen(player)));
    }
}
