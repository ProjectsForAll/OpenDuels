package gg.drak.openduels.arena.edit;

import gg.drak.openduels.arena.Cuboid;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

/**
 * Draws what an arena editor is working on, to that editor only, every half second: the
 * arena region, the goal regions, every point, and the wand selection with its faces. Players
 * outside edit mode see their wand selection while holding the wand.
 *
 * <p>Only the part of each box within {@link #RANGE} blocks of the player is walked, so the
 * cost does not grow with the size of the arena.
 */
final class ArenaEditParticles {
    private static final double RANGE = 20.0;
    private static final double POINT_RANGE_SQ = 64.0 * 64.0;
    private static final double EDGE_STEP = 0.5;
    private static final double WALL_STEP = 2.0;

    private static final Particle.DustOptions REGION = new Particle.DustOptions(Color.AQUA, 0.9F);
    private static final Particle.DustOptions GOAL1 = new Particle.DustOptions(Color.RED, 0.9F);
    private static final Particle.DustOptions GOAL2 = new Particle.DustOptions(Color.BLUE, 0.9F);
    private static final Particle.DustOptions SELECTION_EDGE = new Particle.DustOptions(Color.ORANGE, 0.7F);
    private static final Particle.DustOptions SELECTION_WALL = new Particle.DustOptions(Color.GRAY, 0.5F);
    private static final Particle.DustOptions SPAWN1 = new Particle.DustOptions(Color.RED, 1.2F);
    private static final Particle.DustOptions SPAWN2 = new Particle.DustOptions(Color.BLUE, 1.2F);
    private static final Particle.DustOptions SPECTATOR = new Particle.DustOptions(Color.WHITE, 1.2F);
    private static final Particle.DustOptions BED = new Particle.DustOptions(Color.FUCHSIA, 1.2F);
    private static final Particle.DustOptions CHECKPOINT = new Particle.DustOptions(Color.YELLOW, 1.2F);
    private static final Particle.DustOptions OTHER_POINT = new Particle.DustOptions(Color.LIME, 1.2F);

    private final ArenaEditService service;
    private int ticks;

    ArenaEditParticles(ArenaEditService service) {
        this.service = service;
    }

    void tick() {
        if (!service.plugin().isEnabled()) {
            // The timer is owned by BOU's scheduler, so it can outlive OpenDuels.
            service.stopTimer();
            return;
        }
        ticks++;
        boolean status = ticks % 2 == 0;
        for (ArenaEditSession session : new ArrayList<>(service.sessions())) {
            Player player = Bukkit.getPlayer(session.getPlayer());
            if (player == null || !player.isOnline()) {
                continue;
            }
            if (service.plugin().getArenas().get(session.getArena().getName()) != session.getArena()) {
                service.removed(player, session);
                continue;
            }
            try {
                draw(player, session);
                if (status) {
                    service.plugin().getMessages().actionBar(player, session.isDirty() ? "arena-edit.status-unsaved" : "arena-edit.status",
                            "arena", session.getArena().getName(), "point", session.getPointTarget());
                }
            } catch (RuntimeException exception) {
                service.plugin().logWarning("Could not draw the arena editor for " + player.getName() + ": " + exception.getMessage());
            }
        }
        for (Map.Entry<UUID, Selection> entry : service.selections().entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || service.session(player) != null || !player.hasPermission(ArenaEditService.WAND_PERMISSION)
                    || !ArenaTools.isStandaloneWand(player.getInventory().getItemInMainHand())) {
                continue;
            }
            drawSelection(player, entry.getValue());
        }
    }

    private void draw(Player player, ArenaEditSession session) {
        box(player, session.getRegion(), REGION, null);
        box(player, session.namedRegion("goal1"), GOAL1, null);
        box(player, session.namedRegion("goal2"), GOAL2, null);
        for (String key : session.allPointKeys()) {
            Location point = session.point(key);
            if (point != null) {
                point(player, point, colour(key));
            }
        }
        Selection selection = service.existingSelection(player.getUniqueId());
        if (selection != null) {
            drawSelection(player, selection);
        }
    }

    private void drawSelection(Player player, Selection selection) {
        if (selection.complete()) {
            box(player, selection.cuboid(), SELECTION_EDGE, SELECTION_WALL);
            return;
        }
        Location corner = selection.getPos1() != null ? selection.getPos1() : selection.getPos2();
        if (corner != null) {
            box(player, Cuboid.of(corner, corner), SELECTION_EDGE, null);
        }
    }

    private static Particle.DustOptions colour(String key) {
        switch (key) {
            case "spawn1":
                return SPAWN1;
            case "spawn2":
                return SPAWN2;
            case "spectator":
                return SPECTATOR;
            default:
                if (key.startsWith("bed")) {
                    return BED;
                }
                return key.startsWith("checkpoint") ? CHECKPOINT : OTHER_POINT;
        }
    }

    // ---- drawing ------------------------------------------------------------------------

    /** A short column at a point, so it shows from any side. */
    private static void point(Player player, Location point, Particle.DustOptions dust) {
        if (!point.getWorld().equals(player.getWorld()) || point.distanceSquared(player.getLocation()) > POINT_RANGE_SQ) {
            return;
        }
        for (double dy = 0; dy <= 2.0; dy += 0.25) {
            player.spawnParticle(Particle.DUST, point.getX(), point.getY() + dy, point.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    /** The edges of a block box, and its faces when {@code wall} is given. */
    private static void box(Player player, Cuboid box, Particle.DustOptions edge, Particle.DustOptions wall) {
        if (box == null || !player.getWorld().getName().equals(box.world())) {
            return;
        }
        Location eye = player.getLocation();
        double px = eye.getX();
        double py = eye.getY();
        double pz = eye.getZ();
        double x1 = box.minX();
        double y1 = box.minY();
        double z1 = box.minZ();
        double x2 = box.maxX() + 1;
        double y2 = box.maxY() + 1;
        double z2 = box.maxZ() + 1;

        double[] ys = {y1, y2};
        double[] zs = {z1, z2};
        double[] xs = {x1, x2};
        for (double y : ys) {
            for (double z : zs) {
                lineX(player, x1, x2, y, z, px, py, pz, edge);
            }
        }
        for (double x : xs) {
            for (double z : zs) {
                lineY(player, y1, y2, x, z, px, py, pz, edge);
            }
        }
        for (double x : xs) {
            for (double y : ys) {
                lineZ(player, z1, z2, x, y, px, py, pz, edge);
            }
        }
        if (wall == null) {
            return;
        }
        for (double y : ys) {
            if (Math.abs(y - py) <= RANGE) {
                for (double x = from(x1, px, WALL_STEP); x <= to(x2, px); x += WALL_STEP) {
                    for (double z = from(z1, pz, WALL_STEP); z <= to(z2, pz); z += WALL_STEP) {
                        spawn(player, x, y, z, wall);
                    }
                }
            }
        }
        for (double z : zs) {
            if (Math.abs(z - pz) <= RANGE) {
                for (double x = from(x1, px, WALL_STEP); x <= to(x2, px); x += WALL_STEP) {
                    for (double y = from(y1, py, WALL_STEP); y <= to(y2, py); y += WALL_STEP) {
                        spawn(player, x, y, z, wall);
                    }
                }
            }
        }
        for (double x : xs) {
            if (Math.abs(x - px) <= RANGE) {
                for (double z = from(z1, pz, WALL_STEP); z <= to(z2, pz); z += WALL_STEP) {
                    for (double y = from(y1, py, WALL_STEP); y <= to(y2, py); y += WALL_STEP) {
                        spawn(player, x, y, z, wall);
                    }
                }
            }
        }
    }

    private static void lineX(Player player, double a, double b, double y, double z, double px, double py, double pz, Particle.DustOptions dust) {
        if (Math.abs(y - py) > RANGE || Math.abs(z - pz) > RANGE) {
            return;
        }
        for (double x = from(a, px, EDGE_STEP); x <= to(b, px); x += EDGE_STEP) {
            spawn(player, x, y, z, dust);
        }
    }

    private static void lineY(Player player, double a, double b, double x, double z, double px, double py, double pz, Particle.DustOptions dust) {
        if (Math.abs(x - px) > RANGE || Math.abs(z - pz) > RANGE) {
            return;
        }
        for (double y = from(a, py, EDGE_STEP); y <= to(b, py); y += EDGE_STEP) {
            spawn(player, x, y, z, dust);
        }
    }

    private static void lineZ(Player player, double a, double b, double x, double y, double px, double py, double pz, Particle.DustOptions dust) {
        if (Math.abs(x - px) > RANGE || Math.abs(y - py) > RANGE) {
            return;
        }
        for (double z = from(a, pz, EDGE_STEP); z <= to(b, pz); z += EDGE_STEP) {
            spawn(player, x, y, z, dust);
        }
    }

    /** The start of a line clamped to the player's range, kept on the line's own step grid. */
    private static double from(double start, double player, double step) {
        double low = player - RANGE;
        if (start >= low) {
            return start;
        }
        return start + Math.ceil((low - start) / step) * step;
    }

    private static double to(double end, double player) {
        return Math.min(end, player + RANGE);
    }

    private static void spawn(Player player, double x, double y, double z, Particle.DustOptions dust) {
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust);
    }
}
