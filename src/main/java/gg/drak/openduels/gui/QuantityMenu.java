package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitItems;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Sets how many of an item the kit holds, 1 to a full stack. Blocks can also be made
 * infinite: in a match the stack is topped up after every placement.
 */
public final class QuantityMenu extends Menu implements EditorScreen {
    private static final int[] DELTAS = {-10, -5, -1, 0, 1, 5, 10};

    private final ItemStack item;
    private final Consumer<ItemStack> done;
    private final Runnable back;
    private final int max;
    private int amount;
    private boolean infinite;

    public QuantityMenu(Player player, ItemStack item, Consumer<ItemStack> done, Runnable back) {
        super(player, "Edit Quantity", "<dark_aqua>", 3);
        this.item = item.clone();
        this.done = done;
        this.back = back;
        this.max = item.getMaxStackSize();
        this.amount = Math.max(1, Math.min(max, item.getAmount()));
        this.infinite = KitItems.isInfinite(item);
    }

    @Override
    protected void draw() {
        Player player = getPlayer();
        for (int i = 0; i < DELTAS.length; i++) {
            int delta = DELTAS[i];
            int slot = 10 + i;
            if (delta == 0) {
                ItemStack preview = item.clone();
                preview.setAmount(amount);
                set(slot, EditorButtons.show(preview, List.of(Buttons.line("<yellow>", "Amount", (infinite ? "∞" : String.valueOf(amount)) + "/" + max))));
                continue;
            }
            int next = Math.max(1, Math.min(max, amount + delta));
            set(slot, EditorButtons.adjust(delta, next != amount, (delta > 0 ? "+" : "") + delta), Click.of(() -> {
                if (next == amount) {
                    EditorButtons.deny(player);
                    return;
                }
                EditorButtons.click(player);
                amount = next;
                if (amount < max) {
                    infinite = false;
                }
                refresh();
            }));
        }
        if (item.getType().isBlock()) {
            set(19, EditorButtons.glint(Buttons.make(infinite ? Material.NETHER_STAR : Material.COAL,
                    Buttons.title(infinite ? "<green>" : "<gray>", "Infinite"),
                    Buttons.line(infinite ? "<green>" : "<red>", "Currently", infinite ? "Enabled" : "Disabled"),
                    "", "<white>The stack stays full", "<white>during matches.", "", "<yellow>Click to toggle"), infinite), Click.of(() -> {
                EditorButtons.click(player);
                infinite = !infinite;
                if (infinite) {
                    amount = max;
                }
                refresh();
            }));
        }
        set(22, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Confirm"),
                "<white>Set the quantity to " + (infinite ? "∞ (" + max + ")" : String.valueOf(amount))), Click.of(() -> {
            EditorButtons.confirm(player);
            ItemStack result = item.clone();
            result.setAmount(amount);
            KitItems.setInfinite(result, infinite);
            done.accept(result);
        }));
        set(18, EditorButtons.back("Go back without changing it"), Click.of(back));
    }
}
