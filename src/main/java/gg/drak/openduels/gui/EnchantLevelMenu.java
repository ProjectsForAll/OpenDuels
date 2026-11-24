package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.util.Text;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Picks the level of one enchantment, from I up to its custom kit maximum. */
public final class EnchantLevelMenu extends Menu implements EditorScreen {
    private static final int[] DELTAS = {-5, -2, -1, 0, 1, 2, 5};

    private final EnchantMenu parent;
    private final Enchantment enchantment;
    private final int max;
    private int level;

    public EnchantLevelMenu(Player player, EnchantMenu parent, Enchantment enchantment) {
        super(player, EnchantMenu.name(enchantment) + " Level", "<light_purple>", 3);
        this.parent = parent;
        this.enchantment = enchantment;
        this.max = KitEnchants.maxLevel(enchantment);
        this.level = Math.max(1, Math.min(max, parent.item().getEnchantmentLevel(enchantment)));
    }

    @Override
    protected void draw() {
        Player player = getPlayer();
        for (int i = 0; i < DELTAS.length; i++) {
            int delta = DELTAS[i];
            int slot = 10 + i;
            if (delta == 0) {
                ItemStack book = Buttons.make(Material.ENCHANTED_BOOK,
                        "<light_purple>" + Text.smallCaps(EnchantMenu.name(enchantment)) + " " + KitEnchants.roman(level),
                        List.of("", Buttons.line("<yellow>", "Level", level + "/" + max)));
                set(slot, EditorButtons.glint(book, true));
                continue;
            }
            int next = Math.max(1, Math.min(max, level + delta));
            set(slot, EditorButtons.adjust(delta, next != level, (delta > 0 ? "+" : "") + delta), Click.of(() -> {
                if (next == level) {
                    EditorButtons.deny(player);
                    return;
                }
                EditorButtons.click(player);
                level = next;
                refresh();
            }));
        }
        set(22, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Confirm"), "<white>Apply level " + KitEnchants.roman(level)),
                Click.of(() -> {
                    EditorButtons.confirm(player);
                    KitEnchants.apply(parent.item(), enchantment, level);
                    parent.open();
                }));
        set(18, EditorButtons.back("Back to the enchantments"), Click.of(parent::open));
    }
}
