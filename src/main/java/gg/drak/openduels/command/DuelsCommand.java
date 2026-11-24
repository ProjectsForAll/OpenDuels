package gg.drak.openduels.command;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.Mode;
import host.plas.bou.commands.CommandContext;
import host.plas.bou.commands.SimplifiedCommand;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentSkipListSet;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Base class for every OpenDuels command.
 *
 * <p>BOU binds the executor in the constructor by looking the name up in {@code plugin.yml},
 * so each subclass must be declared there and constructed once per enable.
 */
public abstract class DuelsCommand extends SimplifiedCommand {
    protected final OpenDuels plugin = OpenDuels.getInstance();
    private final String permission;

    protected DuelsCommand(String name, String permission) {
        super(name, OpenDuels.getInstance());
        this.permission = permission;
    }

    protected abstract void execute(CommandContext ctx);

    protected List<String> complete(CommandContext ctx) {
        return List.of();
    }

    @Override
    public final boolean command(CommandContext ctx) {
        if (permission != null && !ctx.getCommandSender().hasPermission(permission)) {
            msg(ctx, "general.no-permission");
            return true;
        }
        try {
            execute(ctx);
        } catch (Throwable throwable) {
            plugin.logSevere("Command /" + getCommandName() + " failed", throwable);
            msg(ctx, "general.error");
        }
        return true;
    }

    @Override
    public final ConcurrentSkipListSet<String> tabComplete(CommandContext ctx) {
        if (permission != null && !ctx.getCommandSender().hasPermission(permission)) {
            return new ConcurrentSkipListSet<>();
        }
        try {
            return new ConcurrentSkipListSet<>(complete(ctx));
        } catch (Throwable throwable) {
            return new ConcurrentSkipListSet<>();
        }
    }

    // ---- helpers ------------------------------------------------------------------------

    protected void msg(CommandContext ctx, String key, Object... placeholders) {
        plugin.getMessages().send(ctx.getCommandSender(), key, placeholders);
    }

    protected void usage(CommandContext ctx, String usage) {
        msg(ctx, "general.usage", "usage", usage);
    }

    /** The sending player, or null after telling a console sender it must be a player. */
    protected Player player(CommandContext ctx) {
        Player player = ctx.getCommandSender() instanceof Player ? (Player) ctx.getCommandSender() : null;
        if (player != null) {
            return player;
        }
        msg(ctx, "general.players-only");
        return null;
    }

    protected static String arg(CommandContext ctx, int index) {
        return index < ctx.getArgCount() ? ctx.getStringArg(index) : "";
    }

    protected static int args(CommandContext ctx) {
        return ctx.getArgCount();
    }

    protected Player online(CommandContext ctx, String name) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            msg(ctx, "general.unknown-player", "player", name);
        }
        return target;
    }

    protected Mode mode(CommandContext ctx, String id) {
        Mode mode = plugin.getModes().get(id);
        if (mode == null) {
            msg(ctx, "general.unknown-mode", "mode", id);
        }
        return mode;
    }

    protected static List<String> filter(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(option);
            }
        }
        return out;
    }

    protected static List<String> onlineNames(String prefix) {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return filter(names, prefix);
    }

    protected List<String> modeIds(String prefix) {
        return filter(plugin.getModes().ids(), prefix);
    }

    /** A mode with a preset kit, or null after telling the sender there is none by that name. */
    protected Mode presetMode(CommandContext ctx, String id) {
        Mode mode = plugin.getModes().get(id);
        if (mode == null || !mode.isPreset()) {
            msg(ctx, "general.unknown-mode", "mode", id);
            return null;
        }
        return mode;
    }

    protected List<String> presetIds(String prefix) {
        return filter(plugin.getModes().presetIds(), prefix);
    }
}
