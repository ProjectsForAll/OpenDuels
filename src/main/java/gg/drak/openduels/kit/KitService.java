package gg.drak.openduels.kit;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.mode.ModeRegistry;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * The preset kit of each mode. A kit is its built-in default unless an admin replaced it
 * with {@code /duels admin kit set}, which stores it in {@code kits/<mode>.kit}.
 */
public final class KitService {
    private final OpenDuels plugin;
    private final File folder;
    private final Map<String, Kit> kits = new ConcurrentHashMap<>();
    private volatile List<ItemStack> palette;

    public KitService(OpenDuels plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "kits");
        reload();
    }

    public void reload() {
        kits.clear();
        palette = null;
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
        palette = null;
    }

    public void reset(String id) throws IOException {
        Files.deleteIfExists(file(id).toPath());
        kits.put(id, DefaultKits.get(id));
        palette = null;
    }

    /**
     * Items players can take into a custom kit: every distinct item in a preset kit (so
     * enchanted gear comes as the presets have it), then the configured extra materials.
     * Stackable items come as full stacks.
     */
    public List<ItemStack> palette() {
        List<ItemStack> cached = palette;
        if (cached != null) {
            return cached;
        }
        List<ItemStack> out = new ArrayList<>();
        for (String id : ModeRegistry.definedIds()) {
            Kit kit = kit(id);
            for (int i = 0; i < Kit.LAYOUT_SLOTS; i++) {
                addDistinct(out, kit.slot(i));
            }
            for (ItemStack piece : kit.getArmor()) {
                addDistinct(out, piece);
            }
        }
        for (String name : plugin.getMainConfig().paletteExtras()) {
            Material material = Material.matchMaterial(name);
            if (material != null && material.isItem() && !material.isAir()) {
                addDistinct(out, new ItemStack(material));
            }
        }
        palette = List.copyOf(out);
        return palette;
    }

    private static void addDistinct(List<ItemStack> out, ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return;
        }
        ItemStack stack = item.clone();
        stack.setAmount(stack.getMaxStackSize());
        for (ItemStack existing : out) {
            if (existing.isSimilar(stack)) {
                return;
            }
        }
        out.add(stack);
    }
}
