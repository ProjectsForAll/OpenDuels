package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * A player's custom kit slots. Saved kits can be edited, have their rules changed, or be
 * deleted; empty slots start the builder.
 */
public final class CustomKitsMenu extends PagedMenu<Integer> {
    public CustomKitsMenu(Player player) {
        super(player, "Custom Kits", "<green>", 4);
    }

    private Profile profile() {
        return plugin.getProfiles().get(getPlayer());
    }

    @Override
    protected List<Integer> entries() {
        List<Integer> slots = new ArrayList<>();
        for (int slot = 1; slot <= plugin.getMainConfig().maxCustomKits(); slot++) {
            slots.add(slot);
        }
        return slots;
    }

    @Override
    protected ItemStack render(Integer slot) {
        CustomKit kit = profile() == null ? null : profile().customKit(slot);
        if (kit == null) {
            return Buttons.make(Material.LIME_STAINED_GLASS_PANE, Buttons.title("<green>", "Empty Slot " + slot),
                    "<white>Click to build a new kit");
        }
        return Buttons.make(kit.icon(), "<green><bold>" + Buttons.upper(kit.getName()),
                Buttons.line("<green>", "Slot", slot),
                Buttons.line("<green>", "Rounds", kit.getRules().getRounds()),
                "",
                "<white>Left click to edit the items",
                "<white>Right click to change the rules",
                "<red>Shift right click to delete");
    }

    @Override
    protected void click(Integer slot, InventoryClickEvent event) {
        Profile profile = profile();
        if (profile == null) {
            return;
        }
        CustomKit kit = profile.customKit(slot);
        Player player = getPlayer();
        if (kit == null) {
            closeThen(() -> plugin.getEditors().startCustom(player, slot, "Kit " + slot));
        } else if (event.getClick() == ClickType.SHIFT_RIGHT) {
            plugin.getProfiles().deleteCustomKit(profile, kit);
            plugin.getMessages().send(player, "editor.custom-deleted", "name", kit.getName());
            refresh();
        } else if (Click.right(event)) {
            new CustomKitSettingsMenu(player, kit).open();
        } else {
            closeThen(() -> plugin.getEditors().startCustom(player, slot, kit.getName()));
        }
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
