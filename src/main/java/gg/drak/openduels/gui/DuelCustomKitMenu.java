package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The sender's custom kits, reached from the Custom Kits button of {@link DuelMenu}. Only
 * kits with items in an unlocked slot are listed. Left click sends the duel with the kit's
 * items and match settings; right click changes those settings first.
 */
public final class DuelCustomKitMenu extends PagedMenu<CustomKit> {
    private final Player target;

    public DuelCustomKitMenu(Player player, Player target) {
        super(player, "Duel " + target.getName() + " - Custom", "<green>", 4);
        this.target = target;
    }

    @Override
    protected List<CustomKit> entries() {
        Profile profile = plugin.getProfiles().get(getPlayer());
        List<CustomKit> out = new ArrayList<>();
        if (profile == null) {
            return out;
        }
        int allowed = plugin.getEditors().allowedSlots(getPlayer());
        for (CustomKit kit : profile.getCustomKits()) {
            if (kit.getSlot() <= allowed && !kit.getKit().isEmpty()) {
                out.add(kit);
            }
        }
        out.sort(Comparator.comparingInt(CustomKit::getSlot));
        return out;
    }

    @Override
    protected ItemStack render(CustomKit kit) {
        List<String> lore = new ArrayList<>();
        lore.add(Buttons.line("<green>", "Rounds", "Best of " + kit.getRules().getRounds()));
        lore.add("");
        lore.add(plugin.getArenas().hasArenaFor(kit.toMode()) ? "<yellow>Left click to send the duel" : "<red>No arena is set up for custom kits");
        lore.add("<white>Right click for match settings");
        return Buttons.make(kit.icon(), "<green><bold>" + Buttons.upper(kit.getName()), lore);
    }

    @Override
    protected void click(CustomKit kit, InventoryClickEvent event) {
        Player player = getPlayer();
        if (Click.right(event)) {
            Profile profile = plugin.getProfiles().get(player);
            if (profile == null) {
                return;
            }
            EditorButtons.click(player);
            new CustomKitSettingsMenu(player, kit.getRules(), () -> plugin.getProfiles().saveCustomKit(profile, kit),
                    () -> new DuelCustomKitMenu(player, target).open()).open();
            return;
        }
        Mode mode = kit.toMode();
        closeThen(() -> {
            if (target.isOnline()) {
                plugin.getDuels().send(player, target, mode);
            }
        });
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.back(), Click.of(() -> new DuelMenu(getPlayer(), target).open()));
    }
}
