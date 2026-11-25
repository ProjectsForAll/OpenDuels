package gg.drak.openduels.mode;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.NamespacedKey;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * The per-match settings a mode (or custom kit) plays with. World gamerules are shared by
 * every arena in a world, so each of these is enforced through events per match instead.
 */
@Getter
@Setter
public final class Rules {
    /** Best of this many rounds: the first to win more than half takes the match. */
    private int rounds = 1;
    private boolean fallDamage = true;
    private boolean naturalRegen = true;
    private boolean breakBlocks = false;
    private boolean placeBlocks = false;
    /** Whether players can drop items, and whether a dead player's items drop. */
    private boolean dropItems = false;
    /**
     * Whether food and saturation drain during the match. Off, food never drops, except for
     * the hunger a spear's Lunge costs.
     */
    private boolean hunger = false;
    /**
     * Whether saturation drains during the match. Off, exhaustion is never gained, so neither
     * saturation nor food drops, and saturation-fuelled healing keeps going. A spear's Lunge
     * still costs its hunger.
     */
    private boolean saturationLoss = true;
    /** Food level given at the start of each round, or -1 for full. */
    private int startingSaturation = -1;
    /** Ticks between hits landing; vanilla is 10. */
    private int hitDelay = 10;
    private int countdownSeconds = 3;
    /** Whether players are held in place during the countdown. */
    private boolean countdownFreeze = false;
    private int maxHealth = 20;
    /** Seconds before a round is declared a draw; 0 for no limit. */
    private int timeLimitSeconds = 900;
    /** Seconds a player waits before respawning in respawning modes. */
    private int respawnSeconds = 3;
    /** Boxing only: hits needed to win. */
    private int hitsToWin = 50;
    /** Potion effects given to every player when each round starts. */
    private List<PotionEffect> startEffects = new ArrayList<>();
    /** Whether players can craft. */
    private boolean crafting = true;
    /** Whether tools, weapons and armour lose durability. */
    private boolean durability = true;
    /** Whether broken blocks drop as items. */
    private boolean blockDrops = true;
    /** Whether every placed block is given back, as if the stack were endless. */
    private boolean unlimitedBlocks = false;
    /** Seconds before an ender pearl can be thrown again, or -1 for the vanilla cooldown. */
    private int enderPearlCooldown = -1;
    /** Seconds before a golden apple can be eaten again; 0 for none. */
    private int goldenAppleCooldown = 0;
    /** Extra damage players deal to each other, in percent. */
    private int damageIncrease = 0;

    public Rules() {
    }

    public Rules(Rules other) {
        rounds = other.rounds;
        fallDamage = other.fallDamage;
        naturalRegen = other.naturalRegen;
        breakBlocks = other.breakBlocks;
        placeBlocks = other.placeBlocks;
        dropItems = other.dropItems;
        hunger = other.hunger;
        saturationLoss = other.saturationLoss;
        startingSaturation = other.startingSaturation;
        hitDelay = other.hitDelay;
        countdownSeconds = other.countdownSeconds;
        countdownFreeze = other.countdownFreeze;
        maxHealth = other.maxHealth;
        timeLimitSeconds = other.timeLimitSeconds;
        respawnSeconds = other.respawnSeconds;
        hitsToWin = other.hitsToWin;
        startEffects = new ArrayList<>(other.startEffects);
        crafting = other.crafting;
        durability = other.durability;
        blockDrops = other.blockDrops;
        unlimitedBlocks = other.unlimitedBlocks;
        enderPearlCooldown = other.enderPearlCooldown;
        goldenAppleCooldown = other.goldenAppleCooldown;
        damageIncrease = other.damageIncrease;
    }

    /** Round wins needed to take the match. */
    public int winsNeeded() {
        return Math.max(1, rounds / 2 + 1);
    }

    /** {@code strength:1:9600} for Strength II for 9600 ticks. */
    public static PotionEffect parseEffect(String text) {
        String[] parts = text.trim().toLowerCase(Locale.ROOT).split(":");
        if (parts.length < 1 || parts[0].isBlank()) {
            return null;
        }
        PotionEffectType type = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)
                .get(NamespacedKey.minecraft(parts[0]));
        if (type == null) {
            return null;
        }
        try {
            int amplifier = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int duration = parts.length > 2 ? Integer.parseInt(parts[2]) : 9600;
            return new PotionEffect(type, duration, amplifier, false, true);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public static String writeEffect(PotionEffect effect) {
        return effect.getType().getKey().getKey() + ":" + effect.getAmplifier() + ":" + effect.getDuration();
    }

    /** The settings as {@code key=value} pairs, the stored form for custom kits. */
    public Map<String, String> toMap() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("rounds", String.valueOf(rounds));
        out.put("fall-damage", String.valueOf(fallDamage));
        out.put("natural-regen", String.valueOf(naturalRegen));
        out.put("break-blocks", String.valueOf(breakBlocks));
        out.put("place-blocks", String.valueOf(placeBlocks));
        out.put("drop-items", String.valueOf(dropItems));
        out.put("hunger", String.valueOf(hunger));
        out.put("saturation-loss", String.valueOf(saturationLoss));
        out.put("starting-saturation", String.valueOf(startingSaturation));
        out.put("hit-delay", String.valueOf(hitDelay));
        out.put("countdown-seconds", String.valueOf(countdownSeconds));
        out.put("countdown-freeze", String.valueOf(countdownFreeze));
        out.put("max-health", String.valueOf(maxHealth));
        out.put("time-limit-seconds", String.valueOf(timeLimitSeconds));
        out.put("crafting", String.valueOf(crafting));
        out.put("durability", String.valueOf(durability));
        out.put("block-drops", String.valueOf(blockDrops));
        out.put("unlimited-blocks", String.valueOf(unlimitedBlocks));
        out.put("ender-pearl-cooldown", String.valueOf(enderPearlCooldown));
        out.put("golden-apple-cooldown", String.valueOf(goldenAppleCooldown));
        out.put("damage-increase", String.valueOf(damageIncrease));
        return out;
    }

    /** Whether both play the same match: every setting and every start effect match. */
    public boolean sameAs(Rules other) {
        if (other == null || !toMap().equals(other.toMap())
                || respawnSeconds != other.respawnSeconds || hitsToWin != other.hitsToWin) {
            return false;
        }
        return sameEffects(other);
    }

    /** Whether both give the same potion effects when each round starts. */
    public boolean sameEffects(Rules other) {
        return effectKeys().equals(other.effectKeys());
    }

    private java.util.Set<String> effectKeys() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (PotionEffect effect : startEffects) {
            out.add(writeEffect(effect));
        }
        return out;
    }

    public String serialize() {
        StringBuilder out = new StringBuilder();
        toMap().forEach((key, value) -> out.append(key).append('=').append(value).append(';'));
        return out.toString();
    }

    /** Reads {@link #serialize()} output over a copy of {@code base}, clamping numbers to sane ranges. */
    public static Rules parse(String text, Rules base) {
        Rules rules = new Rules(base);
        if (text == null) {
            return rules;
        }
        for (String pair : text.split(";")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            rules.set(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
        }
        return rules;
    }

    /** Applies one setting by its key; unknown keys and unreadable values are ignored. */
    public void set(String key, String value) {
        try {
            switch (key) {
                case "rounds":
                    rounds = clamp(Integer.parseInt(value), 1, 15);
                    break;
                case "fall-damage":
                    fallDamage = Boolean.parseBoolean(value);
                    break;
                case "natural-regen":
                    naturalRegen = Boolean.parseBoolean(value);
                    break;
                case "break-blocks":
                    breakBlocks = Boolean.parseBoolean(value);
                    break;
                case "place-blocks":
                    placeBlocks = Boolean.parseBoolean(value);
                    break;
                case "drop-items":
                    dropItems = Boolean.parseBoolean(value);
                    break;
                case "hunger":
                    hunger = Boolean.parseBoolean(value);
                    break;
                case "saturation-loss":
                    saturationLoss = Boolean.parseBoolean(value);
                    break;
                case "starting-saturation":
                    startingSaturation = clamp(Integer.parseInt(value), -1, 20);
                    break;
                case "hit-delay":
                    hitDelay = clamp(Integer.parseInt(value), 0, 40);
                    break;
                case "countdown-seconds":
                    countdownSeconds = clamp(Integer.parseInt(value), 0, 30);
                    break;
                case "countdown-freeze":
                    countdownFreeze = Boolean.parseBoolean(value);
                    break;
                case "max-health":
                    maxHealth = clamp(Integer.parseInt(value), 1, 100);
                    break;
                case "time-limit-seconds":
                    timeLimitSeconds = clamp(Integer.parseInt(value), 0, 7200);
                    break;
                case "crafting":
                    crafting = Boolean.parseBoolean(value);
                    break;
                case "durability":
                    durability = Boolean.parseBoolean(value);
                    break;
                case "block-drops":
                    blockDrops = Boolean.parseBoolean(value);
                    break;
                case "unlimited-blocks":
                    unlimitedBlocks = Boolean.parseBoolean(value);
                    break;
                case "ender-pearl-cooldown":
                    enderPearlCooldown = clamp(Integer.parseInt(value), -1, 120);
                    break;
                case "golden-apple-cooldown":
                    goldenAppleCooldown = clamp(Integer.parseInt(value), 0, 120);
                    break;
                case "damage-increase":
                    damageIncrease = clamp(Integer.parseInt(value), 0, 200);
                    break;
                default:
                    break;
            }
        } catch (NumberFormatException ignored) {
            // An unreadable number keeps the current value.
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
