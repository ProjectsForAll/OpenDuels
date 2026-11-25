package gg.drak.openduels.gui;

import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.profile.EditSession;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The custom kit editor's Kit Settings: rename, match rules, share and delete. */
public final class KitOptionsMenu extends Menu implements EditorScreen {
    public KitOptionsMenu(Player player) {
        super(player, "Kit Settings", "<light_purple>", 3);
    }

    @Override
    protected void draw() {
        Player player = getPlayer();
        EditorService editors = plugin.getEditors();
        EditSession session = editors.custom(player);
        if (session == null) {
            return;
        }
        set(10, Buttons.make(Material.NAME_TAG, Buttons.title("<gold>", "Rename Kit"),
                Buttons.line("<gold>", "Current", session.getName()), "", "<yellow>Click to rename"), Click.of(() -> {
            EditorButtons.click(player);
            editors.prompt(player, "editor.prompt-rename", name -> editors.rename(player, name));
        }));
        set(12, Buttons.make(Material.COMPARATOR, Buttons.title("<light_purple>", "Match Settings"),
                "<white>Configure the match rules", "<white>for this custom kit.", "", "<yellow>Click to configure"), Click.of(() -> {
            EditorButtons.click(player);
            new CustomKitSettingsMenu(player, session.getRules(), () -> { }, this::open).open();
        }));
        set(14, Buttons.make(Material.ECHO_SHARD, Buttons.title("<aqua>", "Share Kit"),
                "<white>Get a 5 minute share code", "<white>that gives this kit to friends.", "", "<yellow>Click to share"), Click.of(() -> {
            EditorButtons.confirm(player);
            editors.share(player);
        }));
        set(16, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Delete Kit"),
                "<white>Permanently remove this kit", "<white>and free up the slot.", "", "<red>Shift click to delete"), event -> {
            if (!event.getClick().isShiftClick()) {
                EditorButtons.deny(player);
                return;
            }
            closeThen(() -> {
                editors.deleteEditing(player);
                new CustomKitsMenu(player).open();
            });
        });
        set(bottomCentre(), EditorButtons.back("Return to the kit editor"), Click.of(() -> {
            EditorButtons.click(player);
            editors.reopen(player);
        }));
    }
}
