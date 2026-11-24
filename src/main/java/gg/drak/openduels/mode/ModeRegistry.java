package gg.drak.openduels.mode;

import gg.drak.openduels.config.ModesConfig;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
            def("cart", "<aqua>Cart</aqua>", Material.TNT_MINECART, "vanilla", MatchType.STANDARD, r -> {
                r.setBreakBlocks(true);
                r.setPlaceBlocks(true);
                r.setDropItems(true);
            }),
            def("netherite-smp", "<aqua>Netherite SMP</aqua>", Material.CHORUS_FRUIT, "flat", MatchType.STANDARD, r -> {
            }),
            def("netherite-potion", "<dark_purple>NethPot</dark_purple>", Material.NETHERITE_HELMET, "flat", MatchType.STANDARD,
                    r -> r.setStartEffects(effects(POTS))),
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
            }));

    private final ModesConfig config;
    private final Map<String, Mode> modes = new LinkedHashMap<>();


    public ModeRegistry(ModesConfig config) {
        this.config = config;
        reload();
    }

    public void reload() {
        modes.clear();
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
        rules.setHunger(config.value(id, "rules.hunger", defaults.isHunger()));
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
                config.value(id, "ranked", true),
                rules,
                null);
    }

    public Collection<Mode> all() {
        return Collections.unmodifiableCollection(modes.values());
    }

    public Mode get(String id) {
        return id == null ? null : modes.get(id.toLowerCase(Locale.ROOT));
    }

    public List<String> ids() {
        return new ArrayList<>(modes.keySet());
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
        return new Definition(id, name, icon, mapType, type, rules);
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
    }
}
