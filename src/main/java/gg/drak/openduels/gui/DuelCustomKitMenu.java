package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** The sender's custom kits, reached from the Custom Kits button of {@link DuelMenu}. */
public final class DuelCustomKitMenu extends PagedMenu<CustomKit> {
    private final Player target;
    /** Best of this many rounds, or 0 for each kit's own count. */
    private int rounds;

    public DuelCustomKitMenu(Player player, Player target) {
        this(player, target, 0);
    }

    public DuelCustomKitMenu(Player player, Player target, int rounds) {
        super(player, "Duel " + target.getName() + " - Custom", "<green>", 4);
        this.target = target;
        this.rounds = rounds;
    }

    @Override
    protected List<CustomKit> entries() {
        Profile profile = plugin.getProfiles().get(getPlayer());
        return profile == null ? new ArrayList<>() : new ArrayList<>(profile.getCustomKits());
    }

    @Override
    protected ItemStack render(CustomKit kit) {
        return DuelMenu.render(plugin, kit.toMode());
    }

    @Override
    protected void click(CustomKit kit, InventoryClickEvent event) {
        Mode mode = kit.toMode();
        int chosenRounds = rounds;
        closeThen(() -> {
            if (target.isOnline()) {
                plugin.getDuels().send(getPlayer(), target, mode, chosenRounds);
            }
        });
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.back(), Click.of(() -> new DuelMenu(getPlayer(), target, rounds).open()));
        set(bottomCentre() - 2, DuelMenu.roundsButton(rounds), event -> {
            rounds = DuelMenu.stepRounds(rounds, event);
            refresh();
        });
    }
}
