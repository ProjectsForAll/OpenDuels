package gg.drak.openduels.command;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.arena.Arena;
import gg.drak.openduels.arena.ArenaService;
import gg.drak.openduels.kit.Kit;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.ModeRegistry;
import gg.drak.openduels.util.Locations;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.commands.CommandContext;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * {@code /duels} (also {@code /openduels}, {@code /od}): player help, and under
 * {@code /duels admin} reloading, arena setup, preset kits and player data.
 *
 * <p>The base command needs no permission. Each admin subcommand is gated by
 * {@code openduels.commands.admin.<subcommand>}, checked here and in completion.
 */
public final class AdminCommand extends DuelsCommand {
    /** Every admin subcommand node is this prefix plus the subcommand name. */
    public static final String ADMIN_NODE = "openduels.commands.admin.";
    private static final List<String> ADMIN_SUBCOMMANDS = List.of(
            "help", "reload", "arena", "kit", "kits", "resetstats", "endmatch", "edit", "wand");
    private static final List<String> ARENA_ACTIONS = List.of(
            "create", "delete", "set", "point", "region", "types", "voidy", "buildlimit", "save", "enable", "disable",
            "info", "list", "tp", "clone");
    private static final List<String> SET_POINTS = List.of("pos1", "pos2", "spawn1", "spawn2", "spectator");
    private static final List<String> TYPE_OPERATIONS = List.of("add", "remove", "list");

    public AdminCommand() {
        super("openduels", null);
    }

    @Override
    protected void execute(CommandContext ctx) {
        if (arg(ctx, 0).equalsIgnoreCase("admin")) {
            admin(ctx);
            return;
        }
        msg(ctx, "help.player");
        if (anyAdmin(ctx.getCommandSender())) {
            msg(ctx, "help.admin-hint");
        }
    }

    // ---- permissions and arguments ------------------------------------------------------

    private static boolean can(CommandSender sender, String subcommand) {
        return sender.hasPermission(ADMIN_NODE + subcommand);
    }

    private static boolean anyAdmin(CommandSender sender) {
        for (String subcommand : ADMIN_SUBCOMMANDS) {
            if (can(sender, subcommand)) {
                return true;
            }
        }
        return false;
    }

    /** Argument {@code index} after {@code admin}. */
    private static String a(CommandContext ctx, int index) {
        return arg(ctx, index + 1);
    }

    /** How many arguments follow {@code admin}. */
    private static int n(CommandContext ctx) {
        return Math.max(0, args(ctx) - 1);
    }

    // ---- admin --------------------------------------------------------------------------

    private void admin(CommandContext ctx) {
        String subcommand = a(ctx, 0).toLowerCase(Locale.ROOT);
        if (subcommand.isEmpty()) {
            subcommand = "help";
        }
        if (ADMIN_SUBCOMMANDS.contains(subcommand) && !can(ctx.getCommandSender(), subcommand)) {
            msg(ctx, "general.no-permission");
            return;
        }
        switch (subcommand) {
            case "reload": {
                plugin.reloadAll();
                msg(ctx, "general.reloaded");
                break;
            }
            case "arena":
                arena(ctx);
                break;
            case "kit":
                kit(ctx);
                break;
            case "kits":
                kits(ctx);
                break;
            case "resetstats": {
                if (n(ctx) < 2) {
                    usage(ctx, "/duels admin resetstats <player>");
                    return;
                }
                String name = a(ctx, 1);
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
                Player target = n(ctx) > 1 ? online(ctx, a(ctx, 1)) : null;
                if (target == null) {
                    if (n(ctx) < 2) {
                        usage(ctx, "/duels admin endmatch <player>");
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
            case "edit": {
                Player player = player(ctx);
                if (player == null) {
                    return;
                }
                if (n(ctx) < 2) {
                    usage(ctx, "/duels admin edit <arena>");
                    return;
                }
                Arena arena = plugin.getArenas().get(a(ctx, 1));
                if (arena == null) {
                    msg(ctx, "admin.arena-unknown", "arena", a(ctx, 1));
                    return;
                }
                plugin.getArenaEditor().enter(player, arena);
                break;
            }
            case "wand": {
                Player player = player(ctx);
                if (player != null) {
                    plugin.getArenaEditor().giveWand(player);
                }
                break;
            }
            default:
                adminHelp(ctx);
                break;
        }
    }

    /** The help lines of every admin subcommand the sender may use. */
    private void adminHelp(CommandContext ctx) {
        CommandSender sender = ctx.getCommandSender();
        if (!anyAdmin(sender)) {
            msg(ctx, "general.no-permission");
            return;
        }
        msg(ctx, "admin.help-header");
        for (String subcommand : ADMIN_SUBCOMMANDS) {
            if (!subcommand.equals("help") && can(sender, subcommand)) {
                msg(ctx, "admin.help-" + subcommand);
            }
        }
    }

    // ---- arenas -------------------------------------------------------------------------

    private void arena(CommandContext ctx) {
        ArenaService arenas = plugin.getArenas();
        String action = a(ctx, 1).toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            msg(ctx, "admin.arena-list", "arenas", arenas.names().isEmpty() ? "none" : String.join(", ", arenas.names()));
            return;
        }
        if (n(ctx) < 3 || !ARENA_ACTIONS.contains(action)) {
            msg(ctx, "admin.help-arena");
            return;
        }
        String name = a(ctx, 2);
        if (action.equals("create")) {
            if (arenas.get(name) != null) {
                msg(ctx, "admin.arena-exists", "arena", name);
            } else if (!name.matches("[A-Za-z0-9_-]{1,32}")) {
                usage(ctx, "/duels admin arena create <name>");
            } else {
                Arena created = arenas.create(name);
                msg(ctx, "admin.arena-created", "arena", name);
                // Players building an arena go straight into the editor, as Practice's map setup does.
                if (ctx.getCommandSender() instanceof Player
                        && !plugin.getArenaEditor().create((Player) ctx.getCommandSender(), created)) {
                    try {
                        arenas.delete(created);
                    } catch (java.io.IOException exception) {
                        plugin.logSevere("Could not remove arena " + name + " after its editor failed to open", exception);
                    }
                }
            }
            return;
        }
        Arena arena = arenas.get(name);
        if (arena == null) {
            msg(ctx, "admin.arena-unknown", "arena", name);
            return;
        }
        boolean readOnly = List.of("info", "tp").contains(action)
                || (action.equals("types") && a(ctx, 3).equalsIgnoreCase("list"));
        if (arena.isInUse() && !readOnly) {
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
                String point = a(ctx, 3).toLowerCase(Locale.ROOT);
                if (player == null) {
                    return;
                }
                if (point.isEmpty()) {
                    usage(ctx, "/duels admin arena point <arena> <point>");
                    return;
                }
                arena.getPoints().put(point, Locations.write(Locations.centred(player.getLocation())));
                arenas.save();
                msg(ctx, "admin.arena-point-set", "point", point, "arena", arena.getName());
                break;
            }
            case "region": {
                Player player = player(ctx);
                String region = a(ctx, 3).toLowerCase(Locale.ROOT);
                String corner = a(ctx, 4).toLowerCase(Locale.ROOT);
                if (player == null) {
                    return;
                }
                if (region.isEmpty() || !(corner.equals("pos1") || corner.equals("pos2"))) {
                    usage(ctx, "/duels admin arena region <arena> <region> <pos1|pos2>");
                    return;
                }
                String[] corners = arena.getRegionCorners().computeIfAbsent(region, ignored -> new String[2]);
                corners[corner.equals("pos1") ? 0 : 1] = Locations.write(player.getLocation().getBlock().getLocation());
                arenas.save();
                msg(ctx, "admin.arena-point-set", "point", region + " " + corner, "arena", arena.getName());
                break;
            }
            case "types":
                types(ctx, arena);
                break;
            case "voidy": case "buildlimit": {
                Integer value;
                try {
                    value = a(ctx, 3).isEmpty() || a(ctx, 3).equalsIgnoreCase("default") ? null : Integer.parseInt(a(ctx, 3));
                } catch (NumberFormatException exception) {
                    usage(ctx, "/duels admin arena " + action + " <arena> (y)");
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
                List<String> missing = arena.missingBasics();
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
                    msg(ctx, "admin.arena-not-ready", "arena", arena.getName(), "missing", String.join(", ", arena.missingBasics()));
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
                msg(ctx, "admin.help-arena");
                break;
        }
    }

    private void setPoint(CommandContext ctx, Arena arena) {
        Player player = player(ctx);
        String point = a(ctx, 3).toLowerCase(Locale.ROOT);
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
                usage(ctx, "/duels admin arena set <arena> <pos1|pos2|spawn1|spawn2|spectator>");
                return;
            }
        }
        plugin.getArenas().save();
        msg(ctx, "admin.arena-point-set", "point", point, "arena", arena.getName());
    }

    private void cloneArena(CommandContext ctx, Arena source) {
        if (n(ctx) < 6) {
            usage(ctx, "/duels admin arena clone <arena> <new name> <dx> <dz>");
            return;
        }
        String name = a(ctx, 3);
        if (plugin.getArenas().get(name) != null) {
            msg(ctx, "admin.arena-exists", "arena", name);
            return;
        }
        if (source.getSnapshot() == null || source.getRegion() == null) {
            msg(ctx, "admin.arena-not-ready", "arena", source.getName(), "missing", String.join(", ", source.missingBasics()));
            return;
        }
        int dx;
        int dz;
        try {
            dx = Integer.parseInt(a(ctx, 4));
            dz = Integer.parseInt(a(ctx, 5));
        } catch (NumberFormatException exception) {
            usage(ctx, "/duels admin arena clone <arena> <new name> <dx> <dz>");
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
        ModeRegistry modes = OpenDuels.getInstance().getModes();
        for (String type : arena.getTypes()) {
            if (modes.arenaType(type) == null) {
                parts.add(type + " matches no enabled kit");
                continue;
            }
            List<String> missing = arena.missing(type);
            if (!missing.isEmpty()) {
                parts.add(type + " needs " + String.join("/", missing));
            }
        }
        return String.join(" | ", parts);
    }

    /** {@code /duels admin arena types <arena> <add|remove|list> (type)} */
    private void types(CommandContext ctx, Arena arena) {
        ModeRegistry modes = plugin.getModes();
        String operation = a(ctx, 3).toLowerCase(Locale.ROOT);
        String input = a(ctx, 4).toLowerCase(Locale.ROOT);
        String valid = String.join(", ", modes.arenaTypes());
        if (operation.equals("list")) {
            msg(ctx, "admin.arena-types-list", "arena", arena.getName(), "types", typesText(arena), "valid", valid);
            return;
        }
        if (!(operation.equals("add") || operation.equals("remove")) || input.isEmpty()) {
            usage(ctx, "/duels admin arena types <arena> <add|remove|list> (type)");
            return;
        }
        if (operation.equals("add")) {
            String type = modes.arenaType(input);
            if (type == null) {
                msg(ctx, "admin.arena-type-invalid", "type", input, "valid", valid);
                return;
            }
            if (!arena.getTypes().add(type)) {
                msg(ctx, "admin.arena-type-already", "arena", arena.getName(), "type", type);
                return;
            }
            plugin.getArenas().save();
            msg(ctx, "admin.arena-type-added", "arena", arena.getName(), "type", type, "modes", hostedText(modes, type));
            List<String> missing = arena.missing(type);
            missing.removeAll(arena.missingBasics());
            if (!missing.isEmpty()) {
                msg(ctx, "admin.arena-type-needs", "arena", arena.getName(), "type", type, "missing", String.join(", ", missing));
            }
            return;
        }
        // Removal matches the stored text, so types no longer valid can still be removed.
        String type = arena.getTypes().contains(input) ? input : modes.arenaType(input);
        if (type == null || !arena.getTypes().remove(type)) {
            msg(ctx, "admin.arena-type-not-set", "arena", arena.getName(), "type", input, "types", typesText(arena));
            return;
        }
        plugin.getArenas().save();
        msg(ctx, "admin.arena-type-removed", "arena", arena.getName(), "type", type, "types", typesText(arena));
        if (arena.getTypes().isEmpty()) {
            msg(ctx, "admin.arena-types-empty", "arena", arena.getName());
        }
    }

    private static String typesText(Arena arena) {
        return arena.getTypes().isEmpty() ? "none" : String.join(", ", arena.getTypes());
    }

    /** The ids of the modes {@code type} hosts, for confirmation messages. */
    private static String hostedText(ModeRegistry modes, String type) {
        List<String> ids = new ArrayList<>();
        for (Mode mode : modes.hostedBy(type)) {
            ids.add(mode.getId());
        }
        if (type.equals(Mode.CUSTOM_ID) || type.equals("flat")) {
            ids.add("custom kits");
        }
        return ids.isEmpty() ? "none" : String.join(", ", ids);
    }

    // ---- kits ---------------------------------------------------------------------------

    private void kit(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        String action = a(ctx, 1).toLowerCase(Locale.ROOT);
        Mode mode = n(ctx) > 2 ? presetMode(ctx, a(ctx, 2)) : null;
        if (mode == null) {
            if (n(ctx) <= 2) {
                usage(ctx, "/duels admin kit <set|reset|give> <kit>");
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
                    mode.kit().give(player);
                    msg(ctx, "admin.kit-given", "mode", modeName);
                    break;
                }
                default:
                    usage(ctx, "/duels admin kit <set|reset|give> <kit>");
                    break;
            }
        } catch (java.io.IOException exception) {
            plugin.logSevere("Could not change the " + mode.getId() + " kit", exception);
            msg(ctx, "general.error");
        }
    }

    /** {@code /duels admin kits <enable|disable|list> (kit)}; {@code custom} toggles custom kits. */
    private void kits(CommandContext ctx) {
        ModeRegistry modes = plugin.getModes();
        String action = a(ctx, 1).toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            List<String> enabled = new ArrayList<>();
            List<String> disabled = new ArrayList<>();
            for (String id : kitIds()) {
                (modes.isEnabled(id) ? enabled : disabled).add(id);
            }
            msg(ctx, "admin.kits-list", "enabled", enabled.isEmpty() ? "none" : String.join(", ", enabled),
                    "disabled", disabled.isEmpty() ? "none" : String.join(", ", disabled));
            return;
        }
        if (!(action.equals("enable") || action.equals("disable")) || n(ctx) < 3) {
            usage(ctx, "/duels admin kits <enable|disable|list> (kit)");
            return;
        }
        String id = ModeRegistry.kitId(a(ctx, 2));
        if (id == null) {
            msg(ctx, "admin.kits-unknown", "kit", a(ctx, 2), "kits", String.join(", ", kitIds()));
            return;
        }
        boolean enable = action.equals("enable");
        String state = enable ? "enabled" : "disabled";
        if (modes.isEnabled(id) == enable) {
            msg(ctx, "admin.kits-already", "mode", kitName(id), "state", state);
            return;
        }
        Object name = kitName(id);
        modes.setEnabled(id, enable);
        if (!enable && !id.equals(Mode.CUSTOM_ID)) {
            plugin.getQueues().removeMode(id);
        }
        msg(ctx, "admin.kits-toggled", "mode", enable ? kitName(id) : name, "state", state);
    }

    /** Every kit {@code kits} can toggle: the built-in modes, then {@code custom}. */
    private static List<String> kitIds() {
        List<String> ids = ModeRegistry.definedIds();
        ids.add(Mode.CUSTOM_ID);
        return ids;
    }

    /** The display name of an enabled kit, or its id while it is disabled. */
    private Object kitName(String id) {
        if (id.equals(Mode.CUSTOM_ID)) {
            return Text.raw("<green>Custom Kits</green>");
        }
        Mode mode = plugin.getModes().get(id);
        return mode == null ? id : Text.raw(mode.getDisplayName());
    }

    // ---- completion ---------------------------------------------------------------------

    @Override
    protected List<String> complete(CommandContext ctx) {
        CommandSender sender = ctx.getCommandSender();
        if (args(ctx) <= 1) {
            List<String> options = new ArrayList<>();
            options.add("help");
            if (anyAdmin(sender)) {
                options.add("admin");
            }
            return filter(options, arg(ctx, 0));
        }
        if (!arg(ctx, 0).equalsIgnoreCase("admin")) {
            return List.of();
        }
        int count = n(ctx);
        String subcommand = a(ctx, 0).toLowerCase(Locale.ROOT);
        if (count == 1) {
            List<String> allowed = new ArrayList<>();
            for (String option : ADMIN_SUBCOMMANDS) {
                if (can(sender, option)) {
                    allowed.add(option);
                }
            }
            return filter(allowed, subcommand);
        }
        if (!ADMIN_SUBCOMMANDS.contains(subcommand) || !can(sender, subcommand)) {
            return List.of();
        }
        switch (subcommand) {
            case "arena":
                return completeArena(ctx, count);
            case "kit": {
                if (count == 2) {
                    return filter(List.of("set", "reset", "give"), a(ctx, 1));
                }
                return count == 3 ? presetIds(a(ctx, 2)) : List.of();
            }
            case "kits": {
                if (count == 2) {
                    return filter(List.of("enable", "disable", "list"), a(ctx, 1));
                }
                String action = a(ctx, 1).toLowerCase(Locale.ROOT);
                if (count != 3 || !(action.equals("enable") || action.equals("disable"))) {
                    return List.of();
                }
                List<String> options = new ArrayList<>();
                for (String id : kitIds()) {
                    if (plugin.getModes().isEnabled(id) != action.equals("enable")) {
                        options.add(id);
                    }
                }
                return filter(options, a(ctx, 2));
            }
            case "resetstats": case "endmatch":
                return count == 2 ? onlineNames(a(ctx, 1)) : List.of();
            case "edit":
                return count == 2 ? filter(plugin.getArenas().names(), a(ctx, 1)) : List.of();
            default:
                return List.of();
        }
    }

    private List<String> completeArena(CommandContext ctx, int count) {
        String action = a(ctx, 1).toLowerCase(Locale.ROOT);
        if (count == 2) {
            return filter(ARENA_ACTIONS, action);
        }
        if (count == 3 && !action.equals("create") && !action.equals("list")) {
            return filter(plugin.getArenas().names(), a(ctx, 2));
        }
        if (count == 4) {
            switch (action) {
                case "set":
                    return filter(SET_POINTS, a(ctx, 3));
                case "point":
                    return filter(Arrays.asList("bed1", "bed2", "checkpoint1", "checkpoint2", "checkpoint3",
                            "checkpoint4", "checkpoint5"), a(ctx, 3));
                case "region":
                    return filter(List.of("goal1", "goal2"), a(ctx, 3));
                case "types":
                    return filter(TYPE_OPERATIONS, a(ctx, 3));
                default:
                    return List.of();
            }
        }
        if (count == 5 && action.equals("region")) {
            return filter(List.of("pos1", "pos2"), a(ctx, 4));
        }
        if (count == 5 && action.equals("types")) {
            String operation = a(ctx, 3).toLowerCase(Locale.ROOT);
            if (operation.equals("add")) {
                return filter(plugin.getModes().arenaTypes(), a(ctx, 4));
            }
            Arena arena = plugin.getArenas().get(a(ctx, 2));
            if (operation.equals("remove") && arena != null) {
                return filter(new ArrayList<>(arena.getTypes()), a(ctx, 4));
            }
        }
        return List.of();
    }
}
