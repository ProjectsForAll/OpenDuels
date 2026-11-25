package gg.drak.openduels.command;

import gg.drak.openduels.duel.DuelService;
import gg.drak.openduels.gui.DuelCustomKitMenu;
import gg.drak.openduels.gui.DuelMenu;
import gg.drak.openduels.gui.DuelSetupMenu;
import gg.drak.openduels.gui.LeaderboardMenu;
import gg.drak.openduels.gui.QueueMenu;
import gg.drak.openduels.gui.StatsMenu;
import gg.drak.openduels.match.Match;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.profile.Profile;
import gg.drak.openduels.profile.ProfileState;
import gg.drak.openduels.storage.PlayerStats;
import gg.drak.openduels.storage.StatType;
import gg.drak.openduels.util.Tasks;
import gg.drak.openduels.util.Text;
import host.plas.bou.commands.CommandContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.entity.Player;

/** The commands every player uses. Each class is bound to the plugin.yml command of the same name. */
public final class PlayerCommands {
    private PlayerCommands() {
    }

    /** {@code /duel <player> (kit)}: no kit opens the kit menu; {@code custom} opens the custom kit menu. */
    public static final class Duel extends DuelsCommand {
        private static final String USAGE = "/duel <player> (<kit> (rounds)|<rounds>)";

        public Duel() {
            super("duel", "openduels.duel");
        }

        /** {@code text} as a round count, or null when it is not a number. */
        private static Integer rounds(String text) {
            if (text == null || !text.matches("\\d{1,3}")) {
                return null;
            }
            return Integer.parseInt(text);
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            if (args(ctx) < 1) {
                usage(ctx, USAGE);
                return;
            }
            Player target = online(ctx, arg(ctx, 0));
            if (target == null) {
                return;
            }
            if (args(ctx) < 2) {
                new DuelMenu(player, target).open();
                return;
            }
            // A number in place of the kit picks the rounds and still opens the kit menu.
            Integer onlyRounds = rounds(arg(ctx, 1));
            if (onlyRounds != null) {
                if (onlyRounds < 1 || onlyRounds > DuelService.MAX_ROUNDS) {
                    msg(ctx, "duel.bad-rounds", "max", DuelService.MAX_ROUNDS);
                } else {
                    new DuelMenu(player, target, onlyRounds).open();
                }
                return;
            }
            int rounds = 0;
            if (args(ctx) > 2) {
                Integer parsed = rounds(arg(ctx, 2));
                if (parsed == null || parsed < 1 || parsed > DuelService.MAX_ROUNDS) {
                    msg(ctx, "duel.bad-rounds", "max", DuelService.MAX_ROUNDS);
                    return;
                }
                rounds = parsed;
            }
            if (arg(ctx, 1).equalsIgnoreCase(Mode.CUSTOM_ID)) {
                if (!plugin.getModes().customKitsEnabled()) {
                    msg(ctx, "editor.custom-disabled");
                    return;
                }
                new DuelCustomKitMenu(player, target, rounds).open();
                return;
            }
            Mode mode = mode(ctx, arg(ctx, 1));
            if (mode == null) {
                return;
            }
            if (!plugin.getArenas().hasArenaFor(mode)) {
                msg(ctx, "duel.no-arena", "mode", Text.raw(mode.getDisplayName()));
                return;
            }
            int chosen = rounds;
            new DuelSetupMenu(player, target, mode, chosen, () -> new DuelMenu(player, target, chosen).open()).open();
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            switch (args(ctx)) {
                case 1:
                    return onlineNames(arg(ctx, 0));
                case 2: {
                    List<String> options = new ArrayList<>(plugin.getModes().ids());
                    for (String alias : List.of(Mode.CUSTOM_ID, "neth_pot", "smp", "kart", "current_inv_same", "current_inv_different")) {
                        if (alias.equals(Mode.CUSTOM_ID) ? plugin.getModes().customKitsEnabled() : plugin.getModes().get(alias) != null) {
                            options.add(alias);
                        }
                    }
                    options.addAll(List.of("1", "3", "5"));
                    return filter(options, arg(ctx, 1));
                }
                case 3:
                    return rounds(arg(ctx, 1)) == null ? filter(List.of("1", "3", "5", "7"), arg(ctx, 2)) : List.of();
                default:
                    return List.of();
            }
        }
    }

    /** {@code /accept (player)}: opens the review menu, where the duel is confirmed or denied. */
    public static final class Accept extends DuelsCommand {
        public Accept() {
            super("accept", "openduels.duel");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player != null) {
                plugin.getDuels().accept(player, args(ctx) > 0 ? arg(ctx, 0) : null);
            }
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            Player player = ctx.getCommandSender() instanceof Player ? (Player) ctx.getCommandSender() : null;
            return args(ctx) == 1 && player != null
                    ? filter(plugin.getDuels().senders(player), arg(ctx, 0)) : List.of();
        }
    }

    /** {@code /deny (player)} */
    public static final class Deny extends DuelsCommand {
        public Deny() {
            super("deny", "openduels.duel");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player != null) {
                plugin.getDuels().deny(player, args(ctx) > 0 ? arg(ctx, 0) : null);
            }
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            Player player = ctx.getCommandSender() instanceof Player ? (Player) ctx.getCommandSender() : null;
            return args(ctx) == 1 && player != null
                    ? filter(plugin.getDuels().senders(player), arg(ctx, 0)) : List.of();
        }
    }

    /** {@code /queue (kit)} and {@code /ranked (kit)} */
    public static final class Queue extends DuelsCommand {
        private final boolean ranked;

        public Queue(boolean ranked) {
            super(ranked ? "ranked" : "queue", ranked ? "openduels.queue.ranked" : "openduels.queue");
            this.ranked = ranked;
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            if (args(ctx) < 1) {
                new QueueMenu(player, ranked).open();
                return;
            }
            Mode mode = presetMode(ctx, arg(ctx, 0));
            if (mode == null) {
                return;
            }
            if (!plugin.getArenas().hasArenaFor(mode)) {
                msg(ctx, "duel.no-arena", "mode", Text.raw(mode.getDisplayName()));
                return;
            }
            plugin.getQueues().join(player, mode, ranked);
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            return args(ctx) == 1 ? presetIds(arg(ctx, 0)) : List.of();
        }
    }

    /** {@code /leave}: leaves whatever the player is doing, forfeiting a match in progress. */
    public static final class Leave extends DuelsCommand {
        public Leave() {
            super("leave", null);
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            Profile profile = plugin.getProfiles().get(player);
            if (profile == null) {
                return;
            }
            Match match = profile.getMatch();
            switch (profile.getState()) {
                case QUEUED:
                    plugin.getQueues().leave(player, true);
                    break;
                case EDITING:
                    plugin.getEditors().cancel(player, true);
                    break;
                case ARENA_EDITING:
                    plugin.getArenaEditor().exit(player);
                    break;
                case SPECTATING: {
                    if (match != null) {
                        match.removeSpectator(player);
                    }
                    plugin.getStashes().restore(player);
                    msg(ctx, "spectate.stopped");
                    break;
                }
                case MATCH: {
                    if (match != null) {
                        match.forfeit(player);
                    }
                    plugin.getStashes().restore(player);
                    break;
                }
                default:
                    msg(ctx, "queue.not-queued");
                    break;
            }
        }
    }

    /** {@code /spectate <player>} */
    public static final class Spectate extends DuelsCommand {
        public Spectate() {
            super("spectate", "openduels.spectate");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            if (args(ctx) < 1) {
                usage(ctx, "/spectate <player>");
                return;
            }
            Player target = online(ctx, arg(ctx, 0));
            if (target == null) {
                return;
            }
            Profile profile = plugin.getProfiles().get(player);
            if (profile == null || !profile.isFree()) {
                msg(ctx, "general.must-be-free");
                return;
            }
            Match match = plugin.getMatches().fighting(target);
            if (match == null) {
                msg(ctx, "spectate.not-in-match", "player", target.getName());
                return;
            }
            if (match.addSpectator(player)) {
                msg(ctx, "spectate.started", "player", target.getName());
            } else {
                msg(ctx, "general.error");
            }
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            if (args(ctx) != 1) {
                return List.of();
            }
            List<String> fighting = new ArrayList<>();
            for (Match match : plugin.getMatches().all()) {
                for (String name : match.getNames()) {
                    fighting.add(name);
                }
            }
            return filter(fighting, arg(ctx, 0));
        }
    }

    /** {@code /stats (player)} */
    public static final class Stats extends DuelsCommand {
        public Stats() {
            super("stats", "openduels.stats");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            String name = args(ctx) > 0 ? arg(ctx, 0) : player.getName();
            plugin.getProfiles().lookupStats(name).whenComplete((stats, error) -> Tasks.sync(() -> {
                if (error != null || stats == null) {
                    msg(ctx, "stats.not-found", "player", name);
                    return;
                }
                if (player.isOnline()) {
                    Map<String, PlayerStats> copy = Map.copyOf(stats);
                    PlayerStats global = copy.get(PlayerStats.GLOBAL);
                    new StatsMenu(player, global == null ? name : global.getName(), copy).open();
                }
            }));
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            return args(ctx) == 1 ? onlineNames(arg(ctx, 0)) : List.of();
        }
    }

    /** {@code /leaderboard (kit) (stat)} */
    public static final class Leaderboard extends DuelsCommand {
        public Leaderboard() {
            super("leaderboard", "openduels.leaderboard");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            String modeId = args(ctx) > 0 ? arg(ctx, 0).toLowerCase(java.util.Locale.ROOT) : null;
            if (modeId != null && !modeId.equals(PlayerStats.GLOBAL) && !modeId.equals(Mode.CUSTOM_ID)
                    && plugin.getModes().get(modeId) == null) {
                msg(ctx, "general.unknown-mode", "mode", modeId);
                return;
            }
            StatType stat = args(ctx) > 1 ? StatType.parse(arg(ctx, 1)) : null;
            new LeaderboardMenu(player, modeId, stat).open();
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            if (args(ctx) == 1) {
                List<String> options = new ArrayList<>(plugin.getModes().ids());
                options.add(PlayerStats.GLOBAL);
                options.add(Mode.CUSTOM_ID);
                return filter(options, arg(ctx, 0));
            }
            if (args(ctx) == 2) {
                List<String> stats = new ArrayList<>();
                for (StatType type : StatType.values()) {
                    stats.add(type.getColumn());
                }
                return filter(stats, arg(ctx, 1));
            }
            return List.of();
        }
    }

    /** {@code /kiteditor (<kit>|save|reset|cancel)} */
    public static final class KitEditor extends DuelsCommand {
        public KitEditor() {
            super("kiteditor", "openduels.kiteditor");
        }

        @Override
        protected void execute(CommandContext ctx) {
            Player player = player(ctx);
            if (player == null) {
                return;
            }
            if (args(ctx) < 1) {
                Profile profile = plugin.getProfiles().get(player);
                if (profile != null && profile.getState() == ProfileState.EDITING) {
                    msg(ctx, "general.busy");
                    return;
                }
                new gg.drak.openduels.gui.KitEditorMenu(player).open();
                return;
            }
            switch (arg(ctx, 0).toLowerCase(java.util.Locale.ROOT)) {
                case "save":
                    plugin.getEditors().save(player);
                    break;
                case "reset":
                    plugin.getEditors().reset(player);
                    break;
                case "cancel":
                    plugin.getEditors().cancel(player, true);
                    break;
                default: {
                    Mode mode = presetMode(ctx, arg(ctx, 0));
                    if (mode != null) {
                        plugin.getEditors().startLayout(player, mode);
                    }
                    break;
                }
            }
        }

        @Override
        protected List<String> complete(CommandContext ctx) {
            if (args(ctx) != 1) {
                return List.of();
            }
            List<String> options = new ArrayList<>(List.of("save", "reset", "cancel"));
            options.addAll(plugin.getModes().presetIds());
            return filter(options, arg(ctx, 0));
        }
    }
}
