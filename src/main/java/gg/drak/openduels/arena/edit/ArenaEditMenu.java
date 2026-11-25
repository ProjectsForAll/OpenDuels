package gg.drak.openduels.arena.edit;

import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.Menu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * The arena editor's main menu, opened from the editor item: what the arena still needs,
 * the regions, points and map types, the void and build limits, and save or exit.
 */
final class ArenaEditMenu extends Menu {
    private final ArenaEditService service;

    ArenaEditMenu(ArenaEditService service, Player player) {
        super(player, "Arena Editor", "<aqua>", 5);
        this.service = service;
    }

    private ArenaEditSession session() {
        return service.session(getPlayer());
    }

    @Override
    protected void draw() {
        ArenaEditSession session = session();
        if (session == null) {
            return;
        }
        set(10, info(session));
        set(11, Buttons.make(Material.GOLDEN_AXE, Buttons.title("<gold>", "Regions"),
                Buttons.line("<gold>", "Arena", describe(session.getRegion())),
                Buttons.line("<gold>", "Goal 1", describe(session.namedRegion("goal1"))),
                Buttons.line("<gold>", "Goal 2", describe(session.namedRegion("goal2"))),
                "",
                "<white>Click to set regions from your wand selection"),
                Click.of(() -> new ArenaRegionsMenu(service, getPlayer()).open()));
        set(12, Buttons.make(Material.ENDER_PEARL, Buttons.title("<green>", "Points"),
                Buttons.line("<green>", "Spawn 1", session.getSpawn1() == null ? "Not set" : "Set"),
                Buttons.line("<green>", "Spawn 2", session.getSpawn2() == null ? "Not set" : "Set"),
                Buttons.line("<green>", "Spectator", session.getSpectator() == null ? "Between the spawns" : "Set"),
                "",
                "<white>Click to set spawns, beds and checkpoints"),
                Click.of(() -> new ArenaPointsMenu(service, getPlayer()).open()));
        set(13, Buttons.make(Material.MAP, Buttons.title("<yellow>", "Arena Types"),
                Buttons.line("<yellow>", "Hosts", session.getTypes().isEmpty() ? "Nothing" : String.join(", ", session.getTypes())),
                "",
                "<white>Click to choose which modes use this arena"),
                Click.of(() -> new ArenaTypesMenu(service, getPlayer()).open()));
        level(14, Material.MAGMA_BLOCK, "Void Y", session.getVoidY(),
                session.getRegion() == null ? -64 : session.getRegion().minY(), session::setVoidY,
                "Players below this height die");
        level(15, Material.SCAFFOLDING, "Build Limit", session.getBuildLimit(),
                session.getRegion() == null ? 320 : session.getRegion().maxY(), session::setBuildLimit,
                "Highest block players may place at");
        boolean enabled = session.isEnabled();
        set(16, Buttons.make(enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                Buttons.title(enabled ? "<green>" : "<red>", "Hosts Matches"),
                Buttons.line(enabled ? "<green>" : "<red>", "Enabled", enabled ? "Yes" : "No"),
                "<gray>Applies on save, once both spawns are set",
                "",
                "<white>Click to toggle"), Click.of(() -> {
            session.setEnabled(!enabled);
            session.setDirty(true);
            refresh();
        }));

        set(20, Buttons.make(Material.CHEST, Buttons.title("<yellow>", "Editor Tools"),
                "<white>Puts the wand, point setter and",
                "<white>editor item back in your hotbar",
                "",
                "<white>Click to get the tools"), Click.of(() -> closeThen(() -> {
            ArenaEditSession current = session();
            if (current != null) {
                current.setClean(false);
                ArenaTools.giveAll(getPlayer(), current.getPointTarget());
            }
        })));
        set(24, Buttons.make(Material.COMPASS, Buttons.title("<aqua>", "Teleport"),
                "<white>Go to the spectator point, between",
                "<white>the spawns, or the region's centre",
                "",
                "<white>Click to teleport"), Click.of(() -> closeThen(() -> {
            ArenaEditSession current = session();
            Location target = current == null ? null : service.viewpoint(current);
            if (target == null) {
                plugin.getMessages().send(getPlayer(), "arena-edit.nothing-to-teleport");
            } else {
                getPlayer().teleport(target);
            }
        })));

        set(38, Buttons.make(Material.WRITABLE_BOOK, Buttons.title("<green>", "Save"),
                "<white>Writes the settings and snapshots",
                "<white>the region's blocks; keep editing",
                "",
                "<white>Click to save"), Click.of(() -> closeThen(() -> service.save(getPlayer(), false))));
        set(40, Buttons.make(Material.EMERALD, Buttons.title("<green>", "Save and Exit"),
                "<white>Saves, then gives back your",
                "<white>survival inventory and position",
                "",
                "<white>Click to finish"), Click.of(() -> closeThen(() -> service.save(getPlayer(), true))));
        set(42, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Exit Without Saving"),
                "<white>Discards unsaved changes",
                "",
                "<white>Click to choose what happens to blocks"),
                Click.of(() -> new ArenaDiscardMenu(service, getPlayer()).open()));
    }

    private org.bukkit.inventory.ItemStack info(ArenaEditSession session) {
        List<String> lore = new ArrayList<>();
        lore.add(Buttons.line("<aqua>", "Region", describe(session.getRegion())));
        lore.add(Buttons.line("<aqua>", "Types", session.getTypes().isEmpty() ? "None" : String.join(", ", session.getTypes())));
        lore.add(Buttons.line("<aqua>", "Saved snapshot", session.getArena().getSnapshot() == null ? "None" : "Yes"));
        lore.add(Buttons.line("<aqua>", "Unsaved changes", session.isDirty() ? "Yes" : "No"));
        boolean ready = true;
        for (String type : session.getTypes()) {
            List<String> missing = session.missing(type);
            if (!missing.isEmpty()) {
                if (ready) {
                    lore.add("");
                    ready = false;
                }
                lore.add("<red>" + type + "<white> needs: " + String.join(", ", missing));
            }
        }
        if (ready) {
            lore.add("");
            lore.add("<green>Ready for every type it hosts");
        }
        return Buttons.make(Material.BOOK, Buttons.title("<aqua>", session.getArena().getName()), lore);
    }

    /** A height setting: left/right click steps it, shift-left takes your height, shift-right resets it. */
    private void level(int slot, Material icon, String name, Integer value, int fallback, Consumer<Integer> setter, String about) {
        set(slot, Buttons.make(icon, Buttons.title("<yellow>", name),
                Buttons.line("<yellow>", "Value", value == null ? fallback + " (default)" : String.valueOf(value)),
                "<gray>" + about,
                "",
                "<white>Left click: <yellow>+1",
                "<white>Right click: <yellow>-1",
                "<white>Shift + left click: <yellow>your height",
                "<white>Shift + right click: <yellow>default"), event -> change(event, value, fallback, setter, name));
    }

    private void change(InventoryClickEvent event, Integer value, int fallback, Consumer<Integer> setter, String name) {
        ArenaEditSession session = session();
        if (session == null) {
            return;
        }
        Integer next;
        if (event.isShiftClick()) {
            next = event.isLeftClick() ? Integer.valueOf(getPlayer().getLocation().getBlockY()) : null;
        } else {
            int current = value == null ? fallback : value;
            next = Click.right(event) ? current - 1 : current + 1;
        }
        setter.accept(next);
        session.setDirty(true);
        plugin.getMessages().send(getPlayer(), "arena-edit.value-set", "setting", name,
                "value", next == null ? "default" : String.valueOf(next));
        refresh();
    }

    static String describe(Cuboid box) {
        return box == null ? "Not set" : box.sizeX() + "x" + box.sizeY() + "x" + box.sizeZ() + " in " + box.world();
    }
}
