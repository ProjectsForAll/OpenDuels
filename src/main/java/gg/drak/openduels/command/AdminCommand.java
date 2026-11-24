package gg.drak.openduels.command;

import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.ArenaService;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.util.Locations;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.commands.CommandContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** {@code /openduels}: reloading, the lobby spawn, arena setup, preset kits and player data. */
public final class AdminCommand extends DuelsCommand {
    private static final List<String> SUBCOMMANDS = List.of("help", "reload", "setlobby", "arena", "kit", "resetstats", "endmatch");
    private static final List<String> ARENA_ACTIONS = List.of(
            "create", "delete", "set", "point", "region", "types", "voidy", "buildlimit", "save", "enable", "disable",
            "info", "list", "tp", "clone");
    private static final List<String> SET_POINTS = List.of("pos1", "pos2", "spawn1", "spawn2", "spectator");
    private static final List<String> MAP_TYPES = List.of(
            "flat", "terrain", "vanilla", "sumo", "spleef", "bridge", "bedfight", "bedrush", "custom");

    public AdminCommand() {
        super("openduels", "openduels.admin");
    }

    @Override
    protected void execute(CommandContext ctx) {
        switch (arg(ctx, 0).toLowerCase(Locale.ROOT)) {
            case "reload": {
                plugin.reloadAll();
                msg(ctx, "general.reloaded");
                break;
            }
            case "setlobby": {
                Player player = player(ctx);
                if (player != null) {
                    plugin.getMainConfig().setLobbySpawn(player.getLocation());
                    msg(ctx, "admin.lobby-set");
                }
                break;
            }
            case "arena":
                arena(ctx);
                break;
            case "kit":
                kit(ctx);
                break;
            case "resetstats": {
                if (args(ctx) < 2) {
                    usage(ctx, "/od resetstats <player>");
                    return;
                }
                String name = arg(ctx, 1);
                plugin.getProfiles().resetStats(name).whenComplete((done, error) -> Tasks.sync(() -> {
                    if (error != null || !Boolean.TRUE.equals(done)) {
                        msg(ctx, "stats.not-found", "player", name);
                    } else {
                        msg(ctx, "admin.stats-reset", "player", name);
                        plugin.getData().refreshLeaderboards();
                    }
                }));
                break;
            }
            case "endmatch": {
                Player target = args(ctx) > 1 ? online(ctx, arg(ctx, 1)) : null;
                if (target == null) {
                    if (args(ctx) < 2) {
                        usage(ctx, "/od endmatch <player>");
                    }
                    return;
                }
                Match match = plugin.getMatches().fighting(target);
                if (match == null) {
                    msg(ctx, "match.not-in-match");
                    return;
                }
                match.endMatch(-1, false);
                msg(ctx, "admin.match-ended", "player", target.getName());
                break;
            }
            default:
                msg(ctx, "admin.help");
                break;
        }
    }

    // ---- arenas -------------------------------------------------------------------------

    private void arena(CommandContext ctx) {
        ArenaService arenas = plugin.getArenas();
        String action = arg(ctx, 1).toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            msg(ctx, "admin.arena-list", "arenas", arenas.names().isEmpty() ? "none" : String.join(", ", arenas.names()));
            return;
        }
        if (args(ctx) < 3 || !ARENA_ACTIONS.contains(action)) {
            msg(ctx, "admin.help");
            return;
        }
        String name = arg(ctx, 2);
        if (action.equals("create")) {
            if (arenas.get(name) != null) {
                msg(ctx, "admin.arena-exists", "arena", name);
            } else if (!name.matches("[A-Za-z0-9_-]{1,32}")) {
                usage(ctx, "/od arena create <name>");
            } else {
                arenas.create(name);
                msg(ctx, "admin.arena-created", "arena", name);
            }
            return;
        }
        Arena arena = arenas.get(name);
        if (arena == null) {
            msg(ctx, "admin.arena-unknown", "arena", name);
            return;
        }
        if (arena.isInUse() && !List.of("info", "tp").contains(action)) {
            msg(ctx, "admin.arena-in-use", "arena", arena.getName());
            return;
        }
        switch (action) {
            case "delete": {
                try {
                    arenas.delete(arena);
                    msg(ctx, "admin.arena-deleted", "arena", arena.getName());
                } catch (java.io.IOException exception) {
                    plugin.logSevere("Could not delete arena " + arena.getName(), exception);
                    msg(ctx, "general.error");
                }
                break;
            }
            case "set":
                setPoint(ctx, arena);
                break;
            case "point": {
                Player player = player(ctx);
                String point = arg(ctx, 3).toLowerCase(Locale.ROOT);
                if (player == null) {
                    return;
                }
                if (point.isEmpty()) {
                    usage(ctx, "/od arena point <name> <point>");
                    return;
                }
                arena.getPoints().put(point, Locations.write(Locations.centred(player.getLocation())));
                arenas.save();
                msg(ctx, "admin.arena-point-set", "point", point, "arena", arena.getName());
                break;
            }
            case "region": {
                Player player = player(ctx);
                String region = arg(ctx, 3).toLowerCase(Locale.ROOT);
                String corner = arg(ctx, 4).toLowerCase(Locale.ROOT);
                if (player == null) {
                    return;
                }
                if (region.isEmpty() || !(corner.equals("pos1") || corner.equals("pos2"))) {
                    usage(ctx, "/od arena region <name> <region> <pos1|pos2>");
                    return;
                }
                String[] corners = arena.getRegionCorners().computeIfAbsent(region, ignored -> new String[2]);
                corners[corner.equals("pos1") ? 0 : 1] = Locations.write(player.getLocation().getBlock().getLocation());
                arenas.save();
                msg(ctx, "admin.arena-point-set", "point", region + " " + corner, "arena", arena.getName());
                break;
            }
            case "types": {
                if (args(ctx) < 4) {
                    usage(ctx, "/od arena types <name> <types>");
                    return;
                }
                arena.getTypes().clear();
                for (String type : ctx.concatFrom(3).toLowerCase(Locale.ROOT).split("[,\\s]+")) {
                    if (!type.isBlank()) {
                        arena.getTypes().add(type.trim());
                    }
                }
                arenas.save();
                msg(ctx, "admin.arena-types-set", "arena", arena.getName(), "types", String.join(", ", arena.getTypes()));
                break;
            }
            case "voidy": case "buildlimit": {
                Integer value;
                try {
                    value = arg(ctx, 3).isEmpty() || arg(ctx, 3).equalsIgnoreCase("default") ? null : Integer.parseInt(arg(ctx, 3));
                } catch (NumberFormatException exception) {
                    usage(ctx, "/od arena " + action + " <name> (y)");
                    return;
                }
                if (action.equals("voidy")) {
                    arena.setVoidY(value);
                } else {
                    arena.setBuildLimit(value);
                }
                arenas.save();
                msg(ctx, "admin.arena-point-set", "point", action, "arena", arena.getName());
                break;
            }
            case "save": {
                List<String> missing = new ArrayList<>(arena.missing("flat"));
                missing.removeIf(item -> item.startsWith("snapshot"));
                if (!missing.isEmpty()) {
                    msg(ctx, "admin.arena-not-ready", "arena", arena.getName(), "missing", String.join(", ", missing));
                    return;
                }
                arena.setEnabled(true);
                arenas.save();
                arenas.saveSnapshot(arena).whenComplete((size, error) -> Tasks.sync(() -> {
                    if (error != null) {
                        plugin.logSevere("Could not save the snapshot of " + arena.getName(), error);
                        msg(ctx, "general.error");
                    } else {
                        msg(ctx, "admin.arena-saved", "arena", arena.getName(), "blocks", size, "state", "enabled");
                    }
                }));
                break;
            }
            case "enable": case "disable": {
                boolean enable = action.equals("enable");
                if (enable && arena.getSnapshot() == null) {
                    msg(ctx, "admin.arena-not-ready", "arena", arena.getName(), "missing", String.join(", ", arena.missing("flat")));
                    return;
                }
                arena.setEnabled(enable);
                arenas.save();
                msg(ctx, "admin.arena-toggled", "arena", arena.getName(), "state", enable ? "enabled" : "disabled");
                break;
            }
            case "info":
                msg(ctx, "admin.arena-info", "arena", arena.getName(), "info", info(arena));
                break;
            case "tp": {
                Player player = player(ctx);
                Location target = arena.spectatorPoint();
                if (player != null && target != null) {
                    player.teleport(target);
                }
                break;
            }
            case "clone":
                cloneArena(ctx, arena);
                break;
            default:
                msg(ctx, "admin.help");
                break;
        }
    }

    private void setPoint(CommandContext ctx, Arena arena) {
        Player player = player(ctx);
        String point = arg(ctx, 3).toLowerCase(Locale.ROOT);
        if (player == null) {
            return;
        }
        Location here = player.getLocation();
        switch (point) {
            case "pos1":
                plugin.getArenas().setCorner(arena, true, here);
                break;
            case "pos2":
                plugin.getArenas().setCorner(arena, false, here);
                break;
            case "spawn1":
                arena.setSpawn1(Locations.write(Locations.centred(here)));
                break;
            case "spawn2":
                arena.setSpawn2(Locations.write(Locations.centred(here)));
                break;
            case "spectator":
                arena.setSpectator(Locations.write(here));
                break;
            default: {
                usage(ctx, "/od arena set <name> <pos1|pos2|spawn1|spawn2|spectator>");
                return;
            }
        }
        plugin.getArenas().save();
        msg(ctx, "admin.arena-point-set", "point", point, "arena", arena.getName());
    }

    private void cloneArena(CommandContext ctx, Arena source) {
        if (args(ctx) < 6) {
            usage(ctx, "/od arena clone <name> <new name> <dx> <dz>");
            return;
        }
        String name = arg(ctx, 3);
        if (plugin.getArenas().get(name) != null) {
            msg(ctx, "admin.arena-exists", "arena", name);
            return;
        }
        if (source.getSnapshot() == null || source.getRegion() == null) {
            msg(ctx, "admin.arena-not-ready", "arena", source.getName(), "missing", String.join(", ", source.missing("flat")));
            return;
        }
        int dx;
        int dz;
        try {
            dx = Integer.parseInt(arg(ctx, 4));
            dz = Integer.parseInt(arg(ctx, 5));
        } catch (NumberFormatException exception) {
            usage(ctx, "/od arena clone <name> <new name> <dx> <dz>");
            return;
        }
        Arena copy = plugin.getArenas().cloneArena(source, name, dx, dz, () ->
                msg(ctx, "admin.arena-cloned", "arena", source.getName(), "clone", name, "dx", dx, "dz", dz));
        copy.setEnabled(source.isEnabled());
        plugin.getArenas().save();
    }

    private static String info(Arena arena) {
        List<String> parts = new ArrayList<>();
        parts.add(arena.isEnabled() ? "enabled" : "disabled");
        parts.add(arena.isInUse() ? "in use" : arena.isRestoring() ? "restoring" : "free");
        parts.add("types " + String.join("/", arena.getTypes()));
        parts.add(arena.getRegion() == null ? "no region" : arena.getRegion().sizeX() + "x" + arena.getRegion().sizeY() + "x" + arena.getRegion().sizeZ());
        parts.add("void " + arena.effectiveVoidY());
        parts.add("build limit " + arena.effectiveBuildLimit());
        if (!arena.getPoints().isEmpty()) {
            parts.add("points " + String.join("/", arena.getPoints().keySet()));
        }
        if (!arena.getRegionCorners().isEmpty()) {
            parts.add("regions " + String.join("/", arena.getRegionCorners().keySet()));
        }
        for (String type : arena.getTypes()) {
            List<String> missing = arena.missing(type);
            if (!missing.isEmpty()) {
                parts.add(type + " needs " + String.join("/", missing));
            }
        }
        return String.join(" | ", parts);
    }

    // ---- kits ---------------------------------------------------------------------------

    private void kit(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        String action = arg(ctx, 1).toLowerCase(Locale.ROOT);
        Mode mode = args(ctx) > 2 ? mode(ctx, arg(ctx, 2)) : null;
        if (mode == null) {
            if (args(ctx) <= 2) {
                usage(ctx, "/od kit <set|reset|give> <kit>");
            }
            return;
        }
        Object modeName = Text.raw(mode.getDisplayName());
        try {
            switch (action) {
                case "set": {
                    plugin.getKits().set(mode.getId(), Kit.of(player));
                    msg(ctx, "admin.kit-set", "mode", modeName);
                    break;
                }
                case "reset": {
                    plugin.getKits().reset(mode.getId());
                    msg(ctx, "admin.kit-reset", "mode", modeName);
                    break;
                }
                case "give": {
                    mode.kit().apply(player, null);
                    msg(ctx, "admin.kit-given", "mode", modeName);
                    break;
                }
                default:
                    usage(ctx, "/od kit <set|reset|give> <kit>");
                    break;
            }
        } catch (java.io.IOException exception) {
            plugin.logSevere("Could not change the " + mode.getId() + " kit", exception);
            msg(ctx, "general.error");
        }
    }

    // ---- completion ---------------------------------------------------------------------

    @Override
    protected List<String> complete(CommandContext ctx) {
        int count = args(ctx);
        String first = arg(ctx, 0).toLowerCase(Locale.ROOT);
        if (count == 1) {
            return filter(SUBCOMMANDS, first);
        }
        switch (first) {
            case "arena": {
                String action = arg(ctx, 1).toLowerCase(Locale.ROOT);
                if (count == 2) {
                    return filter(ARENA_ACTIONS, action);
                }
                if (count == 3 && !action.equals("create") && !action.equals("list")) {
                    return filter(plugin.getArenas().names(), arg(ctx, 2));
                }
                if (count == 4) {
                    switch (action) {
                        case "set":
                            return filter(SET_POINTS, arg(ctx, 3));
                        case "point":
                            return filter(Arrays.asList("bed1", "bed2", "checkpoint1", "checkpoint2", "checkpoint3",
                                "checkpoint4", "checkpoint5"), arg(ctx, 3));
                        case "region":
                            return filter(List.of("goal1", "goal2"), arg(ctx, 3));
                        case "types":
                            return filter(MAP_TYPES, arg(ctx, 3));
                        default:
                            return List.of();
                    }
                }
                if (count == 5 && action.equals("region")) {
                    return filter(List.of("pos1", "pos2"), arg(ctx, 4));
                }
                return List.of();
            }
            case "kit": {
                if (count == 2) {
                    return filter(List.of("set", "reset", "give"), arg(ctx, 1));
                }
                return count == 3 ? modeIds(arg(ctx, 2)) : List.of();
            }
            case "resetstats": case "endmatch": {
                return count == 2 ? onlineNames(arg(ctx, 1)) : List.of();
            }
            default: {
                return List.of();
            }
        }
    }
}
