package gg.drak.openduels.profile;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.experimental.UtilityClass;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * The {@code minecraft:scale} attribute. Fighters, spectators and editors are always at scale
 * 1.0 (base value 1.0 and no modifiers from plugins), so hitboxes and reach match between the
 * two sides; the survival scale is part of the stash and comes back with it.
 *
 * <p>Modifiers that belong to the player's equipped items are left alone and never saved:
 * vanilla adds and removes those itself as the equipment changes, and saving them would add
 * them a second time on restore. Modifiers in {@link #POWER_NAMESPACES} are never saved either:
 * Neo Origins' size powers own them and add them back every tick while the power is held, so a
 * saved copy would only outlive an origin that could not be restored.
 */
@UtilityClass
public class PlayerScale {
    public static final double NORMAL = 1.0;

    private static final Set<String> POWER_NAMESPACES = new HashSet<>(java.util.Collections.singletonList("neoorigins"));

    private static final EquipmentSlot[] PLAYER_SLOTS = {
            EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private static AttributeInstance attribute(Player player) {
        return player.getAttribute(Attribute.SCALE);
    }

    /** Writes the base value and the non-equipment modifiers under {@code scale}. */
    public static void save(Player player, ConfigurationSection yaml) {
        AttributeInstance scale = attribute(player);
        if (scale == null) {
            return;
        }
        Set<NamespacedKey> equipment = equipmentKeys(player);
        List<AttributeModifier> modifiers = new ArrayList<>();
        for (AttributeModifier modifier : scale.getModifiers()) {
            if (!equipment.contains(modifier.getKey()) && !POWER_NAMESPACES.contains(modifier.getKey().getNamespace())) {
                modifiers.add(modifier);
            }
        }
        yaml.set("scale.base", scale.getBaseValue());
        yaml.set("scale.modifiers", modifiers);
    }

    /**
     * Sets scale back to what {@link #save} wrote, after the stashed inventory is back on the
     * player. A stash without the key leaves the scale as it is.
     */
    public static void load(Player player, ConfigurationSection yaml) {
        AttributeInstance scale = attribute(player);
        if (scale == null || !yaml.isSet("scale.base")) {
            return;
        }
        scale.setBaseValue(yaml.getDouble("scale.base", NORMAL));
        for (Object entry : yaml.getList("scale.modifiers", new ArrayList<>())) {
            if (entry instanceof AttributeModifier) {
                AttributeModifier modifier = (AttributeModifier) entry;
                if (scale.getModifier(modifier.getKey()) == null) {
                    scale.addModifier(modifier);
                }
            }
        }
    }

    /**
     * Base value 1.0 and every modifier dropped except {@code keep} (the keys of the items the
     * player had equipped before their inventory was cleared, which vanilla removes itself on the
     * next tick if the items are really gone).
     */
    public static void normalize(Player player, Set<NamespacedKey> keep) {
        AttributeInstance scale = attribute(player);
        if (scale == null) {
            return;
        }
        scale.setBaseValue(NORMAL);
        for (AttributeModifier modifier : scale.getModifiers()) {
            if (!keep.contains(modifier.getKey())) {
                scale.removeModifier(modifier);
            }
        }
    }

    /** Keys of the scale modifiers the player's equipped items carry. */
    public static Set<NamespacedKey> equipmentKeys(Player player) {
        Set<NamespacedKey> keys = new HashSet<>();
        if (player.getEquipment() == null) {
            return keys;
        }
        for (EquipmentSlot slot : PLAYER_SLOTS) {
            ItemStack item = player.getEquipment().getItem(slot);
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
                continue;
            }
            ItemMeta meta = item.getItemMeta();
            Collection<AttributeModifier> modifiers = meta.getAttributeModifiers(Attribute.SCALE);
            if (modifiers == null) {
                continue;
            }
            for (AttributeModifier modifier : modifiers) {
                keys.add(modifier.getKey());
            }
        }
        return keys;
    }
}
