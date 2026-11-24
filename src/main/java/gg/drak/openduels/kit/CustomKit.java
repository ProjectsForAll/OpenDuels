package gg.drak.openduels.kit;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * A kit a player built in the custom kit editor: its items, name, menu icon and the match
 * rules it is played with. Each player has numbered slots, and a slot holds at most one kit.
 */
@Getter
@Setter
public final class CustomKit {
    /** Start effects stored per kit; enough for every effect in the game. */
    public static final int MAX_EFFECTS = 48;

    private final UUID owner;
    /** 1-based, unique per owner. */
    private final int slot;
    private String name;
    private Kit kit;
    private Rules rules;
    /** The item shown for this kit in menus, or null for its first item. */
    private Material icon;

    public CustomKit(UUID owner, int slot, String name, Kit kit, Rules rules, Material icon) {
        this.owner = owner;
        this.slot = slot;
        this.name = name;
        this.kit = kit;
        this.rules = rules;
        this.icon = icon;
    }

    public CustomKit(UUID owner, int slot, String name, Kit kit, Rules rules) {
        this(owner, slot, name, kit, rules, null);
    }

    /** A detached copy whose rules can be read on another thread while this one changes. */
    public CustomKit copy() {
        return new CustomKit(owner, slot, name, kit, new Rules(rules), icon);
    }

    /**
     * The rules a new custom kit starts with: the custom kit defaults of PeakPVP Practice
     * (no block building, no crafting, no durability loss, a 16 second pearl cooldown).
     */
    public static Rules defaultRules() {
        Rules rules = new Rules();
        rules.setPlaceBlocks(false);
        rules.setBreakBlocks(false);
        rules.setNaturalRegen(true);
        rules.setHunger(true);
        rules.setFallDamage(true);
        rules.setDropItems(false);
        rules.setCrafting(false);
        rules.setDurability(false);
        rules.setBlockDrops(true);
        rules.setUnlimitedBlocks(false);
        rules.setHitDelay(10);
        rules.setCountdownSeconds(5);
        rules.setTimeLimitSeconds(900);
        rules.setEnderPearlCooldown(16);
        rules.setGoldenAppleCooldown(0);
        rules.setDamageIncrease(0);
        return rules;
    }

    /**
     * Reads stored rules. Settings a row does not mention keep the plain {@link Rules}
     * defaults, so kits saved before a setting existed play exactly as they did.
     */
    public static Rules readRules(String text, String effects) {
        Rules rules = Rules.parse(text, new Rules());
        rules.setStartEffects(parseEffects(effects));
        return rules;
    }

    /** {@code type:amplifier:ticks} entries joined by commas. */
    public static String writeEffects(List<PotionEffect> effects) {
        StringBuilder out = new StringBuilder();
        for (PotionEffect effect : effects) {
            if (out.length() > 0) {
                out.append(',');
            }
            out.append(Rules.writeEffect(effect));
        }
        return out.toString();
    }

    public static List<PotionEffect> parseEffects(String text) {
        List<PotionEffect> out = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return out;
        }
        for (String part : text.split(",")) {
            PotionEffect effect = Rules.parseEffect(part);
            if (effect != null && out.size() < MAX_EFFECTS) {
                out.add(effect);
            }
        }
        return out;
    }

    public static Material readIcon(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        Material material = Material.matchMaterial(name.trim().toUpperCase(Locale.ROOT));
        return material != null && material.isItem() && !material.isAir() ? material : null;
    }

    /** The chosen icon, else the kit's first item, else a chest. */
    public Material icon() {
        if (icon != null) {
            return icon;
        }
        for (int i = 0; i < Kit.LAYOUT_SLOTS; i++) {
            ItemStack item = kit.slot(i);
            if (item != null) {
                return item.getType();
            }
        }
        for (ItemStack piece : kit.getArmor()) {
            if (piece != null) {
                return piece.getType();
            }
        }
        return Material.CHEST;
    }

    /** A one-off mode for a duel with this kit. The rules are copied, so later edits never reach it. */
    public Mode toMode() {
        return Mode.custom(name, icon(), kit, new Rules(rules));
    }
}
