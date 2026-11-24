package gg.drak.openduels.gui;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Picks a mode to queue for, unranked or ranked. */
public final class QueueMenu extends PagedMenu<Mode> {
    private final boolean ranked;

    public QueueMenu(Player player, boolean ranked) {
        super(player, ranked ? "Ranked Queue" : "Unranked Queue", ranked ? "<gold>" : "<aqua>", 5);
        this.ranked = ranked;
    }

    @Override
    protected List<Mode> entries() {
        List<Mode> out = new ArrayList<>();
        for (Mode mode : plugin.getModes().presets()) {
            if (!ranked || mode.isRanked()) {
                out.add(mode);
            }
        }
        return out;
    }

    @Override
    protected ItemStack render(Mode mode) {
        String color = ranked ? "<gold>" : "<aqua>";
        List<String> lore = new ArrayList<>();
        lore.add(Buttons.line(color, "Queued", plugin.getQueues().count(mode.getId(), ranked)));
        lore.add(Buttons.line(color, "Playing", plugin.getMatches().playing(mode.getId())));
        if (ranked) {
            Profile profile = plugin.getProfiles().get(getPlayer());
            lore.add(Buttons.line(color, "Your ELO", profile == null ? "?" : profile.stats(mode.getId()).getElo()));
        }
        lore.add("");
        lore.add(plugin.getArenas().hasArenaFor(mode) ? "<green>Click to join the queue" : "<red>No arena is set up for this kit");
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), lore);
    }

    @Override
    protected void click(Mode mode, InventoryClickEvent event) {
        if (!plugin.getArenas().hasArenaFor(mode)) {
            return;
        }
        closeThen(() -> plugin.getQueues().join(getPlayer(), mode, ranked));
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
