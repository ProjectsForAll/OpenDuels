package gg.drak.openduels.kit;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.ModeRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The preset kit of each mode. A kit is its built-in default unless an admin replaced it
 * with {@code /duels admin kit set}, which stores it in {@code kits/<mode>.kit}.
 */
public final class KitService {
    private final OpenDuels plugin;
    private final File folder;
    private final Map<String, Kit> kits = new ConcurrentHashMap<>();

    public KitService(OpenDuels plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "kits");
        reload();
    }

    public void reload() {
        kits.clear();
        for (String id : ModeRegistry.definedIds()) {
            kits.put(id, load(id));
        }
    }

    private Kit load(String id) {
        File file = file(id);
        if (file.isFile()) {
            try {
                return Kit.fromBase64(Files.readString(file.toPath(), StandardCharsets.UTF_8).trim());
            } catch (IOException | RuntimeException exception) {
                plugin.logSevere("Could not read " + file.getName() + "; using the default " + id + " kit.", exception);
            }
        }
        return DefaultKits.get(id);
    }

    private File file(String id) {
        return new File(folder, id.toLowerCase(Locale.ROOT) + ".kit");
    }

    public Kit kit(String id) {
        return kits.computeIfAbsent(id, DefaultKits::get);
    }

    public boolean isOverridden(String id) {
        return file(id).isFile();
    }

    /** Replaces a mode's kit. Saved layouts for it stop applying because its fingerprint changes. */
    public void set(String id, Kit kit) throws IOException {
        folder.mkdirs();
        Files.writeString(file(id).toPath(), kit.toBase64(), StandardCharsets.UTF_8);
        kits.put(id, kit);
    }

    public void reset(String id) throws IOException {
        Files.deleteIfExists(file(id).toPath());
        kits.put(id, DefaultKits.get(id));
    }
}
