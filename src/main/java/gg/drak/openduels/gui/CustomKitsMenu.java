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
 * A player's custom kit slots, as in PeakPVP Practice: unlocked slots open the editor,
 * locked slots say how to get more. Saved kits also take a right click for their match
 * settings and a shift right click to delete.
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
        for (int slot = 1; slot <= plugin.getEditors().shownSlots(); slot++) {
            slots.add(slot);
        }
        return slots;
    }

    @Override
    protected ItemStack render(Integer slot) {
        if (slot > plugin.getEditors().allowedSlots(getPlayer())) {
            return Buttons.make(Material.GRAY_STAINED_GLASS_PANE, Buttons.title("<dark_gray>", "Locked Slot " + slot),
                    "", "<gray>You have not unlocked this slot.");
        }
        CustomKit kit = profile() == null ? null : profile().customKit(slot);
        if (kit == null || kit.getKit().isEmpty()) {
            return Buttons.make(Material.WRITABLE_BOOK, Buttons.title("<gray>", "Slot " + slot), "", "<yellow>Click to create a kit");
        }
        return Buttons.make(kit.icon(), "<green><bold>" + Buttons.upper(kit.getName()),
                Buttons.line("<green>", "Slot", slot),
                Buttons.line("<green>", "Rounds", "Best of " + kit.getRules().getRounds()),
                "",
                "<yellow>Left click to edit",
                "<white>Right click for match settings",
                "<red>Shift right click to delete");
    }

    @Override
    protected void click(Integer slot, InventoryClickEvent event) {
        Profile profile = profile();
        Player player = getPlayer();
        if (profile == null) {
            return;
        }
        if (slot > plugin.getEditors().allowedSlots(player)) {
            EditorButtons.deny(player);
            plugin.getMessages().send(player, "editor.custom-locked", "slot", slot);
            return;
        }
        CustomKit kit = profile.customKit(slot);
        if (kit != null && event.getClick() == ClickType.SHIFT_RIGHT) {
            plugin.getProfiles().deleteCustomKit(profile, kit);
            plugin.getMessages().send(player, "editor.custom-deleted", "name", kit.getName());
            refresh();
        } else if (kit != null && Click.right(event)) {
            EditorButtons.click(player);
            new CustomKitSettingsMenu(player, kit.getRules(), () -> plugin.getProfiles().saveCustomKit(profile, kit),
                    () -> new CustomKitsMenu(player).open()).open();
        } else {
            closeThen(() -> plugin.getEditors().startCustom(player, slot));
        }
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
