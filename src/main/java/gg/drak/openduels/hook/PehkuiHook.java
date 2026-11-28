package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Pehkui (Virtuoel) scales entities through its own scale types ({@code pehkui:base},
 * {@code pehkui:height}, {@code pehkui:reach}, ...) on modded hybrid servers, on top of the
 * vanilla {@code minecraft:scale} attribute. Like that attribute, it is survival state:
 * <ul>
 *   <li>the stash saves every scale type the player has away from its default
 *       ({@code hooks.pehkui}: the type's id, base and target scale, and tick delay);</li>
 *   <li>every {@code PlayerReset} puts every scale type back to its default, so fighters,
 *       spectators and editors are all at Pehkui's normal size;</li>
 *   <li>the stash puts the saved scales back on restore. A stash saved without Pehkui data
 *       leaves the player's scales alone.</li>
 * </ul>
 *
 * <p>Only base and target scale are set, never {@code resetScale()}: that also drops scale
 * modifiers other mods add to the player, which nothing here could put back. Pehkui's API
 * classes keep their names on every loader, but the Minecraft types in its signatures are
 * remapped, so methods are found by name and primitive parameters, and entities are reached
 * through CraftBukkit's {@code getHandle()}.
 */
final class PehkuiHook implements DuelHook {
    private static final String REGISTRIES = "virtuoel.pehkui.api.ScaleRegistries";
    private static final String TYPE = "virtuoel.pehkui.api.ScaleType";
    private static final String DATA = "virtuoel.pehkui.api.ScaleData";
    private static final String KEY = "hooks.pehkui";
    /** Scales this close to the default count as default; Pehkui stores floats. */
    private static final double EPSILON = 1.0E-4;

    private final OpenDuels plugin;
    private final Map<?, ?> types;
    private final Method getScaleData;
    private final Method getDefaultBaseScale;
    private final Method getDefaultTickDelay;
    private final Method getBaseScale;
    private final Method setBaseScale;
    private final Method getTargetScale;
    private final Method setTargetScale;
    private final Method getTickDelay;
    private final Method setTickDelay;
    private Method getHandle;

    /** @throws ClassNotFoundException when Pehkui is not installed; the hook then does not exist */
    PehkuiHook(OpenDuels plugin) throws ReflectiveOperationException {
        this.plugin = plugin;
        Class<?> registries = NeoForgeBus.find(REGISTRIES);
        Class<?> type = NeoForgeBus.find(TYPE);
        Class<?> data = NeoForgeBus.find(DATA);
        Object scaleTypes = registries.getField("SCALE_TYPES").get(null);
        if (!(scaleTypes instanceof Map)) {
            throw new NoSuchFieldException(REGISTRIES + ".SCALE_TYPES is not a map");
        }
        this.types = (Map<?, ?>) scaleTypes;
        this.getScaleData = single(type, "getScaleData");
        this.getDefaultBaseScale = type.getMethod("getDefaultBaseScale");
        this.getDefaultTickDelay = type.getMethod("getDefaultTickDelay");
        this.getBaseScale = data.getMethod("getBaseScale");
        this.setBaseScale = data.getMethod("setBaseScale", float.class);
        this.getTargetScale = data.getMethod("getTargetScale");
        this.setTargetScale = data.getMethod("setTargetScale", float.class);
        this.getTickDelay = data.getMethod("getScaleTickDelay");
        this.setTickDelay = data.getMethod("setScaleTickDelay", int.class);
    }

    /** The public one-argument method {@code name}, whose parameter is a remapped Minecraft type. */
    private static Method single(Class<?> owner, String name) throws NoSuchMethodException {
        for (Method method : owner.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == 1) {
                return method;
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }

    @Override
    public String name() {
        return "Pehkui";
    }

    private Object entity(Player player) {
        if (getHandle == null) {
            try {
                getHandle = player.getClass().getMethod("getHandle");
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Players have no getHandle()", exception);
            }
        }
        return NeoForgeBus.invoke(getHandle, player);
    }

    /** Every registered scale type by id, copied so the registry's lock is held only briefly. */
    private Map<String, Object> types() {
        Map<String, Object> out = new LinkedHashMap<>();
        synchronized (types) {
            for (Map.Entry<?, ?> entry : types.entrySet()) {
                out.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        // Pehkui's placeholder for unknown ids; it is never applied to an entity.
        out.remove("pehkui:invalid");
        return out;
    }

    private static float number(Object value) {
        return ((Number) value).floatValue();
    }

    private static boolean same(double a, double b) {
        return Math.abs(a - b) < EPSILON;
    }

    @Override
    public void save(Player player, YamlConfiguration stash) {
        Object entity = entity(player);
        List<Map<String, Object>> saved = new ArrayList<>();
        for (Map.Entry<String, Object> type : types().entrySet()) {
            Object data = NeoForgeBus.invoke(getScaleData, type.getValue(), entity);
            if (data == null) {
                continue;
            }
            float normal = number(NeoForgeBus.invoke(getDefaultBaseScale, type.getValue()));
            float base = number(NeoForgeBus.invoke(getBaseScale, data));
            float target = number(NeoForgeBus.invoke(getTargetScale, data));
            if (same(base, normal) && same(target, normal)) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("type", type.getKey());
            entry.put("base", (double) base);
            entry.put("target", (double) target);
            entry.put("delay", NeoForgeBus.invoke(getTickDelay, data));
            saved.add(entry);
        }
        // Written even when empty, so a restore knows to put every type back to its default.
        stash.set(KEY, saved);
    }

    @Override
    public void reset(Player player) {
        Object entity = entity(player);
        for (Object type : types().values()) {
            Object data = NeoForgeBus.invoke(getScaleData, type, entity);
            if (data == null) {
                continue;
            }
            float normal = number(NeoForgeBus.invoke(getDefaultBaseScale, type));
            if (same(number(NeoForgeBus.invoke(getBaseScale, data)), normal)
                    && same(number(NeoForgeBus.invoke(getTargetScale, data)), normal)) {
                continue;
            }
            NeoForgeBus.invoke(setTickDelay, data, NeoForgeBus.invoke(getDefaultTickDelay, type));
            NeoForgeBus.invoke(setBaseScale, data, normal);
            NeoForgeBus.invoke(setTargetScale, data, normal);
        }
    }

    /**
     * Never throws: a wrong scale loses nothing, while a failed load would keep the whole stash
     * (items included) pending and the player in the arena.
     */
    @Override
    public void load(Player player, YamlConfiguration stash) {
        if (!stash.isList(KEY)) {
            return;
        }
        try {
            apply(player, stash);
        } catch (RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not restore " + player.getName() + "'s Pehkui scales.", exception);
        }
    }

    private void apply(Player player, YamlConfiguration stash) {
        // The restore's reset leaves other mods' state alone, so the duel's scales go first.
        reset(player);
        Map<String, Object> registered = types();
        Object entity = entity(player);
        for (Map<?, ?> entry : stash.getMapList(KEY)) {
            Object type = registered.get(String.valueOf(entry.get("type")));
            if (type == null || !(entry.get("base") instanceof Number) || !(entry.get("target") instanceof Number)) {
                continue;
            }
            Object data = NeoForgeBus.invoke(getScaleData, type, entity);
            if (data == null) {
                continue;
            }
            Object delay = entry.get("delay");
            if (delay instanceof Number) {
                NeoForgeBus.invoke(setTickDelay, data, ((Number) delay).intValue());
            }
            NeoForgeBus.invoke(setBaseScale, data, number(entry.get("base")));
            NeoForgeBus.invoke(setTargetScale, data, number(entry.get("target")));
        }
    }

    @Override
    public void suppress(Player player) {
        // Scales are put back to default by every reset; nothing else is switched off for the match.
    }

    @Override
    public void release(Player player) {
    }
}
