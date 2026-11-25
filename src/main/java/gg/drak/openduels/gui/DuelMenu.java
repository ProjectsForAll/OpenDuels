package gg.drak.openduels.gui;

import gg.drak.openduels.duel.DuelService;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Picks the kit for a duel request: every preset kit (NethPot, SMP and Cart first), the
 * sender's custom kits, then the two current-inventory options. Picking one opens
 * {@link DuelSetupMenu} for the rounds and match settings.
 */
public final class DuelMenu extends PagedMenu<DuelMenu.Choice> {
    private final Player target;
    /** Best of this many rounds, or 0 for each kit's own count; carried into {@link DuelSetupMenu}. */
    private final int rounds;

    public DuelMenu(Player player, Player target) {
        this(player, target, 0);
    }

    public DuelMenu(Player player, Player target, int rounds) {
        super(player, "Duel " + target.getName(), "<red>", 6);
        this.target = target;
        this.rounds = Math.max(0, Math.min(DuelService.MAX_ROUNDS, rounds));
    }

    @Override
    protected List<Choice> entries() {
        List<Choice> out = new ArrayList<>();
        List<Choice> inventories = new ArrayList<>();
        for (Mode mode : plugin.getModes().all()) {
            if (mode.usesInventories()) {
                inventories.add(new Choice(mode));
            } else {
                out.add(new Choice(mode));
            }
        }
        if (plugin.getModes().customKitsEnabled()) {
            out.add(new Choice(null));
        }
        out.addAll(inventories);
        return out;
    }

    @Override
    protected ItemStack render(Choice choice) {
        if (choice.mode == null) {
            Profile profile = plugin.getProfiles().get(getPlayer());
            int count = profile == null ? 0 : profile.getCustomKits().size();
            return Buttons.make(Material.CRAFTING_TABLE, Buttons.title("<green>", "Custom Kits"),
                    Buttons.line("<green>", "Your kits", count),
                    "",
                    count > 0 ? "<green>Click to pick one of your kits" : "<red>Build one with /customkit first");
        }
        return render(plugin, choice.mode);
    }

    /** A kit button with the arena status, shared with {@link DuelCustomKitMenu}. */
    static ItemStack render(gg.drak.openduels.OpenDuels plugin, Mode mode) {
        List<String> lore = new ArrayList<>();
        if (mode.isCustom()) {
            lore.add("<white>Your custom kit");
        } else if (mode.getSource() == Mode.Source.SENDER) {
            lore.add("<white>You both fight with a copy of your inventory");
        } else if (mode.getSource() == Mode.Source.OWN) {
            lore.add("<white>You each fight with a copy of your own inventory");
        }
        if (mode.usesInventories()) {
            lore.add("<white>Nothing is lost: inventories come back afterwards");
        }
        if (!lore.isEmpty()) {
            lore.add("");
        }
        lore.add(plugin.getArenas().hasArenaFor(mode) ? "<green>Click to set up the duel" : "<red>No arena is set up for this kit");
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), lore);
    }

    @Override
    protected void click(Choice choice, InventoryClickEvent event) {
        if (choice.mode == null) {
            Profile profile = plugin.getProfiles().get(getPlayer());
            if (profile != null && !profile.getCustomKits().isEmpty() && plugin.getModes().customKitsEnabled()) {
                new DuelCustomKitMenu(getPlayer(), target, rounds).open();
            }
            return;
        }
        Mode mode = choice.mode;
        if (!plugin.getArenas().hasArenaFor(mode)) {
            EditorButtons.deny(getPlayer());
            return;
        }
        EditorButtons.click(getPlayer());
        new DuelSetupMenu(getPlayer(), target, mode, rounds, this::open).open();
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }

    /** One button: a mode, or (when {@code mode} is null) the custom kit sub-menu. */
    static final class Choice {
        private final Mode mode;

        Choice(Mode mode) {
            this.mode = mode;
        }
    }
}
