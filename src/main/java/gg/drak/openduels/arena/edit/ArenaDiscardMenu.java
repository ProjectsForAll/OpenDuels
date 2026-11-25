package gg.drak.openduels.arena.edit;

import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.Menu;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Confirms leaving the editor without saving, and whether the region's blocks go back to the last save. */
final class ArenaDiscardMenu extends Menu {
    private final ArenaEditService service;

    ArenaDiscardMenu(ArenaEditService service, Player player) {
        super(player, "Exit Without Saving", "<red>", 3);
        this.service = service;
    }

    @Override
    protected void draw() {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        set(11, Buttons.make(Material.OAK_DOOR, Buttons.title("<yellow>", "Exit, Keep Blocks"),
                "<white>Discards unsaved settings",
                "<white>Blocks you changed stay as they are",
                "<gray>until the arena is next restored",
                "",
                "<white>Click to exit"), Click.of(() -> closeThen(() -> service.discard(getPlayer(), false))));
        boolean canRestore = session.getArena().getSnapshot() != null;
        set(15, Buttons.make(canRestore ? Material.TNT : Material.GRAY_DYE, Buttons.title("<red>", "Exit, Restore Blocks"),
                "<white>Discards unsaved settings and puts",
                "<white>the region back to its last save",
                canRestore ? "" : "<red>This arena has never been saved",
                "",
                canRestore ? "<white>Click to exit" : "<gray>Unavailable"), Click.of(() -> {
            if (canRestore) {
                closeThen(() -> service.discard(getPlayer(), true));
            }
        }));
        set(bottomCentre(), Buttons.back(), Click.of(() -> new ArenaEditMenu(service, getPlayer()).open()));
    }
}
