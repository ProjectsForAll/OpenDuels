package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Picks the kit for a duel request: any preset mode, or one of the sender's custom kits. */
public final class DuelMenu extends PagedMenu<Mode> {
    private final Player target;

    public DuelMenu(Player player, Player target) {
        super(player, "Duel " + target.getName(), "<red>", 6);
        this.target = target;
    }

    @Override
    protected List<Mode> entries() {
        List<Mode> out = new ArrayList<>(plugin.getModes().all());
        Profile profile = plugin.getProfiles().get(getPlayer());
        if (profile != null) {
            for (CustomKit kit : profile.getCustomKits()) {
                out.add(kit.toMode());
            }
        }
        return out;
    }

    @Override
    protected ItemStack render(Mode mode) {
        List<String> lore = new ArrayList<>();
        if (mode.isCustom()) {
            lore.add("<white>Your custom kit");
        }
        lore.add(plugin.getArenas().hasArenaFor(mode) ? "<green>Click to send the duel" : "<red>No arena is set up for this kit");
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), lore);
    }

    @Override
    protected void click(Mode mode, InventoryClickEvent event) {
        closeThen(() -> {
            if (target.isOnline()) {
                plugin.getDuels().send(getPlayer(), target, mode);
            }
        });
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
