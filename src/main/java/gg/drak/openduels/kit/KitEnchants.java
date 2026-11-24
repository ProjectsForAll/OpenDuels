package gg.drak.openduels.kit;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/**
 * Which enchantments a custom kit item may carry and up to what level, as in PeakPVP
 * Practice: armour takes armour enchantments, weapons and tools take the rest, a few
 * universal ones fit both, and every multi-level enchantment goes up to X.
 */
@UtilityClass
public class KitEnchants {
    public static final int MAX_LEVEL = 10;

    private static final Set<Enchantment> ARMOR = Set.of(
            Enchantment.PROTECTION, Enchantment.FIRE_PROTECTION, Enchantment.BLAST_PROTECTION,
            Enchantment.PROJECTILE_PROTECTION, Enchantment.THORNS, Enchantment.RESPIRATION, Enchantment.AQUA_AFFINITY,
            Enchantment.DEPTH_STRIDER, Enchantment.FROST_WALKER, Enchantment.SOUL_SPEED, Enchantment.SWIFT_SNEAK,
            Enchantment.FEATHER_FALLING, Enchantment.BINDING_CURSE);
    private static final Set<Enchantment> UNIVERSAL = Set.of(
            Enchantment.UNBREAKING, Enchantment.MENDING, Enchantment.EFFICIENCY, Enchantment.SILK_TOUCH,
            Enchantment.FORTUNE, Enchantment.VANISHING_CURSE);
    private static final Set<Enchantment> SINGLE_LEVEL = Set.of(
            Enchantment.INFINITY, Enchantment.SILK_TOUCH, Enchantment.FLAME, Enchantment.AQUA_AFFINITY,
            Enchantment.BINDING_CURSE, Enchantment.VANISHING_CURSE, Enchantment.CHANNELING, Enchantment.MENDING,
            Enchantment.MULTISHOT);
    /** Only one of these fits a piece of armour at a time. */
    public static final Set<Enchantment> PROTECTIONS = Set.of(
            Enchantment.PROTECTION, Enchantment.FIRE_PROTECTION, Enchantment.BLAST_PROTECTION,
            Enchantment.PROJECTILE_PROTECTION);

    public static boolean isArmor(Material material) {
        String name = material.name();
        return name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE") || name.endsWith("_LEGGINGS")
                || name.endsWith("_BOOTS") || material == Material.ELYTRA;
    }

    public static boolean isEnchantable(Material material) {
        if (material == null || material.isAir()) {
            return false;
        }
        if (isArmor(material)) {
            return true;
        }
        String name = material.name();
        if (name.endsWith("_SWORD") || name.endsWith("_AXE") || name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL")
                || name.endsWith("_HOE") || name.contains("SPEAR")) {
            return true;
        }
        return material == Material.BOW || material == Material.CROSSBOW || material == Material.TRIDENT
                || material == Material.MACE || material == Material.FISHING_ROD || material == Material.SHEARS
                || material == Material.FLINT_AND_STEEL || material == Material.SHIELD
                || material == Material.CARROT_ON_A_STICK || material == Material.WARPED_FUNGUS_ON_A_STICK
                || material == Material.BRUSH;
    }

    public static boolean isAllowed(Enchantment enchantment, Material material) {
        if (!isEnchantable(material)) {
            return false;
        }
        boolean armor = isArmor(material);
        if (ARMOR.contains(enchantment)) {
            return armor;
        }
        if (UNIVERSAL.contains(enchantment)) {
            if (enchantment == Enchantment.EFFICIENCY || enchantment == Enchantment.SILK_TOUCH
                    || enchantment == Enchantment.FORTUNE) {
                String name = material.name();
                return name.endsWith("_PICKAXE") || name.endsWith("_AXE") || name.endsWith("_SHOVEL")
                        || name.endsWith("_HOE") || material == Material.SHEARS;
            }
            return true;
        }
        if (armor) {
            return false;
        }
        String key = enchantment.getKey().getKey();
        if ("density".equals(key) || "breach".equals(key) || "wind_burst".equals(key)) {
            return material == Material.MACE;
        }
        return true;
    }

    /** Whether the enchantment editor has anything to show for this item. */
    public static boolean canEdit(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        return !item.getEnchantments().isEmpty() || !allowed(item.getType()).isEmpty();
    }

    /** Every enchantment {@code material} may carry, sorted by name. */
    public static List<Enchantment> allowed(Material material) {
        List<Enchantment> out = new ArrayList<>();
        for (Enchantment enchantment : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)) {
            if (isAllowed(enchantment, material)) {
                out.add(enchantment);
            }
        }
        out.sort(Comparator.comparing(enchantment -> enchantment.getKey().getKey()));
        return out;
    }

    public static int maxLevel(Enchantment enchantment) {
        return SINGLE_LEVEL.contains(enchantment) ? 1 : MAX_LEVEL;
    }

    /** Adds {@code enchantment}, first removing any other protection type from armour. */
    public static void apply(ItemStack item, Enchantment enchantment, int level) {
        if (PROTECTIONS.contains(enchantment)) {
            for (Enchantment other : PROTECTIONS) {
                if (!other.equals(enchantment)) {
                    item.removeEnchantment(other);
                }
            }
        }
        item.addUnsafeEnchantment(enchantment, Math.max(1, Math.min(maxLevel(enchantment), level)));
    }

    public static String roman(int number) {
        String[] numerals = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return number >= 1 && number <= numerals.length ? numerals[number - 1] : String.valueOf(number);
    }
}
