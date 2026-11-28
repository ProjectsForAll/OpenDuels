package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import gg.drak.openduels.util.Tasks;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Curios (TheIllusiveC4) adds equipment slots outside the vanilla inventory on NeoForge hybrid
 * servers. They belong to the player's survival state like the inventory does:
 * <ul>
 *   <li>the stash saves them ({@code hooks.curios}, Curios' own NBT, compressed and base64) and
 *       every {@code PlayerReset} empties them, so kit duels, spectating and the editors are
 *       played without them;</li>
 *   <li>current-inventory duels copy them with the inventories, before stashing: both fighters
 *       get the challenger's in {@code current-inv-same}, each their own in
 *       {@code current-inv-different}, given again every round;</li>
 *   <li>the stash puts the real ones back on restore. A stash saved without Curios data
 *       leaves whatever is equipped alone;</li>
 *   <li>curios never drop from the death of a stashed player (Curios' {@code CurioDropsEvent}
 *       is cancelled), so copies cannot be looted. Curios has already taken them off the player
 *       by then, so only a stashed player, whose real curios are safe, is covered.</li>
 * </ul>
 *
 * <p>Curios' {@code saveInventory(clear)} and {@code loadInventory} move every slot and
 * cosmetic slot as NBT, but {@code loadInventory} silently skips saved items past a slot type's
 * current size. Slots granted by another curio disappear while that curio is off, so the slot
 * counts are saved too ({@code hooks.curios-slots}); before loading, a short-lived slot
 * modifier ({@code openduels:restore}) widens every slot type back to its saved count. Once the
 * curios have had a few ticks to grant their own slots again it is removed; anything left past
 * the real size is then dropped by Curios at the player's feet, never deleted.
 */
final class CuriosHook implements DuelHook {
    private static final String API = "top.theillusivec4.curios.api.CuriosApi";
    private static final String HANDLER = "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler";
    private static final String DROPS_EVENT = "top.theillusivec4.curios.api.event.CurioDropsEvent";
    private static final String KEY = "hooks.curios";
    private static final String SLOTS_KEY = "hooks.curios-slots";
    private static final String TAG = "Curios";
    /** Ticks for re-equipped curios to grant their slots before the restore modifier goes. */
    private static final long WIDEN_TICKS = 10L;

    private final OpenDuels plugin;
    private final NeoForgeBus bus;
    private final Method getInventory;
    private final Method saveInventory;
    private final Method loadInventory;
    private final Method handleInvalid;
    private final Method dropsEntity;
    private final Method dropsCancel;
    private final Class<?> compoundTag;
    private final Method put;
    private final Method get;
    private final Method writeCompressed;
    private final Method readCompressed;
    private final Object unlimited;
    private final Method getCurios;
    private final Method getSlots;
    private final Method addModifier;
    private final Method removeModifier;
    private final Method update;
    private final Constructor<?> newModifier;
    private final Object addValue;
    private final Object widenId;
    private Method getHandle;

    /** A {@link #capture}d copy: Curios' NBT and each slot type's size. */
    private static final class Loadout {
        final Object curios;
        final Map<String, Integer> slots;

        Loadout(Object curios, Map<String, Integer> slots) {
            this.curios = curios;
            this.slots = slots;
        }
    }

    /**
     * @throws ClassNotFoundException when the server is not NeoForge-based or Curios is not
     *     installed; the hook then simply does not exist
     */
    CuriosHook(OpenDuels plugin) throws ReflectiveOperationException {
        this.plugin = plugin;
        Class<?> api = NeoForgeBus.find(API);
        this.bus = new NeoForgeBus(plugin, "Curios");
        Method inventory = null;
        for (Method method : api.getMethods()) {
            if (method.getName().equals("getCuriosInventoryOrNull") && method.getParameterCount() == 1) {
                inventory = method;
            }
        }
        if (inventory == null) {
            throw new NoSuchMethodException(API + ".getCuriosInventoryOrNull");
        }
        this.getInventory = inventory;
        Class<?> handler = NeoForgeBus.find(HANDLER);
        Class<?> listTag = NeoForgeBus.find("net.minecraft.nbt.ListTag");
        Class<?> tag = NeoForgeBus.find("net.minecraft.nbt.Tag");
        Class<?> nbtIo = NeoForgeBus.find("net.minecraft.nbt.NbtIo");
        Class<?> accounter = NeoForgeBus.find("net.minecraft.nbt.NbtAccounter");
        this.saveInventory = handler.getMethod("saveInventory", boolean.class);
        this.loadInventory = handler.getMethod("loadInventory", listTag);
        this.handleInvalid = handler.getMethod("handleInvalidStacks");
        this.compoundTag = NeoForgeBus.find("net.minecraft.nbt.CompoundTag");
        this.put = compoundTag.getMethod("put", String.class, tag);
        this.get = compoundTag.getMethod("get", String.class);
        this.writeCompressed = nbtIo.getMethod("writeCompressed", compoundTag, OutputStream.class);
        this.readCompressed = nbtIo.getMethod("readCompressed", InputStream.class, accounter);
        this.unlimited = accounter.getMethod("unlimitedHeap").invoke(null);
        Class<?> stacks = NeoForgeBus.find("top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler");
        Class<?> modifier = NeoForgeBus.find("net.minecraft.world.entity.ai.attributes.AttributeModifier");
        Class<?> operation = NeoForgeBus.find("net.minecraft.world.entity.ai.attributes.AttributeModifier$Operation");
        Class<?> identifier = NeoForgeBus.find("net.minecraft.resources.Identifier");
        this.getCurios = handler.getMethod("getCurios");
        this.getSlots = stacks.getMethod("getSlots");
        this.addModifier = stacks.getMethod("addTransientModifier", modifier);
        this.removeModifier = stacks.getMethod("removeModifier", identifier);
        this.update = stacks.getMethod("update");
        this.newModifier = modifier.getConstructor(identifier, double.class, operation);
        this.addValue = operation.getField("ADD_VALUE").get(null);
        this.widenId = identifier.getMethod("fromNamespaceAndPath", String.class, String.class)
                .invoke(null, "openduels", "restore");
        Class<?> drops = NeoForgeBus.find(DROPS_EVENT);
        this.dropsEntity = drops.getMethod("getEntity");
        this.dropsCancel = drops.getMethod("setCanceled", boolean.class);
        bus.listen(drops, "HIGHEST", false, this::onDrops);
    }

    @Override
    public String name() {
        return "Curios";
    }

    private void onDrops(Object event) {
        Player player = bus.player(NeoForgeBus.invoke(dropsEntity, event));
        if (player != null && plugin.getStashes().has(player)) {
            NeoForgeBus.invoke(dropsCancel, event, true);
        }
    }

    /** The player's Curios inventory, or null when they have none. */
    private Object handler(Player player) {
        if (getHandle == null) {
            try {
                getHandle = player.getClass().getMethod("getHandle");
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Players have no getHandle()", exception);
            }
        }
        return NeoForgeBus.invoke(getInventory, null, NeoForgeBus.invoke(getHandle, player));
    }

    /** Empties every slot and returns what was in them. */
    private Object takeAll(Object handler) {
        return NeoForgeBus.invoke(saveInventory, handler, true);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> stacksHandlers(Object handler) {
        return (Map<String, Object>) NeoForgeBus.invoke(getCurios, handler);
    }

    private Map<String, Integer> slotCounts(Object handler) {
        Map<String, Integer> slots = new HashMap<>();
        for (Map.Entry<String, Object> entry : stacksHandlers(handler).entrySet()) {
            slots.put(entry.getKey(), (Integer) NeoForgeBus.invoke(getSlots, entry.getValue()));
        }
        return slots;
    }

    /**
     * Replaces whatever is equipped with {@code curios}, a list from {@code saveInventory},
     * with every slot type at least as large as {@code slots} says it was.
     */
    private void put(Player player, Object curios, Map<String, Integer> slots) {
        Object handler = handler(player);
        if (handler == null) {
            return;
        }
        // loadInventory hands an occupied slot's item back to the player instead of replacing it.
        takeAll(handler);
        List<String> widened = new ArrayList<>();
        Map<String, Object> handlers = stacksHandlers(handler);
        for (Map.Entry<String, Integer> saved : slots.entrySet()) {
            Object stacks = handlers.get(saved.getKey());
            if (stacks == null) {
                continue;
            }
            int missing = saved.getValue() - (Integer) NeoForgeBus.invoke(getSlots, stacks);
            if (missing > 0) {
                try {
                    NeoForgeBus.invoke(addModifier, stacks, newModifier.newInstance(widenId, (double) missing, addValue));
                } catch (ReflectiveOperationException exception) {
                    throw new IllegalStateException("Could not widen curio slots", exception);
                }
                NeoForgeBus.invoke(update, stacks);
                widened.add(saved.getKey());
            }
        }
        NeoForgeBus.invoke(loadInventory, handler, curios);
        NeoForgeBus.invoke(handleInvalid, handler);
        if (!widened.isEmpty()) {
            Tasks.later(() -> narrow(player, widened), WIDEN_TICKS);
        }
    }

    /** Takes the restore modifier off again; Curios drops anything left past the real size. */
    private void narrow(Player player, List<String> widened) {
        if (!player.isOnline()) {
            // Transient slot modifiers are not saved with the player, so it is already gone.
            return;
        }
        try {
            Object handler = handler(player);
            if (handler == null) {
                return;
            }
            Map<String, Object> handlers = stacksHandlers(handler);
            for (String id : widened) {
                Object stacks = handlers.get(id);
                if (stacks != null) {
                    NeoForgeBus.invoke(removeModifier, stacks, widenId);
                    NeoForgeBus.invoke(update, stacks);
                }
            }
        } catch (RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not resize " + player.getName() + "'s curio slots.", exception);
        }
    }

    @Override
    public void save(Player player, YamlConfiguration stash) {
        Object handler = handler(player);
        if (handler != null) {
            stash.set(KEY, encode(NeoForgeBus.invoke(saveInventory, handler, false)));
            for (Map.Entry<String, Integer> slots : slotCounts(handler).entrySet()) {
                // Slot ids are plain names; a dot would split the YAML path.
                if (slots.getKey().indexOf('.') < 0) {
                    stash.set(SLOTS_KEY + "." + slots.getKey(), slots.getValue());
                }
            }
        }
    }

    @Override
    public void reset(Player player) {
        Object handler = handler(player);
        if (handler != null) {
            takeAll(handler);
        }
    }

    @Override
    public void load(Player player, YamlConfiguration stash) {
        if (!stash.isString(KEY)) {
            return;
        }
        Map<String, Integer> slots = new HashMap<>();
        ConfigurationSection section = stash.getConfigurationSection(SLOTS_KEY);
        if (section != null) {
            for (String id : section.getKeys(false)) {
                slots.put(id, section.getInt(id));
            }
        }
        put(player, decode(stash.getString(KEY)), slots);
    }

    @Override
    public Object capture(Player player) {
        Object handler = handler(player);
        return handler == null ? null : new Loadout(NeoForgeBus.invoke(saveInventory, handler, false), slotCounts(handler));
    }

    @Override
    public void equip(Player player, Object captured) {
        if (captured instanceof Loadout) {
            put(player, ((Loadout) captured).curios, ((Loadout) captured).slots);
        }
    }

    private String encode(Object curios) {
        try {
            Object root = compoundTag.getConstructor().newInstance();
            put.invoke(root, TAG, curios);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeCompressed.invoke(null, root, out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not save curios", exception);
        }
    }

    private Object decode(String data) {
        try {
            Object root = readCompressed.invoke(null, new ByteArrayInputStream(Base64.getDecoder().decode(data)), unlimited);
            return get.invoke(root, TAG);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not read saved curios", exception);
        }
    }

    @Override
    public void suppress(Player player) {
        // Curios are emptied by every reset; nothing else is switched off for the match.
    }

    @Override
    public void release(Player player) {
    }

    @Override
    public void shutdown() {
        bus.shutdown();
    }
}
