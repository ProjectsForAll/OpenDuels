package gg.drak.openduels.arena.edit;

import gg.drak.openduels.arena.Cuboid;
import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.Menu;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * Applies the wand selection to the arena region or a goal region. Each region can also be
 * selected again with the wand, to adjust it, or visited.
 */
final class ArenaRegionsMenu extends Menu {
    private static final String ARENA = "arena";

    private final ArenaEditService service;

    ArenaRegionsMenu(ArenaEditService service, Player player) {
        super(player, "Arena Regions", "<gold>", 4);
        this.service = service;
    }

    @Override
    protected void draw() {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        Selection selection = service.selection(getPlayer());
        set(10, Buttons.make(Material.GOLDEN_AXE, Buttons.title("<gold>", "Your Selection"),
                Buttons.line("<gold>", "Position 1", corner(selection.getPos1())),
                Buttons.line("<gold>", "Position 2", corner(selection.getPos2())),
                Buttons.line("<gold>", "Size", ArenaEditMenu.describe(selection.cuboid())),
                "",
                "<white>Left click a block with the wand: <gold>position 1",
                "<white>Right click a block with the wand: <gold>position 2",
                "",
                "<white>Click to get the wand"), Click.of(() -> closeThen(() -> {
            if (service.isEditing(getPlayer())) {
                service.giveWand(getPlayer());
            }
        })));
        region(12, Material.GRASS_BLOCK, "<aqua>", "Arena Region", ARENA, session.getRegion(), false,
                "Blocks inside are snapshotted on save and restored after every match");
        region(14, Material.RED_WOOL, "<red>", "Goal 1", "goal1", session.namedRegion("goal1"), true,
                "Bridge: side 1 scores by jumping in");
        region(15, Material.BLUE_WOOL, "<blue>", "Goal 2", "goal2", session.namedRegion("goal2"), true,
                "Bridge: side 2 scores by jumping in");
        set(bottomCentre(), Buttons.back(), Click.of(() -> new ArenaEditMenu(service, getPlayer()).open()));
    }

    private void region(int slot, Material icon, String colour, String name, String key, Cuboid current,
                        boolean clearable, String about) {
        java.util.List<String> lore = Buttons.lore(
                Buttons.line(colour, "Current", ArenaEditMenu.describe(current)),
                "<gray>" + about,
                "",
                "<white>Left click: " + colour + "set from your selection",
                "<white>Shift + left click: " + colour + "select it with the wand",
                "<white>Right click: " + colour + "teleport to its centre");
        if (clearable) {
            lore.add("<white>Shift + right click: " + colour + "clear it");
        }
        set(slot, Buttons.make(icon, Buttons.title(colour, name), lore), event -> click(event, key, current, clearable));
    }

    private void click(InventoryClickEvent event, String key, Cuboid current, boolean clearable) {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        Player player = getPlayer();
        boolean right = Click.right(event);
        if (event.isShiftClick() && !right) {
            World world = current == null ? null : Bukkit.getWorld(current.world());
            if (world == null) {
                plugin.getMessages().send(player, "arena-edit.region-unset", "region", key);
                return;
            }
            service.selection(player).select(world, current);
            plugin.getMessages().send(player, "arena-edit.region-selected", "region", key);
            refresh();
            return;
        }
        if (event.isShiftClick()) {
            if (clearable) {
                session.clearNamedRegion(key);
                plugin.getMessages().send(player, "arena-edit.region-cleared", "region", key);
                refresh();
            }
            return;
        }
        if (right) {
            World world = current == null ? null : Bukkit.getWorld(current.world());
            if (world == null) {
                plugin.getMessages().send(player, "arena-edit.region-unset", "region", key);
                return;
            }
            Location centre = current.centre(world);
            closeThen(() -> player.teleport(centre));
            return;
        }
        Selection selection = service.selection(player);
        Cuboid box = selection.cuboid();
        if (box == null) {
            plugin.getMessages().send(player, "arena-edit.no-selection");
            return;
        }
        if (key.equals(ARENA)) {
            session.setRegion(box, selection.getPos1(), selection.getPos2());
        } else {
            session.setNamedRegion(key, selection.getPos1(), selection.getPos2());
        }
        plugin.getMessages().send(player, "arena-edit.region-set", "region", key,
                "sx", box.sizeX(), "sy", box.sizeY(), "sz", box.sizeZ());
        refresh();
    }

    private static String corner(Location location) {
        return location == null ? "Not set"
                : location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ() + " in " + location.getWorld().getName();
    }
}
