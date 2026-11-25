package gg.drak.openduels.config;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.util.Text;
import gg.drak.thebase.storage.resources.flat.simple.SimpleConfiguration;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;

/**
 * {@code messages.yml}: every player-facing line, in MiniMessage. Placeholders are written
 * {@code {name}} and passed as alternating name/value pairs; {@code {prefix}} is always
 * available. A message set to an empty string is never sent.
 *
 * <p>The defaults live in a static map because {@link #init()} runs from the superclass
 * constructor, before instance fields exist.
 */
public final class Messages extends SimpleConfiguration {
    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();

    static {
        d("prefix", "<dark_gray>[<gradient:#ff4d4d:#ffa64d><bold>OpenDuels</bold></gradient><dark_gray>]</dark_gray> ");

        d("general.players-only", "{prefix}<red>Only players can use this.");
        d("general.no-permission", "{prefix}<red>You do not have permission to do that.");
        d("general.unknown-player", "{prefix}<red>No online player named <white>{player}</white>.");
        d("general.unknown-mode", "{prefix}<red>No kit named <white>{mode}</white>.");
        d("general.error", "{prefix}<red>Something went wrong. Check the console.");
        d("general.usage", "{prefix}<red>Usage: <white>{usage}</white>");
        d("general.reloaded", "{prefix}<green>Configuration reloaded.");
        d("general.busy", "{prefix}<red>You cannot do that right now.");
        d("general.must-be-free", "{prefix}<red>You cannot do that while dueling, spectating or editing a kit.");
        d("general.command-blocked", "{prefix}<red>You cannot use that command right now. Use <white>/leave</white> first.");
        d("general.data-loading", "{prefix}<red>Your data is still loading, try again in a moment.");

        d("queue.joined", "{prefix}<gray>Joined the {ranked} queue for {mode}<gray>.");
        d("queue.left", "{prefix}<gray>You left the queue.");
        d("queue.kit-disabled", "{prefix}<red>The {mode} <red>kit was disabled, so you left its queue.");
        d("queue.not-queued", "{prefix}<red>You are not in a queue.");
        d("queue.ranked-disabled", "{prefix}<red>{mode} <red>has no ranked queue.");
        d("queue.searching", "<gray>Searching for {mode} <gray>({ranked}) <dark_gray>|</dark_gray> <white>{time}</white>");
        d("queue.searching-range", "<gray>Searching for {mode} <gray>({ranked}) <dark_gray>|</dark_gray> <white>{time}</white> <dark_gray>|</dark_gray> <gold>ELO {min} to {max}</gold>");
        d("queue.no-arena", "<red>Waiting for a free {mode} <red>arena...");
        d("queue.label-ranked", "<gold>ranked</gold>");
        d("queue.label-unranked", "<aqua>unranked</aqua>");

        d("duel.self", "{prefix}<red>You cannot duel yourself.");
        d("duel.target-busy", "{prefix}<red><white>{player}</white> is busy right now.");
        d("duel.already-sent", "{prefix}<red>You already sent <white>{player}</white> a duel request.");
        d("duel.sent", "{prefix}<gray>Sent <white>{player}</white> a {mode} <gray>duel request.");
        d("duel.received", "{prefix}<white>{player}</white> <gray>challenged you to {mode}<gray>! "
                + "<click:run_command:'/accept {player}'><hover:show_text:'<green>Review and accept'><green><bold>[ACCEPT]</bold></green></hover></click> "
                + "<click:run_command:'/deny {player}'><hover:show_text:'<red>Deny'><red><bold>[DENY]</bold></red></hover></click>");
        d("duel.settings-warning", "<yellow><italic>Warning: <light_purple><italic>{player} <yellow><italic>has changed settings for this match. Ensure you are okay with their changes.");
        d("duel.mutual", "{prefix}<gray>You and <white>{player}</white> <gray>challenged each other to {mode}<gray>, so the duel is on!");
        d("duel.mutual-review", "{prefix}<white>{player}</white> <gray>already challenged you to {mode} <gray>with other settings. Review them below.");
        d("duel.request-gone", "{prefix}<red>The duel request from <white>{player}</white> <red>is no longer waiting.");
        d("duel.no-request", "{prefix}<red>You have no pending duel request from <white>{player}</white>.");
        d("duel.no-requests", "{prefix}<red>You have no pending duel requests.");
        d("duel.denied", "{prefix}<gray>You denied <white>{player}</white><gray>'s duel request.");
        d("duel.was-denied", "{prefix}<white>{player}</white> <gray>denied your duel request.");
        d("duel.expired", "{prefix}<gray>Your duel request to <white>{player}</white> <gray>expired.");
        d("duel.empty-inventory", "{prefix}<red>Your inventory is empty, so there is nothing to copy.");
        d("duel.sender-empty-inventory", "{prefix}<red><white>{player}</white><red>'s inventory is empty now, so the duel cannot start.");
        d("duel.rounds", "{prefix}<gray>Best of <white>{rounds}</white> <gray>rounds.");
        d("duel.bad-rounds", "{prefix}<red>Rounds must be a number from 1 to {max}.");
        d("duel.default-set", "{prefix}<green>Preset <white>{preset}</white> <green>is now your default for this kit.");
        d("duel.default-reset", "{prefix}<gray>Your default for this kit is back to the server default.");
        d("duel.preset-saved", "{prefix}<green>Saved these settings to preset <white>{preset}</white>.");
        d("duel.preset-deleted", "{prefix}<gray>Deleted preset <white>{preset}</white>.");
        d("duel.building-arena", "{prefix}<gray>Building a {mode} <gray>arena; the duel starts in a moment.");
        d("duel.kit-disabled", "{prefix}<red>The {mode} <red>kit is disabled.");
        d("duel.no-arena", "{prefix}<red>There is no free arena for {mode}<red> right now.");

        d("match.found", "{prefix}<gray>Match found! <white>{player1}</white> <gray>vs</gray> <white>{player2}</white> <dark_gray>|</dark_gray> {mode} <dark_gray>|</dark_gray> <gray>Arena: <white>{arena}</white>");
        d("match.ranked-found", "{prefix}<gray>Ranked match found! <white>{player1}</white> <gold>({elo1})</gold> <gray>vs</gray> <white>{player2}</white> <gold>({elo2})</gold> <dark_gray>|</dark_gray> {mode}");
        d("match.countdown-title", "<yellow><bold>{seconds}</bold></yellow>");
        d("match.countdown-subtitle", "<gray>Get ready...");
        d("match.countdown-chat", "{prefix}<gray>Starting in <yellow>{seconds}</yellow>...");
        d("match.fight-title", "<green><bold>FIGHT!</bold></green>");
        d("match.round-start", "{prefix}<gray>Round <white>{round}</white> <dark_gray>|</dark_gray> <white>{score1}</white> <gray>-</gray> <white>{score2}</white>");
        d("match.round-won", "{prefix}<white>{player}</white> <gray>won the round! <dark_gray>|</dark_gray> <white>{score1}</white> <gray>-</gray> <white>{score2}</white>");
        d("match.killed", "{prefix}<red>{victim}</red> <gray>was killed by</gray> <green>{killer}</green><gray>.");
        d("match.died", "{prefix}<red>{victim}</red> <gray>died.");
        d("match.respawning", "<gray>Respawning in <yellow>{seconds}</yellow>...");
        d("match.winner-title", "<green><bold>VICTORY!</bold></green>");
        d("match.loser-title", "<red><bold>DEFEAT!</bold></red>");
        d("match.draw-title", "<yellow><bold>DRAW!</bold></yellow>");
        d("match.end-subtitle", "<white>{winner}</white> <gray>won the match");
        d("match.end-chat", "{prefix}<green><bold>WINNER:</bold></green> <white>{winner}</white> <dark_gray>|</dark_gray> <red><bold>LOSER:</bold></red> <white>{loser}</white>");
        d("match.elo-change", "{prefix}<gray>ELO: <white>{old}</white> <dark_gray>-></dark_gray> <white>{new}</white> {delta}");
        d("match.draw", "{prefix}<yellow>The match ended in a draw (time limit reached).");
        d("match.forfeit", "{prefix}<white>{player}</white> <gray>left the match and forfeited.");
        d("match.health-left", "{prefix}<white>{player}</white> <gray>finished with</gray> <red>{health} ❤</red>");
        d("match.below-name", "<red>❤</red>");
        d("match.below-name-hearts", "<white>{hearts}</white>");
        d("match.cannot-break", "{prefix}<red>You cannot break that block.");
        d("match.cannot-build-here", "{prefix}<red>You cannot build here.");
        d("match.time-left", "<gray>Time left: <white>{time}</white>");
        d("match.setup-failed", "{prefix}<red>The match could not start, so everyone got their items back.");
        d("match.not-in-match", "{prefix}<red>You are not in a match.");

        d("bridge.scored", "{prefix}<white>{player}</white> <gold>scored!</gold> <dark_gray>|</dark_gray> <white>{score1}</white> <gray>-</gray> <white>{score2}</white>");
        d("bed.destroyed", "{prefix}<white>{player}</white> <red>destroyed</red> <white>{owner}</white><gray>'s bed! They can no longer respawn.");
        d("bed.own", "{prefix}<red>You cannot break your own bed.");
        d("bedrush.claimed", "{prefix}<white>{player}</white> <gold>claimed checkpoint {checkpoint}!</gold>");
        d("bedrush.own", "{prefix}<red>You already own that checkpoint.");
        d("bedrush.not-adjacent", "{prefix}<red>Claim an adjacent checkpoint first.");
        d("boxing.hits", "<gray>Hits: <green>{hits}</green> <dark_gray>|</dark_gray> <gray>Opponent: <red>{opponent}</red> <dark_gray>|</dark_gray> <gray>First to <white>{target}</white>");

        d("spectate.started", "{prefix}<gray>You are now spectating <white>{player}</white><gray>. Use <white>/leave</white> to stop.");
        d("spectate.not-in-match", "{prefix}<red><white>{player}</white> is not in a match.");
        d("spectate.joined", "{prefix}<white>{player}</white> <gray>is now spectating.");
        d("spectate.stopped", "{prefix}<gray>You stopped spectating.");

        d("editor.layout-started", "{prefix}<gray>Arrange your {mode} <gray>kit, then "
                + "<click:run_command:'/kiteditor save'><hover:show_text:'<green>Save this layout'><green><bold>[SAVE]</bold></green></hover></click> "
                + "<click:run_command:'/kiteditor reset'><hover:show_text:'<yellow>Restore the default layout'><yellow><bold>[RESET]</bold></yellow></hover></click> "
                + "<click:run_command:'/kiteditor cancel'><hover:show_text:'<red>Leave without saving'><red><bold>[CANCEL]</bold></red></hover></click>");
        d("editor.layout-saved", "{prefix}<green>Saved your {mode} <green>layout.");
        d("editor.layout-reset", "{prefix}<yellow>Your {mode} <yellow>layout is back to default.");
        d("editor.layout-invalid", "{prefix}<red>Your inventory no longer matches the kit. Move items around without removing any.");
        d("editor.cancelled", "{prefix}<gray>Left the editor without saving.");
        d("editor.not-editing", "{prefix}<red>You are not editing a kit.");
        d("editor.custom-started", "{prefix}<gray>Editing custom kit <white>{name}</white><gray>. Click a slot to add items, "
                + "right click one to enchant or change it; closing the editor saves it.");
        d("editor.custom-saved", "{prefix}<green>Saved custom kit <white>{name}</white><green>.");
        d("editor.custom-discarded", "{prefix}<yellow>Discarded your changes.");
        d("editor.custom-locked", "{prefix}<red>You have not unlocked custom kit slot <white>{slot}</white>.");
        d("editor.prompt-rename", "{prefix}<yellow>Type a new name for this kit in chat, or <white>cancel</white> to keep it.");
        d("editor.prompt-cancelled", "{prefix}<gray>Cancelled.");
        d("editor.inventory-full", "{prefix}<red>Your kit is full. Throw something in the trash can first.");
        d("editor.wrong-armor-slot", "{prefix}<red>That item does not go in the <white>{slot}</white> slot.");
        d("editor.icon-needs-items", "{prefix}<red>Add items to your kit first, then pick an icon.");
        d("editor.template-loaded", "{prefix}<green>Loaded {mode} <green>as a template.");
        d("customkit.share-empty", "{prefix}<red>Add items to your kit before sharing it.");
        d("customkit.share-code", "{prefix}<gray>Share code: <click:copy_to_clipboard:'{code}'><hover:show_text:'<yellow>Click to copy'>"
                + "<green><bold>{code}</bold></green></hover></click><gray>. Others can use "
                + "<yellow>/customkit import {code}</yellow><gray> to import it. <dark_gray>Expires in 5 minutes.");
        d("customkit.import-invalid", "{prefix}<red>That share code is invalid or has expired.");
        d("customkit.import-no-slot", "{prefix}<red>You have no empty custom kit slot.");
        d("customkit.imported", "{prefix}<green>Imported the kit into slot <white>{slot}</white><green>.");
        d("editor.custom-empty", "{prefix}<red>A custom kit needs at least one item.");
        d("editor.custom-deleted", "{prefix}<gray>Deleted custom kit <white>{name}</white><gray>.");
        d("editor.custom-disabled", "{prefix}<red>Custom kits are disabled on this server.");
        d("editor.custom-limit", "{prefix}<red>All <white>{max}</white> of your custom kit slots are in use.");
        d("editor.custom-renamed", "{prefix}<gray>Renamed custom kit to <white>{name}</white><gray>.");
        d("editor.custom-unknown", "{prefix}<red>You have no custom kit in slot <white>{slot}</white>.");
        d("editor.custom-name-invalid", "{prefix}<red>Kit names are 1 to 24 letters, numbers, spaces, dashes or underscores.");

        d("stats.header", "<dark_gray><strikethrough>          </strikethrough></dark_gray> <gold><bold>{player}</bold></gold> <dark_gray><strikethrough>          </strikethrough></dark_gray>");
        d("stats.line", "{mode}<dark_gray>:</dark_gray> <green>{wins}W</green> <red>{losses}L</red> <gray>|</gray> <white>{kills}K {deaths}D</white> <gray>|</gray> <gold>{elo} ELO</gold> <gray>|</gray> <yellow>streak {streak}</yellow>");
        d("stats.not-found", "{prefix}<red>No stats found for <white>{player}</white>.");
        d("leaderboard.header", "<dark_gray><strikethrough>        </strikethrough></dark_gray> <gold><bold>TOP {stat}</bold></gold> <gray>({mode}<gray>)</gray> <dark_gray><strikethrough>        </strikethrough></dark_gray>");
        d("leaderboard.line", "<yellow>#{rank}</yellow> <white>{player}</white> <dark_gray>-</dark_gray> <gold>{value}</gold>");
        d("leaderboard.empty", "{prefix}<gray>No one is on this leaderboard yet.");

        d("admin.arena-created", "{prefix}<green>Created arena <white>{arena}</white><green>.");
        d("admin.arena-exists", "{prefix}<red>Arena <white>{arena}</white> already exists.");
        d("admin.arena-unknown", "{prefix}<red>No arena named <white>{arena}</white>.");
        d("admin.arena-deleted", "{prefix}<gray>Deleted arena <white>{arena}</white><gray>.");
        d("admin.arena-point-set", "{prefix}<green>Set <white>{point}</white> <green>for <white>{arena}</white><green>.");
        d("admin.arena-types-list", "{prefix}<gray>Arena <white>{arena}</white> <gray>hosts: <white>{types}</white><newline><gray>Valid types: <white>{valid}</white>");
        d("admin.arena-type-added", "{prefix}<green>Arena <white>{arena}</white> <green>now hosts <white>{type}</white><green>: <white>{modes}</white>");
        d("admin.arena-type-removed", "{prefix}<yellow>Arena <white>{arena}</white> <yellow>no longer hosts <white>{type}</white><yellow>. Types: <white>{types}</white>");
        d("admin.arena-type-already", "{prefix}<red>Arena <white>{arena}</white> already hosts <white>{type}</white>.");
        d("admin.arena-type-not-set", "{prefix}<red>Arena <white>{arena}</white> does not host <white>{type}</white>. Types: <white>{types}</white>");
        d("admin.arena-type-invalid", "{prefix}<red>Unknown arena type <white>{type}</white>. Valid types: <white>{valid}</white>");
        d("admin.arena-type-needs", "{prefix}<yellow>For <white>{type}</white><yellow>, <white>{arena}</white> <yellow>still needs: <white>{missing}</white>");
        d("admin.arena-types-empty", "{prefix}<yellow>Arena <white>{arena}</white> <yellow>has no types left, so no kit can use it.");
        d("admin.arena-saved", "{prefix}<green>Saved a snapshot of <white>{arena}</white> <green>({blocks} blocks). It is now <white>{state}</white><green>.");
        d("admin.arena-not-ready", "{prefix}<red>Arena <white>{arena}</white> is missing: <white>{missing}</white>");
        d("admin.arena-in-use", "{prefix}<red>Arena <white>{arena}</white> is in use.");
        d("admin.arena-toggled", "{prefix}<gray>Arena <white>{arena}</white> <gray>is now <white>{state}</white><gray>.");
        d("admin.arena-cloned", "{prefix}<green>Cloned <white>{arena}</white> <green>to <white>{clone}</white><green>, offset {dx}, {dz}.");
        d("admin.arena-info", "{prefix}<gray>{arena}: <white>{info}</white>");
        d("admin.arena-list", "{prefix}<gray>Arenas: <white>{arenas}</white>");
        d("admin.kit-set", "{prefix}<green>The {mode} <green>kit now uses your inventory.");
        d("admin.kit-reset", "{prefix}<yellow>The {mode} <yellow>kit is back to its default.");
        d("admin.kit-given", "{prefix}<gray>Gave you the {mode} <gray>kit.");
        d("admin.kits-toggled", "{prefix}<green>The {mode} <green>kit is now <white>{state}</white><green>.");
        d("admin.kits-already", "{prefix}<gray>The {mode} <gray>kit is already <white>{state}</white><gray>.");
        d("admin.kits-unknown", "{prefix}<red>No kit named <white>{kit}</white><red>. Kits: <white>{kits}</white>");
        d("admin.kits-list", "{prefix}<gray>Enabled: <green>{enabled}</green><newline><gray>Disabled: <red>{disabled}</red>");
        d("admin.stats-reset", "{prefix}<yellow>Reset the stats of <white>{player}</white><yellow>.");
        d("admin.match-ended", "{prefix}<yellow>Ended the match of <white>{player}</white><yellow>.");
        // Admin help is one key per subcommand, so each sender sees only the lines they may use.
        d("admin.help-header", "<gold><bold>OPENDUELS ADMIN</bold></gold>");
        d("admin.help-reload", "<yellow>/duels admin reload</yellow> <gray>Reload configuration");
        d("admin.help-arena", String.join("<newline>",
                "<yellow>/duels admin arena create <name></yellow> <gray>Create an arena and open its editor where you stand",
                "<yellow>/duels admin arena set <arena> <point></yellow> <gray>Set pos1, pos2, spawn1, spawn2, spectator",
                "<yellow>/duels admin arena point <arena> <point></yellow> <gray>Set a named point (bed1, checkpoint1...)",
                "<yellow>/duels admin arena region <arena> <region> <pos1|pos2></yellow> <gray>Set a named region corner (goal1, goal2)",
                "<yellow>/duels admin arena types <arena> <add|remove|list> (type)</yellow> <gray>Map types or kits the arena hosts",
                "<yellow>/duels admin arena voidy|buildlimit <arena> (y)</yellow> <gray>Override the void or build height",
                "<yellow>/duels admin arena save <arena></yellow> <gray>Snapshot the arena blocks",
                "<yellow>/duels admin arena clone <arena> <new name> <dx> <dz></yellow> <gray>Copy an arena",
                "<yellow>/duels admin arena enable|disable|delete|info|tp <arena></yellow>",
                "<yellow>/duels admin arena list</yellow>"));
        d("admin.help-kit", "<yellow>/duels admin kit set|reset|give <kit></yellow> <gray>Manage preset kits (give adds to your inventory)");
        d("admin.help-kits", "<yellow>/duels admin kits enable|disable <kit></yellow> <gray>Show or hide a kit everywhere (custom for custom kits); <yellow>list</yellow> shows each");
        d("admin.help-resetstats", "<yellow>/duels admin resetstats <player></yellow> <gray>Wipe a player's stats");
        d("admin.help-endmatch", "<yellow>/duels admin endmatch <player></yellow> <gray>Force end a match");
        d("admin.help-edit", "<yellow>/duels admin edit <arena></yellow> <gray>Edit an arena in place");
        d("admin.help-wand", "<yellow>/duels admin wand</yellow> <gray>Get the arena selection wand");

        d("help.player", String.join("<newline>",
                "<gold><bold>DUELS</bold></gold>",
                "<yellow>/duel <player> (<kit> (rounds)|<rounds>)</yellow> <gray>Challenge a player",
                "<yellow>/accept (player)</yellow> <gray>or</gray> <yellow>/deny (player)</yellow> <gray>Answer a duel request",
                "<yellow>/queue (kit)</yellow> <gray>or</gray> <yellow>/ranked (kit)</yellow> <gray>Join a queue",
                "<yellow>/leave</yellow> <gray>Leave your queue, match, editor or spectating",
                "<yellow>/spectate <player></yellow> <gray>Watch a match",
                "<yellow>/stats (player)</yellow> <gray>or</gray> <yellow>/leaderboard (kit) (stat)</yellow> <gray>View stats",
                "<yellow>/kiteditor (kit)</yellow> <gray>Arrange your kit layouts",
                "<yellow>/customkit</yellow> <gray>Build your own kits"));
        d("help.admin-hint", "<yellow>/duels admin</yellow> <gray>Administration commands");

        d("arena-edit.entered", "{prefix}<green>Editing arena <white>{arena}</white><green>. Your survival inventory is saved; "
                + "use the hotbar tools, and the <aqua>Arena Editor</aqua> <green>item to save or exit.");
        d("arena-edit.exited", "{prefix}<gray>Left the editor for <white>{arena}</white><gray>.");
        d("arena-edit.discarded", "{prefix}<yellow>Left the editor for <white>{arena}</white> <yellow>without saving. "
                + "Changed blocks stay until the arena is next restored.");
        d("arena-edit.create-cancelled", "{prefix}<yellow>Left the editor before saving, so arena <white>{arena}</white> <yellow>was not created.");
        d("arena-edit.restoring-blocks", "{prefix}<gray>Restoring the blocks of <white>{arena}</white> <gray>from its last save.");
        d("arena-edit.already-editing", "{prefix}<red>You are already editing <white>{arena}</white><red>.");
        d("arena-edit.taken", "{prefix}<red><white>{player}</white> <red>is already editing <white>{arena}</white><red>.");
        d("arena-edit.in-use", "{prefix}<red>Arena <white>{arena}</white> <red>is in use or restoring. Try again when it is free.");
        d("arena-edit.not-editing", "{prefix}<red>You are not editing an arena.");
        d("arena-edit.arena-removed", "{prefix}<red>Arena <white>{arena}</white> <red>no longer exists, so you left the editor.");
        d("arena-edit.world-missing", "{prefix}<red>World <white>{world}</white> <red>is not loaded, so the region cannot be saved.");
        d("arena-edit.inventory-full", "{prefix}<red>Your inventory is full.");
        d("arena-edit.wand-given", "{prefix}<gold>Left click a block for position 1, right click for position 2.");
        d("arena-edit.wand-pos", "{prefix}<gold>Position {corner}: <white>{x}, {y}, {z}");
        d("arena-edit.wand-world", "{prefix}<yellow>Position {corner} was in another world and was cleared.");
        d("arena-edit.selection", "{prefix}<gray>Selection: <white>{sx}x{sy}x{sz}</white> <gray>({blocks} blocks)");
        d("arena-edit.no-selection", "{prefix}<red>Select two corners with the wand first.");
        d("arena-edit.region-set", "{prefix}<green>Set <white>{region}</white> <green>from your selection (<white>{sx}x{sy}x{sz}</white><green>).");
        d("arena-edit.region-cleared", "{prefix}<gray>Cleared <white>{region}</white><gray>.");
        d("arena-edit.region-selected", "{prefix}<gold>Selected <white>{region}</white> <gold>with your wand.");
        d("arena-edit.region-unset", "{prefix}<red><white>{region}</white> <red>is not set.");
        d("arena-edit.point-set", "{prefix}<green>Set <white>{point}</white> <green>at <white>{x}, {y}, {z}</white><green>.");
        d("arena-edit.point-cleared", "{prefix}<gray>Cleared <white>{point}</white><gray>.");
        d("arena-edit.point-unset", "{prefix}<red><white>{point}</white> <red>is not set.");
        d("arena-edit.point-target", "{prefix}<aqua>Point setter: <white>{point}</white>");
        d("arena-edit.types-set", "{prefix}<green>Map types: <white>{types}</white>");
        d("arena-edit.value-set", "{prefix}<green>{setting} is now <white>{value}</white><green>.");
        d("arena-edit.nothing-to-teleport", "{prefix}<red>Set a spawn or the region first.");
        d("arena-edit.saved", "{prefix}<green>Saved <white>{arena}</white> <green>({blocks} blocks). It is now <white>{state}</white><green>.");
        d("arena-edit.saved-no-region", "{prefix}<yellow>Saved the settings of <white>{arena}</white><yellow>, "
                + "but it has no region yet, so no blocks were captured.");
        d("arena-edit.save-missing", "{prefix}<yellow>{type} still needs: <white>{missing}</white>");
        d("arena-edit.clean-on", "{prefix}<yellow>Clean build mode: tools put away. Click the bundle to bring them back.");
        d("arena-edit.clean-off", "{prefix}<yellow>Tools are back.");
        d("arena-edit.outside-region", "<red>You can only build inside the arena region while editing.");
        d("arena-edit.no-region", "<red>Set the arena region with the wand first.");
        d("arena-edit.container-blocked", "<red>Only containers inside the arena open while editing.");
        d("arena-edit.drop-blocked", "<red>Nothing can be dropped while editing.");
        d("arena-edit.tool-locked", "<red>Editor tools stay in your inventory.");
        d("arena-edit.status", "<aqua>Editing <white>{arena}</white> <dark_gray>|</dark_gray> <gray>Point: <white>{point}</white>");
        d("arena-edit.status-unsaved", "<aqua>Editing <white>{arena}</white> <dark_gray>|</dark_gray> <gray>Point: <white>{point}</white> "
                + "<dark_gray>|</dark_gray> <yellow>Unsaved changes");
    }

    private static void d(String key, String value) {
        DEFAULTS.put(key, value);
    }

    public Messages(OpenDuels plugin) {
        super("messages.yml", plugin, false);
    }

    @Override
    public void init() {
        DEFAULTS.forEach(this::getOrSetDefault);
    }

    /** The raw MiniMessage text at {@code key} with placeholders applied. */
    public String raw(String key, Object... placeholders) {
        String fallback = DEFAULTS.getOrDefault(key, key);
        String template = getOrSetDefault(key, fallback);
        if (template == null || template.isEmpty()) {
            return "";
        }
        String prefix = getOrSetDefault("prefix", DEFAULTS.get("prefix"));
        return Text.apply(template.replace("{prefix}", prefix == null ? "" : prefix), placeholders);
    }

    public Component get(String key, Object... placeholders) {
        return Text.mm(raw(key, placeholders));
    }

    public void send(Audience audience, String key, Object... placeholders) {
        String text = raw(key, placeholders);
        if (audience != null && !text.isEmpty()) {
            audience.sendMessage(Text.mm(text));
        }
    }

    public void actionBar(Audience audience, String key, Object... placeholders) {
        String text = raw(key, placeholders);
        if (audience != null && !text.isEmpty()) {
            audience.sendActionBar(Text.mm(text));
        }
    }

    public void title(Audience audience, String titleKey, String subtitleKey, Title.Times times, Object... placeholders) {
        if (audience == null) {
            return;
        }
        Component title = titleKey == null ? Component.empty() : get(titleKey, placeholders);
        Component subtitle = subtitleKey == null ? Component.empty() : get(subtitleKey, placeholders);
        audience.showTitle(Title.title(title, subtitle, times));
    }
}
