package gg.drak.openduels.mode;

import gg.drak.openduels.config.ModesConfig;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.potion.PotionEffect;

/**
 * Every preset mode, in menu order. The built-in definitions mirror PeakPVP Practice's
 * modes and their match settings; {@code modes.yml} can override any value or disable a mode.
 */
public final class ModeRegistry {
    private static final List<String> POTS = List.of("strength:1:9600", "speed:1:9600");

    private static final List<Definition> DEFINITIONS = List.of(
            def("netherite-potion", "<dark_purple>NethPot</dark_purple>", Material.NETHERITE_HELMET, "flat", MatchType.STANDARD,
                    r -> r.setStartEffects(effects(POTS))),
            def("netherite-smp", "<aqua>Netherite SMP</aqua>", Material.CHORUS_FRUIT, "flat", MatchType.STANDARD, r -> {
            }),
            def("cart", "<aqua>Cart</aqua>", Material.TNT_MINECART, "vanilla", MatchType.STANDARD, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setDropItems(true);
            }),
            def("sword", "<aqua>Sword</aqua>", Material.DIAMOND_SWORD, "flat", MatchType.STANDARD, r -> {
                r.setNaturalRegen(false);
                r.setStartingSaturation(15);
                r.setHunger(true);
            }),
            def("mace", "<red>Mace</red>", Material.MACE, "flat", MatchType.STANDARD, r -> {
                r.setHunger(true);
                r.setStartEffects(effects(POTS));
            }),
            def("spear-elytra", "<aqua>Spear Elytra</aqua>", Material.NETHERITE_SPEAR, "flat", MatchType.STANDARD, r -> {
                r.setHunger(true);
                r.setDropItems(true);
                r.setStartEffects(effects(POTS));
            }),
            def("spear-mace", "<gold>Spear Mace</gold>", Material.NETHERITE_SPEAR, "flat", MatchType.STANDARD, r -> {
                r.setHunger(true);
                r.setDropItems(true);
                r.setStartEffects(effects(POTS));
            }),
            def("vanilla", "<light_purple>Vanilla</light_purple>", Material.END_CRYSTAL, "vanilla", MatchType.STANDARD, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setDropItems(true);
                r.setCountdownSeconds(5);
                r.setStartingSaturation(10);
            }),
            def("uhc", "<yellow>UHC</yellow>", Material.GOLDEN_APPLE, "terrain", MatchType.STANDARD, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setDropItems(true);
            }),
            def("axe", "<aqua>Axe</aqua>", Material.DIAMOND_AXE, "terrain", MatchType.STANDARD, r -> {
                r.setStartingSaturation(15);
                r.setHunger(true);
            }),
            def("diamond-potion", "<aqua>Diamond Pot</aqua>", Material.SPLASH_POTION, "flat", MatchType.STANDARD,
                    r -> r.setStartEffects(effects(POTS))),
            def("bedfight", "<red>Bed Fight</red>", Material.RED_BED, "bedfight", MatchType.BED_FIGHT, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setFallDamage(false);
                r.setDropItems(true);
                r.setCountdownFreeze(true);
                r.setCountdownSeconds(5);
                r.setRespawnSeconds(3);
            }),
            def("bedrush", "<red>Bed Rush</red>", Material.RED_BED, "bedrush", MatchType.BED_RUSH, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setDropItems(true);
                r.setCountdownSeconds(5);
                r.setRespawnSeconds(3);
            }),
            def("boxing", "<aqua>Boxing</aqua>", Material.DIAMOND_CHESTPLATE, "flat", MatchType.BOXING, r -> {
                r.setFallDamage(false);
                r.setNaturalRegen(false);
                r.setHitsToWin(50);
            }),
            def("bridge", "<aqua>Bridge</aqua>", Material.BLUE_TERRACOTTA, "bridge", MatchType.BRIDGE, r -> {
                r.setRounds(9);
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setNaturalRegen(false);
                r.setFallDamage(false);
                r.setDropItems(true);
                r.setCountdownFreeze(true);
                r.setCountdownSeconds(5);
                r.setRespawnSeconds(0);
            }),
            def("spleef", "<white>Spleef</white>", Material.SNOW_BLOCK, "spleef", MatchType.SPLEEF, r -> {
                r.setFallDamage(false);
                r.setBreakBlocks(true);
                r.setNaturalRegen(false);
                r.setStartingSaturation(20);
                r.setCountdownFreeze(true);
            }),
            def("sumo", "<aqua>Sumo</aqua>", Material.LEAD, "sumo", MatchType.SUMO, r -> {
                r.setFallDamage(false);
                r.setNaturalRegen(false);
                r.setCountdownFreeze(true);
            }),
            inventory("current-inv-same", "<gold>Current Inventory (Same)</gold>", Material.CHEST, Mode.Source.SENDER),
            inventory("current-inv-different", "<yellow>Current Inventory (Different)</yellow>", Material.ENDER_CHEST, Mode.Source.OWN));

    /**
     * Other names a mode answers to in commands: the survival kit names, and the
     * underscore spellings of the inventory modes.
     */
    private static final Map<String, String> ALIASES = Map.of(
            "neth_pot", "netherite-potion",
            "nethpot", "netherite-potion",
            "smp", "netherite-smp",
            "kart", "cart",
            "current_inv_same", "current-inv-same",
            "current_inv_different", "current-inv-different");

    private final ModesConfig config;
    private final Map<String, Mode> modes = new LinkedHashMap<>();
    /** Whether players may build custom kits and duel with them ({@code modes.custom.enabled}). */
    private boolean customKitsEnabled = true;

    public ModeRegistry(ModesConfig config) {
        this.config = config;
        reload();
    }

    public void reload() {
        modes.clear();
        customKitsEnabled = config.value(Mode.CUSTOM_ID, "enabled", true);
        for (Definition definition : DEFINITIONS) {
            Mode mode = read(definition);
            if (mode != null) {
                modes.put(mode.getId(), mode);
            }
        }
    }

    private Mode read(Definition definition) {
        String id = definition.id();
        if (!config.value(id, "enabled", true)) {
            return null;
        }
        Rules defaults = new Rules();
        definition.rules().accept(defaults);
        Rules rules = new Rules();
        rules.setRounds(config.value(id, "rules.rounds", defaults.getRounds()));
        rules.setFallDamage(config.value(id, "rules.fall-damage", defaults.isFallDamage()));
        rules.setNaturalRegen(config.value(id, "rules.natural-regen", defaults.isNaturalRegen()));
        rules.setBreakBlocks(config.value(id, "rules.break-blocks", defaults.isBreakBlocks()));
        rules.setPlaceBlocks(config.value(id, "rules.place-blocks", defaults.isPlaceBlocks()));
        rules.setDropItems(config.value(id, "rules.drop-items", defaults.isDropItems()));
        if (definition.source() != Mode.Source.KIT) {
            // Copied inventories never leave the players, whatever modes.yml says.
            rules.setBreakBlocks(false);
            rules.setPlaceBlocks(false);
            rules.setDropItems(false);
        }
        rules.setHunger(config.value(id, "rules.hunger", defaults.isHunger()));
        rules.setSaturationLoss(config.value(id, "rules.saturation-loss", defaults.isSaturationLoss()));
        rules.setStartingSaturation(config.value(id, "rules.starting-saturation", defaults.getStartingSaturation()));
        rules.setHitDelay(config.value(id, "rules.hit-delay", defaults.getHitDelay()));
        rules.setCountdownSeconds(config.value(id, "rules.countdown-seconds", defaults.getCountdownSeconds()));
        rules.setCountdownFreeze(config.value(id, "rules.countdown-freeze", defaults.isCountdownFreeze()));
        rules.setMaxHealth(config.value(id, "rules.max-health", defaults.getMaxHealth()));
        rules.setTimeLimitSeconds(config.value(id, "rules.time-limit-seconds", defaults.getTimeLimitSeconds()));
        rules.setRespawnSeconds(config.value(id, "rules.respawn-seconds", defaults.getRespawnSeconds()));
        if (definition.type() == MatchType.BOXING) {
            rules.setHitsToWin(config.value(id, "rules.hits-to-win", defaults.getHitsToWin()));
        }
        List<String> effectText = new ArrayList<>();
        for (PotionEffect effect : defaults.getStartEffects()) {
            effectText.add(Rules.writeEffect(effect));
        }
        rules.setStartEffects(effects(config.value(id, "rules.start-effects", effectText)));

        Material icon = Material.matchMaterial(config.value(id, "icon", definition.icon().name()));
        return new Mode(id,
                config.value(id, "display-name", definition.name()),
                icon == null || !icon.isItem() ? definition.icon() : icon,
                config.value(id, "map-type", definition.mapType()).toLowerCase(Locale.ROOT),
                definition.type(),
                config.value(id, "ranked", definition.source() == Mode.Source.KIT),
                rules,
                null,
                definition.source());
    }

    public boolean customKitsEnabled() {
        return customKitsEnabled;
    }

    /**
     * Whether duels with {@code mode} may start: custom kits while they are enabled, preset and
     * inventory modes while their id is still enabled. Requests and queue entries hold the
     * {@code Mode} they were made with, so this catches kits disabled since.
     */
    public boolean available(Mode mode) {
        if (mode == null) {
            return false;
        }
        return mode.isCustom() ? customKitsEnabled : modes.containsKey(mode.getId());
    }

    /** Whether the built-in mode {@code id}, or custom kits for {@code custom}, is enabled. */
    public boolean isEnabled(String id) {
        return id.equals(Mode.CUSTOM_ID) ? customKitsEnabled : modes.containsKey(id);
    }

    /**
     * Writes {@code modes.<id>.enabled} to {@code modes.yml} and rebuilds the registry, so a
     * disabled kit drops out of every menu and command that lists modes.
     */
    public void setEnabled(String id, boolean enabled) {
        config.write("modes." + id + ".enabled", enabled);
        reload();
    }

    /**
     * The id a kit name stands for, enabled or not: a built-in mode id or alias, or
     * {@code custom}; null for anything else.
     */
    public static String kitId(String input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        String key = input.toLowerCase(Locale.ROOT);
        key = ALIASES.getOrDefault(key, key);
        if (key.equals(Mode.CUSTOM_ID)) {
            return key;
        }
        for (Definition definition : DEFINITIONS) {
            if (definition.id().equals(key)) {
                return key;
            }
        }
        return null;
    }

    public Collection<Mode> all() {
        return Collections.unmodifiableCollection(modes.values());
    }

    public Mode get(String id) {
        if (id == null) {
            return null;
        }
        String key = id.toLowerCase(Locale.ROOT);
        return modes.get(ALIASES.getOrDefault(key, key));
    }

    /** Modes with a preset kit, which can be queued for and arranged in the layout editor. */
    public List<Mode> presets() {
        List<Mode> out = new ArrayList<>();
        for (Mode mode : modes.values()) {
            if (mode.isPreset()) {
                out.add(mode);
            }
        }
        return out;
    }

    /** Ids of the preset modes, for tab completion of queue and editor commands. */
    public List<String> presetIds() {
        List<String> out = new ArrayList<>();
        for (Mode mode : presets()) {
            out.add(mode.getId());
        }
        return out;
    }

    public List<String> ids() {
        return new ArrayList<>(modes.keySet());
    }

    /**
     * Every value an arena's types may hold, which {@code Arena.hosts} matches against: each
     * enabled mode's map type (hosting every mode of that map type), {@code custom} (custom
     * kit duels), then each enabled mode id (hosting just that mode).
     */
    public List<String> arenaTypes() {
        Set<String> out = new LinkedHashSet<>();
        for (Mode mode : modes.values()) {
            out.add(mode.getMapType());
        }
        out.add(Mode.CUSTOM_ID);
        out.addAll(modes.keySet());
        return new ArrayList<>(out);
    }

    /**
     * The stored form of the arena type {@code input}: a map type or {@code custom} as typed,
     * a mode id or alias as the mode id, or null when no mode answers to it.
     */
    public String arenaType(String input) {
        if (input == null || input.isEmpty()) {
            return null;
        }
        String key = input.toLowerCase(Locale.ROOT);
        if (key.equals(Mode.CUSTOM_ID)) {
            return key;
        }
        for (Mode mode : modes.values()) {
            if (mode.getMapType().equals(key)) {
                return key;
            }
        }
        Mode mode = get(key);
        return mode == null ? null : mode.getId();
    }

    /** The enabled modes an arena typed {@code type} hosts; custom kit duels are not included. */
    public List<Mode> hostedBy(String type) {
        List<Mode> out = new ArrayList<>();
        if (type == null) {
            return out;
        }
        String key = type.toLowerCase(Locale.ROOT);
        Mode named = get(key);
        for (Mode mode : modes.values()) {
            if (mode.getMapType().equals(key) || mode == named) {
                out.add(mode);
            }
        }
        return out;
    }

    /** Every built-in mode id, enabled or not. */
    public static List<String> definedIds() {
        List<String> ids = new ArrayList<>();
        for (Definition definition : DEFINITIONS) {
            ids.add(definition.id());
        }
        return ids;
    }

    private static List<PotionEffect> effects(List<String> lines) {
        List<PotionEffect> out = new ArrayList<>();
        for (String line : lines) {
            PotionEffect effect = Rules.parseEffect(line);
            if (effect != null) {
                out.add(effect);
            }
        }
        return out;
    }

    private static Definition def(String id, String name, Material icon, String mapType, MatchType type, Consumer<Rules> rules) {
        return new Definition(id, name, icon, mapType, type, rules, Mode.Source.KIT);
    }

    /**
     * A duel with copies of the players' inventories. Nothing can be dropped, placed or
     * broken, so no copied item can be left in the arena; the copies are thrown away when the
     * players get their own inventories back.
     */
    private static Definition inventory(String id, String name, Material icon, Mode.Source source) {
        return new Definition(id, name, icon, "flat", MatchType.STANDARD, r -> {
            r.setHunger(true);
            r.setBreakBlocks(false);
            r.setPlaceBlocks(false);
            r.setDropItems(false);
        }, source);
    }

    @lombok.Value
    @lombok.experimental.Accessors(fluent = true)
    private static final class Definition {
        private final String id;
        private final String name;
        private final Material icon;
        private final String mapType;
        private final MatchType type;
        private final Consumer<Rules> rules;
        private final Mode.Source source;
    }
}
