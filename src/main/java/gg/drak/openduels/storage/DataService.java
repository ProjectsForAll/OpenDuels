package gg.drak.openduels.storage;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.config.MainConfig;
import gg.drak.openduels.mode.Mode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import lombok.Getter;

/**
 * Owns the {@link Storage} backend and the single thread every storage call runs on. One
 * thread keeps writes in submission order, which the SQL upserts rely on.
 *
 * <p>Leaderboards are read from a cache refreshed on that thread every
 * {@code leaderboards.refresh-seconds}, so menus and placeholders never wait on storage.
 */
public final class DataService {
    private final OpenDuels plugin;
    @Getter
    private Storage storage;
    @Getter
    private boolean available;
    private volatile Thread thread;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread created = new Thread(runnable, "OpenDuels-Storage");
        created.setDaemon(true);
        thread = created;
        return created;
    });
    private final Map<String, List<LeaderboardEntry>> leaderboards = new ConcurrentHashMap<>();

    public DataService(OpenDuels plugin) {
        this.plugin = plugin;
    }

    /** Connects to the configured backend. Runs on the main thread during enable. */
    public void start() {
        MainConfig config = plugin.getMainConfig();
        String type = config.storageType().toLowerCase(Locale.ROOT);
        switch (type) {
            case "mysql": case "mariadb":
                storage = new SqlStorage(true, config, plugin.getDataFolder());
                break;
            case "mongo": case "mongodb":
                storage = new MongoStorage(config);
                break;
            default:
                storage = new SqlStorage(false, config, plugin.getDataFolder());
                break;
        }
        try {
            storage.init();
            available = true;
            plugin.logInfo("Connected to " + type + " storage.");
        } catch (Throwable throwable) {
            available = false;
            plugin.logSevere("Could not connect to " + type + " storage. Stats, layouts and custom kits will not be "
                    + "saved until the storage section of config.yml is fixed and the server restarts.", throwable);
        }
    }

    /** Queues work on the storage thread; failures are logged, never thrown. */
    public void run(StorageTask task) {
        if (!available) {
            return;
        }
        executor.execute(() -> {
            try {
                task.run(storage);
            } catch (Throwable throwable) {
                plugin.logSevere("Storage task failed", throwable);
            }
        });
    }

    /**
     * Runs {@code task} on the storage thread and completes with its result. Called from that
     * thread, the task runs inline so a caller joining the result never waits on itself.
     */
    public <T> CompletableFuture<T> supply(StorageCall<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (!available) {
            future.completeExceptionally(new IllegalStateException("Storage is not available"));
            return future;
        }
        Callable<T> call = () -> task.call(storage);
        if (Thread.currentThread() == thread) {
            complete(future, call);
        } else {
            executor.execute(() -> complete(future, call));
        }
        return future;
    }

    private void complete(CompletableFuture<?> future, Callable<?> call) {
        try {
            @SuppressWarnings("unchecked")
            CompletableFuture<Object> raw = (CompletableFuture<Object>) future;
            raw.complete(call.call());
        } catch (Throwable throwable) {
            plugin.logSevere("Storage call failed", throwable);
            future.completeExceptionally(throwable);
        }
    }

    // ---- leaderboards -------------------------------------------------------------------

    public void refreshLeaderboards() {
        if (!available) {
            return;
        }
        List<String> modes = new ArrayList<>();
        modes.add(PlayerStats.GLOBAL);
        for (Mode mode : plugin.getModes().all()) {
            modes.add(mode.getId());
        }
        modes.add(Mode.CUSTOM_ID);
        int size = Math.max(1, plugin.getMainConfig().leaderboardSize());
        run(store -> {
            for (String mode : modes) {
                for (StatType stat : StatType.values()) {
                    leaderboards.put(key(mode, stat), store.top(mode, stat, size));
                }
            }
        });
    }

    /** The cached board, best first; empty until the first refresh finishes. */
    public List<LeaderboardEntry> leaderboard(String mode, StatType stat) {
        return leaderboards.getOrDefault(key(mode, stat), List.of());
    }

    private static String key(String mode, StatType stat) {
        return mode + ":" + stat.name();
    }

    /** Drains queued writes, then closes the backend. */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                plugin.logWarning("Timed out waiting for queued storage writes; some may be lost.");
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
        if (storage != null) {
            storage.close();
        }
    }

    @FunctionalInterface
    public interface StorageTask {
        void run(Storage storage) throws Exception;
    }

    @FunctionalInterface
    public interface StorageCall<T> {
        T call(Storage storage) throws Exception;
    }
}
