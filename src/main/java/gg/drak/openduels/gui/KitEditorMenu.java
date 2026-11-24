package gg.drak.openduels.gui;

import gg.drak.openduels.kit.Layout;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Picks a preset kit to rearrange in the layout editor. */
public final class KitEditorMenu extends PagedMenu<Mode> {
    public KitEditorMenu(Player player) {
        super(player, "Kit Editor", "<light_purple>", 5);
    }

    @Override
    protected List<Mode> entries() {
        return new ArrayList<>(plugin.getModes().presets());
    }

    @Override
    protected ItemStack render(Mode mode) {
        Profile profile = plugin.getProfiles().get(getPlayer());
        Layout layout = profile == null ? null : profile.getLayouts().get(mode.getId());
        boolean custom = layout != null && layout.fits(mode.kit());
        List<String> lore = new ArrayList<>();
        lore.add(Buttons.line("<light_purple>", "Layout", custom ? "Your own" : "Default"));
        lore.add("");
        lore.add("<green>Click to edit this kit's layout");
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), lore);
    }

    @Override
    protected void click(Mode mode, InventoryClickEvent event) {
        closeThen(() -> plugin.getEditors().startLayout(getPlayer(), mode));
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
