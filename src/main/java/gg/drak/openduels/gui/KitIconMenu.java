package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.profile.EditSession;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Picks the custom kit's icon from the distinct item types in the kit. */
public final class KitIconMenu extends PagedMenu<ItemStack> implements EditorScreen {
    public KitIconMenu(Player player) {
        super(player, "Pick Kit Icon", "<dark_aqua>", 6);
    }

    /** Distinct item types in the kit: storage, then armour from the helmet down, then the off hand. */
    static List<ItemStack> kitItems(EditSession session) {
        List<ItemStack> out = new ArrayList<>();
        Set<Material> seen = new HashSet<>();
        for (ItemStack item : session.getStorage()) {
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

    @Override
    protected List<ItemStack> entries() {
        EditSession session = plugin.getEditors().custom(getPlayer());
        return session == null ? new ArrayList<>() : kitItems(session);
    }

    @Override
    protected ItemStack render(ItemStack entry) {
        ItemStack shown = entry.clone();
        shown.setAmount(1);
        return EditorButtons.show(shown, List.of("<yellow>Click to set as kit icon"));
    }

    @Override
    protected void click(ItemStack entry, InventoryClickEvent event) {
        EditSession session = plugin.getEditors().custom(getPlayer());
        if (session == null) {
            return;
        }
        EditorButtons.confirm(getPlayer());
        session.setIcon(entry.getType());
        plugin.getEditors().reopen(getPlayer());
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), EditorButtons.back("Return to the kit editor"), Click.of(() -> plugin.getEditors().reopen(getPlayer())));
    }
}
