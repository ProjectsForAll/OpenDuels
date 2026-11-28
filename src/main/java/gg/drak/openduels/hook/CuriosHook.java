package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.Base64;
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
 *   <li>curios never drop from a duel death (Curios' {@code CurioDropsEvent} is cancelled), so
 *       copies cannot be looted; Curios has already taken them off the player by then.</li>
 * </ul>
 *
 * <p>Curios' {@code saveInventory(clear)} and {@code loadInventory} move every slot and
 * cosmetic slot as NBT. A saved item whose slot no longer exists (one granted by another curio)
 * is handed to the player's inventory by {@code handleInvalidStacks} rather than lost.
 */
final class CuriosHook implements DuelHook {
    private static final String API = "top.theillusivec4.curios.api.CuriosApi";
    private static final String HANDLER = "top.theillusivec4.curios.api.type.capability.ICuriosItemHandler";
    private static final String DROPS_EVENT = "top.theillusivec4.curios.api.event.CurioDropsEvent";
    private static final String KEY = "hooks.curios";
    private static final String TAG = "Curios";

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
    private Method getHandle;

    /**
     * @throws ClassNotFoundException when the server is not NeoForge-based or Curios is not
     *     installed; the hook then simply does not exist
     */
    CuriosHook(OpenDuels plugin) throws ReflectiveOperationException {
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
        if (player != null && bus.inDuels(player)) {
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

    /** Replaces whatever is equipped with {@code curios}, a list from {@code saveInventory}. */
    private void put(Player player, Object curios) {
        Object handler = handler(player);
        if (handler == null) {
            return;
        }
        // loadInventory hands an occupied slot's item back to the player instead of replacing it.
        takeAll(handler);
        NeoForgeBus.invoke(loadInventory, handler, curios);
        NeoForgeBus.invoke(handleInvalid, handler);
    }

    @Override
    public void save(Player player, YamlConfiguration stash) {
        Object handler = handler(player);
        if (handler != null) {
            stash.set(KEY, encode(NeoForgeBus.invoke(saveInventory, handler, false)));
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
        if (stash.isString(KEY)) {
            put(player, decode(stash.getString(KEY)));
        }
    }

    @Override
    public Object capture(Player player) {
        Object handler = handler(player);
        return handler == null ? null : NeoForgeBus.invoke(saveInventory, handler, false);
    }

    @Override
    public void equip(Player player, Object captured) {
        if (captured != null) {
            put(player, captured);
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
