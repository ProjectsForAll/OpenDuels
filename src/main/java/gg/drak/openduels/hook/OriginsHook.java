package gg.drak.openduels.hook;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.match.Match;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Neo Origins (CyberDay1, the NeoForge port of Origins) gives players an origin per layer, and
 * each origin grants powers: attribute changes, flight, immunities, active abilities. They are
 * survival state, like the inventory:
 * <ul>
 *   <li>the stash saves the player's origin on every layer ({@code hooks.origins});</li>
 *   <li>every {@code PlayerReset} empties every layer through {@code NeoOriginsAPI.clearOrigin},
 *       which revokes that layer's powers, so kit duels, spectating and the editors are played
 *       without them;</li>
 *   <li>fighters in a current-inventory duel ({@code current-inv-same} and
 *       {@code current-inv-different}) are skipped by that reset and keep their own origins
 *       and powers all match, as they keep their own gear;</li>
 *   <li>the stash sets the saved origins back on restore. A stash saved without Origins data
 *       leaves the player's origins alone.</li>
 * </ul>
 *
 * <p>Clearing a layer keeps the player's "has picked" flag, so Neo Origins never opens its origin
 * picker for an emptied layer, and starting equipment, which it records as already given, is not
 * handed out again when the origin returns. Clearing does release a unique origin's claim; when
 * the API refuses to set it back because another player claimed it meanwhile (or a listener
 * cancelled the change), it is set through {@code OriginChangeService}'s admin mode, which ignores
 * both. Powers granted outside origins (commands, actions, global power sets) are not touched.
 */
final class OriginsHook implements DuelHook {
    private static final String API = "com.cyberday1.neoorigins.api.NeoOriginsAPI";
    private static final String CHANGE = "com.cyberday1.neoorigins.service.OriginChangeService";
    private static final String KEY = "hooks.origins";

    private final OpenDuels plugin;
    private final Method getOrigins;
    private final Method setOrigin;
    private final Method clearOrigin;
    private final Method parse;
    /** {@code OriginChangeService.set(player, layer, origin, Mode.ADMIN)}, or null if it moved. */
    private final Method adminSet;
    private final Object adminMode;
    private Method getHandle;

    /** @throws ClassNotFoundException when Neo Origins is not installed; the hook then does not exist */
    OriginsHook(OpenDuels plugin) throws ReflectiveOperationException {
        this.plugin = plugin;
        Class<?> api = NeoForgeBus.find(API);
        Class<?> player = NeoForgeBus.find("net.minecraft.server.level.ServerPlayer");
        Class<?> identifier = NeoForgeBus.find("net.minecraft.resources.Identifier");
        this.getOrigins = api.getMethod("getOrigins", player);
        this.setOrigin = api.getMethod("setOrigin", player, identifier, identifier);
        this.clearOrigin = api.getMethod("clearOrigin", player, identifier);
        this.parse = identifier.getMethod("parse", String.class);
        Method admin = null;
        Object mode = null;
        try {
            Class<?> change = NeoForgeBus.find(CHANGE);
            Class<?> modes = NeoForgeBus.find(CHANGE + "$Mode");
            admin = change.getMethod("set", player, identifier, identifier, modes);
            mode = modes.getField("ADMIN").get(null);
        } catch (ReflectiveOperationException exception) {
            plugin.logWarning("Neo Origins has no admin origin change; a unique origin claimed during a duel stays claimed.");
        }
        this.adminSet = admin;
        this.adminMode = mode;
    }

    @Override
    public String name() {
        return "Origins";
    }

    private Object handle(Player player) {
        if (getHandle == null) {
            try {
                getHandle = player.getClass().getMethod("getHandle");
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Players have no getHandle()", exception);
            }
        }
        return NeoForgeBus.invoke(getHandle, player);
    }

    /** Layer id to origin id, as strings. */
    private Map<String, String> origins(Object handle) {
        Map<String, String> out = new LinkedHashMap<>();
        Object origins = NeoForgeBus.invoke(getOrigins, null, handle);
        if (origins instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) origins).entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    out.put(entry.getKey().toString(), entry.getValue().toString());
                }
            }
        }
        return out;
    }

    private Object id(String value) {
        return NeoForgeBus.invoke(parse, null, value);
    }

    /** Fighting in a current-inventory duel, where players keep their origins. */
    private boolean keepsOrigins(Player player) {
        Match match = plugin.getMatches().fighting(player);
        return match != null && match.getMode().usesInventories();
    }

    @Override
    public void save(Player player, YamlConfiguration stash) {
        List<Map<String, Object>> saved = new ArrayList<>();
        for (Map.Entry<String, String> origin : origins(handle(player)).entrySet()) {
            Map<String, Object> entry = new HashMap<>();
            entry.put("layer", origin.getKey());
            entry.put("origin", origin.getValue());
            saved.add(entry);
        }
        // Written even when empty, so a restore knows the player had no origin anywhere.
        stash.set(KEY, saved);
    }

    @Override
    public void reset(Player player) {
        if (keepsOrigins(player)) {
            return;
        }
        Object handle = handle(player);
        for (String layer : origins(handle).keySet()) {
            NeoForgeBus.invoke(clearOrigin, null, handle, id(layer));
        }
    }

    /**
     * Never throws: a failed load would keep the whole stash (items included) pending and the
     * player in the arena, while a missing origin can be picked again.
     */
    @Override
    public void load(Player player, YamlConfiguration stash) {
        if (!stash.isList(KEY)) {
            return;
        }
        try {
            apply(player, stash);
        } catch (RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not restore " + player.getName() + "'s origins.", exception);
        }
    }

    private void apply(Player player, YamlConfiguration stash) {
        Map<String, String> saved = new LinkedHashMap<>();
        for (Map<?, ?> entry : stash.getMapList(KEY)) {
            Object layer = entry.get("layer");
            Object origin = entry.get("origin");
            if (layer != null && origin != null) {
                saved.put(layer.toString(), origin.toString());
            }
        }
        Object handle = handle(player);
        Map<String, String> current = origins(handle);
        for (String layer : current.keySet()) {
            if (!saved.containsKey(layer)) {
                NeoForgeBus.invoke(clearOrigin, null, handle, id(layer));
            }
        }
        for (Map.Entry<String, String> origin : saved.entrySet()) {
            if (origin.getValue().equals(current.get(origin.getKey()))) {
                continue;
            }
            Object layer = id(origin.getKey());
            Object target = id(origin.getValue());
            String result = String.valueOf(NeoForgeBus.invoke(setOrigin, null, handle, layer, target));
            if (("CLAIMED".equals(result) || "CANCELLED".equals(result)) && adminSet != null) {
                result = String.valueOf(NeoForgeBus.invoke(adminSet, null, handle, layer, target, adminMode));
            }
            if (!"SUCCESS".equals(result) && !"UNCHANGED".equals(result)) {
                plugin.logWarning("Could not give " + player.getName() + " back origin " + origin.getValue()
                        + " on layer " + origin.getKey() + " (" + result + ").");
            }
        }
    }

    @Override
    public void suppress(Player player) {
        // Origins are emptied by every reset; nothing else is switched off for the match.
    }

    @Override
    public void release(Player player) {
    }
}
