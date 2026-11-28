package gg.drak.openduels;

import gg.drak.openduels.arena.ArenaService;
import gg.drak.openduels.arena.edit.ArenaEditService;
import gg.drak.openduels.command.AdminCommand;
import gg.drak.openduels.command.CustomKitCommand;
import gg.drak.openduels.command.PlayerCommands;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.config.Messages;
import gg.drak.openduels.config.ModesConfig;
import gg.drak.openduels.duel.DuelService;
import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.hook.HookService;
import gg.drak.openduels.kit.GoldenHead;
import gg.drak.openduels.kit.KitRulesListener;
import gg.drak.openduels.kit.KitService;
import gg.drak.openduels.match.MatchListener;
import gg.drak.openduels.match.MatchService;
import gg.drak.openduels.mode.ModeRegistry;
import gg.drak.openduels.papi.PlaceholderHook;
import gg.drak.openduels.profile.ProfileService;
import gg.drak.openduels.profile.StashService;
import gg.drak.openduels.profile.SurvivalGuard;
import gg.drak.openduels.queue.QueueService;
import gg.drak.openduels.storage.DataService;
import gg.drak.openduels.util.Tasks;
import host.plas.bou.BetterPlugin;
import host.plas.bou.libs.usched.scheduling.tasks.MyScheduledTask;
import lombok.Getter;

/**
 * OpenDuels for survival servers: players challenge each other with {@code /duel}, fight
 * in an arena with a preset kit, a custom kit or copies of their own inventories, and get
 * their survival state back afterwards. Queues, arenas and stored stats work as before.
 *
 * <p>Services are created in dependency order in {@link #onBaseEnabled()}; anything that
 * needs another service reaches it through the getters here.
 */
@Getter
public final class OpenDuels extends BetterPlugin {
    @Getter
    private static OpenDuels instance;

    private MainConfig mainConfig;
    private Messages messages;
    private ModesConfig modesConfig;
    private DataService data;
    private KitService kits;
    private ModeRegistry modes;
    private ArenaService arenas;
    private ArenaEditService arenaEditor;
    private ProfileService profiles;
    private StashService stashes;
    private HookService hooks;
    private EditorService editors;
    private MatchService matches;
    private QueueService queues;
    private DuelService duels;
    private final PlaceholderHook placeholders = new PlaceholderHook();
    private MyScheduledTask leaderboardTask;

    @Override
    public void onBaseEnabled() {
        instance = this;
        mainConfig = new MainConfig(this);
        messages = new Messages(this);
        modesConfig = new ModesConfig(this);

        data = new DataService(this);
        data.start();
        kits = new KitService(this);
        modes = new ModeRegistry(modesConfig);
        arenas = new ArenaService(this);
        profiles = new ProfileService(this);
        stashes = new StashService(this);
        hooks = new HookService(this);
        editors = new EditorService(this);
        matches = new MatchService(this);
        queues = new QueueService(this);
        duels = new DuelService(this);
        arenaEditor = new ArenaEditService(this);
        arenas.startInstances();
        registerFactory("golden-head", () -> GoldenHead.create(1));

        registerListener(profiles);
        registerListener(new SurvivalGuard(this));
        registerListener(editors);
        registerListener(new MatchListener(this));
        registerListener(arenas.drops());
        registerListener(new KitRulesListener(this));

        new PlayerCommands.Duel();
        new PlayerCommands.Accept();
        new PlayerCommands.Deny();
        new PlayerCommands.Queue(false);
        new PlayerCommands.Queue(true);
        new PlayerCommands.Leave();
        new PlayerCommands.Spectate();
        new PlayerCommands.Stats();
        new PlayerCommands.Leaderboard();
        new PlayerCommands.KitEditor();
        new CustomKitCommand();
        new AdminCommand();

        queues.start();
        duels.start();
        scheduleLeaderboards();
        placeholders.enable(this);
        profiles.loadOnline();

        logInfo("OpenDuels " + getPluginMeta().getVersion() + " enabled with " + modes.all().size() + " kits and "
                + arenas.all().size() + " arenas.");
    }

    private void scheduleLeaderboards() {
        Tasks.cancel(leaderboardTask);
        long period = Math.max(10, mainConfig.leaderboardRefreshSeconds()) * 20L;
        leaderboardTask = Tasks.timer(data::refreshLeaderboards, 40L, period);
    }

    @Override
    public void onBaseDisable() {
        placeholders.disable();
        Tasks.cancel(leaderboardTask);
        if (queues != null) {
            queues.stop();
        }
        if (duels != null) {
            duels.stop();
        }
        if (matches != null) {
            matches.stopAll();
        }
        if (editors != null) {
            for (org.bukkit.entity.Player player : getServer().getOnlinePlayers()) {
                editors.cancel(player, false);
            }
        }
        if (stashes != null) {
            // Before the server saves and kicks players, so nobody keeps duel items.
            stashes.restoreAll(getServer().getOnlinePlayers());
        }
        if (hooks != null) {
            hooks.shutdown();
        }
        if (arenas != null) {
            arenas.shutdown();
        }
        if (data != null) {
            data.shutdown();
        }
        instance = null;
    }

    /** Re-reads every config file. Arenas and storage settings apply on restart. */
    public void reloadAll() {
        mainConfig.reloadResource(true);
        messages.reloadResource(true);
        modesConfig.reloadResource(true);
        kits.reload();
        modes.reload();
        scheduleLeaderboards();
    }
}
