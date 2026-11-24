package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.util.Text;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

/** Buttons and sounds shared by the custom kit editor menus. */
@UtilityClass
public class EditorButtons {
    public static ItemStack filler() {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        pane.editMeta(meta -> meta.setHideTooltip(true));
        return pane;
    }

    public static ItemStack glint(ItemStack item, boolean glint) {
        if (glint) {
            item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        }
        return item;
    }

    /**
     * A kit item as a menu button: its own name (or its material's), its own lore, then
     * {@code extra}. Attribute lines are hidden so the hints stay readable.
     */
    public static ItemStack show(ItemStack item, List<String> extra) {
        ItemStack shown = item.clone();
        String name = KitItems.name(item);
        shown.editMeta(meta -> {
            if (!meta.hasDisplayName()) {
                meta.displayName(Text.item("<white>" + Text.smallCaps(name)));
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        });
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.addAll(extra);
        return Buttons.withLore(shown, lore);
    }

    /** A {@code +n} or {@code -n} button; grey when it would change nothing. */
    public static ItemStack adjust(int delta, boolean changes, String label) {
        Material material = !changes ? Material.GRAY_STAINED_GLASS_PANE
                : delta > 0 ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
        String color = !changes ? "<dark_gray>" : delta > 0 ? "<green>" : "<red>";
        ItemStack item = Buttons.make(material, color + "<bold>" + label + "</bold>");
        if (changes) {
            item.setAmount(Math.max(1, Math.min(64, Math.abs(delta))));
        }
        return item;
    }

    public static ItemStack back(String where) {
        return Buttons.make(Material.ARROW, Buttons.title("<red>", "Back"), "<white>" + where);
    }

    public static void click(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.6F, 1.2F);
    }

    public static void confirm(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6F, 1.4F);
    }

    public static void deny(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6F, 1F);
    }
}
