package gg.drak.openduels.arena.edit;

import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.Menu;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** Every point an arena can have: set where you stand, visit, clear, or pick as the point setter's target. */
final class ArenaPointsMenu extends Menu {
    private final ArenaEditService service;

    ArenaPointsMenu(ArenaEditService service, Player player) {
        super(player, "Arena Points", "<green>", rows(service, player));
        this.service = service;
    }

    private static int rows(ArenaEditService service, Player player) {
        ArenaEditSession session = service.session(player);
        int count = session == null ? 10 : session.allPointKeys().size();
        return Math.max(4, Math.min(6, 2 + (count + 6) / 7));
    }

    @Override
    protected void draw() {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        List<String> keys = session.allPointKeys();
        int[] slots = innerSlots(rows());
        for (int i = 0; i < keys.size() && i < slots.length; i++) {
            String key = keys.get(i);
            Location point = session.point(key);
            boolean target = key.equals(session.getPointTarget());
            String colour = point == null ? "<red>" : "<green>";
            List<String> lore = Buttons.lore(
                    Buttons.line(colour, "Position", point == null ? "Not set"
                            : point.getBlockX() + ", " + point.getBlockY() + ", " + point.getBlockZ() + " in " + point.getWorld().getName()),
                    "<gray>" + about(key),
                    "",
                    "<white>Left click: <green>set where you stand",
                    "<white>Right click: <green>teleport there",
                    "<white>Shift + left click: <green>point setter target",
                    "<white>Shift + right click: <green>clear it");
            if (target) {
                lore.add(0, "<aqua>Point setter target");
            }
            set(slots[i], Buttons.make(icon(key), Buttons.title(colour, key), lore), event -> click(event, key));
        }
        set(bottomCentre(), Buttons.back(), Click.of(() -> new ArenaEditMenu(service, getPlayer()).open()));
    }

    private void click(InventoryClickEvent event, String key) {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        Player player = getPlayer();
        boolean right = Click.right(event);
        if (event.isShiftClick()) {
            if (right) {
                session.clearPoint(key);
                plugin.getMessages().send(player, "arena-edit.point-cleared", "point", key);
            } else {
                session.setPointTarget(key);
                ArenaTools.retarget(player, key);
                plugin.getMessages().send(player, "arena-edit.point-target", "point", key);
            }
            refresh();
            return;
        }
        if (right) {
            Location point = session.point(key);
            if (point == null) {
                plugin.getMessages().send(player, "arena-edit.point-unset", "point", key);
            } else {
                closeThen(() -> player.teleport(point));
            }
            return;
        }
        session.setPoint(key, player.getLocation());
        Location set = session.point(key);
        plugin.getMessages().send(player, "arena-edit.point-set", "point", key,
                "x", set.getBlockX(), "y", set.getBlockY(), "z", set.getBlockZ());
        refresh();
    }

    private static Material icon(String key) {
        switch (key) {
            case "spawn1":
                return Material.RED_CONCRETE;
            case "spawn2":
                return Material.BLUE_CONCRETE;
            case "spectator":
                return Material.ENDER_EYE;
            case "bed1":
                return Material.RED_BED;
            case "bed2":
                return Material.BLUE_BED;
            default:
                return key.startsWith("checkpoint") ? Material.LIGHT_WEIGHTED_PRESSURE_PLATE : Material.PAPER;
        }
    }

    private static String about(String key) {
        switch (key) {
            case "spawn1":
                return "Where side 1 starts";
            case "spawn2":
                return "Where side 2 starts";
            case "spectator":
                return "Where spectators watch from";
            case "bed1":
            case "bed2":
                return "Bed Fight: a side's bed";
            default:
                return key.startsWith("checkpoint") ? "Bed Rush: a checkpoint" : "A named point";
        }
    }
}
