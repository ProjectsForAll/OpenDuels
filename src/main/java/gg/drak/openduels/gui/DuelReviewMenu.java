package gg.drak.openduels.gui;

import gg.drak.openduels.duel.DuelService;
import gg.drak.openduels.mode.Mode;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/**
 * What a challenged player sees on accepting a duel request: the kit and rounds, a button to
 * read every match setting, then Confirm or Deny. The request's timer stops while this menu
 * is open; closing it leaves the request waiting with the time it had left.
 */
public final class DuelReviewMenu extends Menu {
    private final DuelService.Request request;
    /** The settings view opened from this menu, which also keeps the request's timer stopped. */
    private Menu view;

    public DuelReviewMenu(Player player, DuelService.Request request) {
        super(player, "Duel from " + request.senderName(), "<red>", 4);
        this.request = request;
    }

    /** Stops the request's timer while this menu, or the settings view it opened, is open. */
    @Override
    public void open() {
        plugin.getDuels().reviewing(getPlayer(), request, this);
        super.open();
    }

    /** Whether an open inventory's holder is this menu or the settings view it opened. */
    public boolean shows(Object holder) {
        return holder == this || (view != null && holder == view);
    }

    @Override
    protected void draw() {
        Mode mode = request.mode();
        List<String> summary = new ArrayList<>();
        summary.add(Buttons.line("<gold>", "Challenger", request.senderName()));
        summary.add(Buttons.line("<gold>", "Rounds", "Best of " + request.rules().getRounds()));
        List<String> changed = DuelSetupMenu.changes(mode, request.rules());
        summary.add(Buttons.line("<gold>", "Settings", changed.isEmpty() ? "Kit default" : changed.size() + " changed"));
        summary.addAll(changed);
        if (mode.getSource() == Mode.Source.SENDER) {
            summary.add("");
            summary.add("<white>You both fight with a copy of");
            summary.add("<white>" + request.senderName() + "'s inventory.");
        } else if (mode.getSource() == Mode.Source.OWN) {
            summary.add("");
            summary.add("<white>You each fight with a copy");
            summary.add("<white>of your own inventory.");
        }
        set(13, Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), summary));

        set(11, Buttons.make(Material.COMPARATOR, Buttons.title("<light_purple>", "View Match Settings"),
                "<white>Every rule this duel is played with.",
                "",
                "<yellow>Click to view"), Click.of(() -> {
            EditorButtons.click(getPlayer());
            view = CustomKitSettingsMenu.view(getPlayer(), request.rules(), DuelSetupMenu.settingsFor(mode), this::open);
            view.open();
        }));

        set(15, Buttons.make(Material.CLOCK, Buttons.title("<gray>", "Decide Later"),
                "<white>Close this menu and keep the",
                "<white>request until it expires.",
                "<white>Use <yellow>/accept " + request.senderName() + " <white>to come back."), Click.of(() -> closeThen(null)));

        set(bottomCentre() - 2, Buttons.make(Material.LIME_CONCRETE, Buttons.title("<green>", "Confirm"),
                "<white>Accept and start the duel."), Click.of(() -> {
            Player player = getPlayer();
            closeThen(() -> plugin.getDuels().confirm(player, request));
        }));
        set(bottomCentre() + 2, Buttons.make(Material.RED_CONCRETE, Buttons.title("<red>", "Deny"),
                "<white>Turn the duel down."), Click.of(() -> {
            Player player = getPlayer();
            closeThen(() -> plugin.getDuels().deny(player, request));
        }));
    }
}
