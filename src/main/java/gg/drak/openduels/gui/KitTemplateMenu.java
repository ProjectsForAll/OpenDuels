package gg.drak.openduels.gui;

import gg.drak.openduels.mode.Mode;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Starts a custom kit from a preset: its items, armour, off hand and match rules. */
public final class KitTemplateMenu extends PagedMenu<Mode> implements EditorScreen {
    public KitTemplateMenu(Player player) {
        super(player, "Load Template", "<yellow>", 5);
    }

    @Override
    protected List<Mode> entries() {
        return new ArrayList<>(plugin.getModes().presets());
    }

    @Override
    protected ItemStack render(Mode mode) {
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()),
                "<white>Replaces the kit's items", "<white>and match settings.", "", "<yellow>Click to load");
    }

    @Override
    protected void click(Mode mode, InventoryClickEvent event) {
        EditorButtons.confirm(getPlayer());
        plugin.getEditors().loadTemplate(getPlayer(), mode);
        plugin.getEditors().reopen(getPlayer());
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), EditorButtons.back("Back to the kit editor"), Click.of(() -> plugin.getEditors().reopen(getPlayer())));
    }
}
