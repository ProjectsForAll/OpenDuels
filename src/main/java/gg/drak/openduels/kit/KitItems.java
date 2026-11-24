package gg.drak.openduels.kit;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.util.Text;
import host.plas.bou.items.PdcTags;
import java.util.ArrayList;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionType;

/** Item helpers shared by the custom kit editor and the rules applied in matches. */
@UtilityClass
public class KitItems {
    private static NamespacedKey infiniteKey() {
        return PdcTags.key(OpenDuels.getInstance(), "infinite_item");
    }

    /** A block stack that is topped up after every placement in a match. */
    public static boolean isInfinite(ItemStack item) {
        return item != null && !item.getType().isAir() && PdcTags.hasMarker(item, infiniteKey());
    }

    public static void setInfinite(ItemStack item, boolean infinite) {
        if (infinite) {
            PdcTags.setMarker(item, infiniteKey());
        } else if (isInfinite(item)) {
            item.editMeta(meta -> meta.getPersistentDataContainer().remove(infiniteKey()));
        }
    }

    public static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    /** The item's display name, or its material name made readable. */
    public static String name(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return Text.plain(item.getItemMeta().displayName());
        }
        return Text.pretty(item.getType().name());
    }

    /**
     * Adds {@code stack} to {@code storage}: first onto similar stacks with room, then into
     * the first empty slot. Returns false when part of it did not fit.
     */
    public static boolean add(ItemStack[] storage, ItemStack stack) {
        ItemStack rest = stack.clone();
        if (rest.getMaxStackSize() > 1) {
            for (int i = 0; i < storage.length && rest.getAmount() > 0; i++) {
                ItemStack existing = storage[i];
                if (!empty(existing) && existing.isSimilar(rest) && existing.getAmount() < existing.getMaxStackSize()) {
                    int moved = Math.min(existing.getMaxStackSize() - existing.getAmount(), rest.getAmount());
                    existing.setAmount(existing.getAmount() + moved);
                    rest.setAmount(rest.getAmount() - moved);
                }
            }
        }
        if (rest.getAmount() <= 0) {
            return true;
        }
        for (int i = 0; i < storage.length; i++) {
            if (empty(storage[i])) {
                storage[i] = rest;
                return true;
            }
        }
        return false;
    }

    /** Whether the item is a potion or tipped arrow with at least one effect. */
    public static boolean hasPotionEffects(ItemStack item) {
        return !potionEffects(item).isEmpty();
    }

    /** The custom effects of a potion, then any base effect they do not replace. */
    public static List<PotionEffect> potionEffects(ItemStack item) {
        List<PotionEffect> out = new ArrayList<>();
        if (item == null || !(item.getItemMeta() instanceof PotionMeta)) {
            return out;
        }
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (meta.hasCustomEffects()) {
            out.addAll(meta.getCustomEffects());
        }
        PotionType base = meta.getBasePotionType();
        if (base != null) {
            for (PotionEffect effect : base.getPotionEffects()) {
                boolean covered = false;
                for (PotionEffect existing : out) {
                    if (existing.getType().equals(effect.getType())) {
                        covered = true;
                        break;
                    }
                }
                if (!covered) {
                    out.add(effect);
                }
            }
        }
        return out;
    }

    /**
     * A copy of the potion with one effect's duration changed. Base effects are written out
     * as custom effects, since a base potion type's durations are fixed.
     */
    public static ItemStack withDuration(ItemStack item, PotionEffect target, int ticks) {
        ItemStack out = item.clone();
        out.editMeta(PotionMeta.class, meta -> {
            List<PotionEffect> effects = potionEffects(item);
            meta.setBasePotionType(null);
            meta.clearCustomEffects();
            for (PotionEffect effect : effects) {
                int duration = effect.getType().equals(target.getType()) ? ticks : effect.getDuration();
                meta.addCustomEffect(new PotionEffect(effect.getType(), duration, effect.getAmplifier(),
                        effect.isAmbient(), effect.hasParticles(), effect.hasIcon()), true);
            }
        });
        return out;
    }

    /** "1:30" for 1800 ticks; "∞" for infinite effects. */
    public static String duration(int ticks) {
        if (ticks < 0) {
            return "∞";
        }
        int seconds = ticks / 20;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    /** Which armour slot (0 boots to 3 helmet, as {@code getArmorContents}) an item fits, or -1. */
    public static int armorSlot(Material material) {
        String name = material.name();
        if (name.endsWith("_HELMET") || name.endsWith("_HEAD") || name.endsWith("_SKULL")
                || material == Material.CARVED_PUMPKIN) {
            return 3;
        }
        if (name.endsWith("_CHESTPLATE") || material == Material.ELYTRA) {
            return 2;
        }
        if (name.endsWith("_LEGGINGS")) {
            return 1;
        }
        if (name.endsWith("_BOOTS")) {
            return 0;
        }
        return -1;
    }
}
