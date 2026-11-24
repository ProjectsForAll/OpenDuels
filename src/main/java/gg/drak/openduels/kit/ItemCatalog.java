package gg.drak.openduels.kit;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

/**
 * Every item the custom kit editor offers, in the categories of PeakPVP Practice's editor.
 * Spawn eggs are left out: the mobs they make can walk out of an arena and drop loot into
 * survival. Lists are built on first use and never change.
 */
@UtilityClass
public class ItemCatalog {
    /** Admin-only or unobtainable items. */
    private static final Set<String> EXCLUDED = Set.of(
            "BARRIER", "LIGHT", "DEBUG_STICK", "KNOWLEDGE_BOOK", "JIGSAW", "SPAWNER", "TRIAL_SPAWNER", "VAULT",
            "STRUCTURE_VOID", "STRUCTURE_BLOCK", "BUNDLE");

    private static final Map<Category, List<ItemStack>> ITEMS = new EnumMap<>(Category.class);

    @Getter
    public enum Category {
        WEAPONS("Weapons", Material.DIAMOND_SWORD),
        ARMOR("Armor", Material.DIAMOND_CHESTPLATE),
        RANGED("Ranged", Material.BOW),
        FOOD("Food", Material.GOLDEN_APPLE),
        POTIONS("Potions", Material.SPLASH_POTION),
        BLOCKS("Blocks", Material.OAK_PLANKS),
        TOOLS("Tools", Material.DIAMOND_PICKAXE),
        SPECIAL("Special", Material.PLAYER_HEAD);

        private final String label;
        private final Material icon;

        Category(String label, Material icon) {
            this.label = label;
            this.icon = icon;
        }
    }

    public static synchronized List<ItemStack> items(Category category) {
        List<ItemStack> list = ITEMS.get(category);
        if (list == null) {
            list = Collections.unmodifiableList(build(category));
            ITEMS.put(category, list);
        }
        return list;
    }

    private static List<ItemStack> build(Category category) {
        switch (category) {
            case WEAPONS:
                return named("WOODEN_SWORD", "STONE_SWORD", "IRON_SWORD", "GOLDEN_SWORD", "DIAMOND_SWORD", "NETHERITE_SWORD",
                        "WOODEN_AXE", "STONE_AXE", "IRON_AXE", "GOLDEN_AXE", "DIAMOND_AXE", "NETHERITE_AXE", "MACE", "TRIDENT",
                        "WOODEN_SPEAR", "STONE_SPEAR", "IRON_SPEAR", "GOLDEN_SPEAR", "COPPER_SPEAR", "DIAMOND_SPEAR", "NETHERITE_SPEAR");
            case ARMOR:
                return named("LEATHER_HELMET", "LEATHER_CHESTPLATE", "LEATHER_LEGGINGS", "LEATHER_BOOTS",
                        "CHAINMAIL_HELMET", "CHAINMAIL_CHESTPLATE", "CHAINMAIL_LEGGINGS", "CHAINMAIL_BOOTS",
                        "IRON_HELMET", "IRON_CHESTPLATE", "IRON_LEGGINGS", "IRON_BOOTS",
                        "GOLDEN_HELMET", "GOLDEN_CHESTPLATE", "GOLDEN_LEGGINGS", "GOLDEN_BOOTS",
                        "DIAMOND_HELMET", "DIAMOND_CHESTPLATE", "DIAMOND_LEGGINGS", "DIAMOND_BOOTS",
                        "NETHERITE_HELMET", "NETHERITE_CHESTPLATE", "NETHERITE_LEGGINGS", "NETHERITE_BOOTS",
                        "SHIELD", "ELYTRA", "TURTLE_HELMET");
            case RANGED: {
                List<ItemStack> out = named("BOW", "CROSSBOW", "ARROW", "SPECTRAL_ARROW", "FIREWORK_ROCKET");
                for (PotionType type : potionTypes()) {
                    out.add(potion(Material.TIPPED_ARROW, type));
                }
                return out;
            }
            case FOOD:
                return named("GOLDEN_APPLE", "ENCHANTED_GOLDEN_APPLE", "COOKED_BEEF", "COOKED_PORKCHOP", "COOKED_CHICKEN",
                        "COOKED_MUTTON", "BREAD", "GOLDEN_CARROT", "MELON_SLICE", "APPLE");
            case POTIONS: {
                List<ItemStack> out = new ArrayList<>();
                for (Material form : new Material[]{Material.POTION, Material.SPLASH_POTION, Material.LINGERING_POTION}) {
                    for (PotionType type : potionTypes()) {
                        out.add(potion(form, type));
                    }
                }
                return out;
            }
            case BLOCKS: {
                List<ItemStack> out = new ArrayList<>();
                for (Material material : Material.values()) {
                    if (usable(material) && material.isBlock()) {
                        out.add(new ItemStack(material));
                    }
                }
                out.sort(Comparator.comparing(item -> item.getType().name()));
                return out;
            }
            case TOOLS: {
                List<ItemStack> out = new ArrayList<>();
                for (Material material : Material.values()) {
                    if (usable(material) && !material.isBlock() && !isPotion(material)) {
                        out.add(new ItemStack(material));
                    }
                }
                out.sort(Comparator.comparing(item -> item.getType().name()));
                return out;
            }
            case SPECIAL: {
                List<ItemStack> out = new ArrayList<>();
                out.add(GoldenHead.create(1));
                return out;
            }
            default:
                return new ArrayList<>();
        }
    }

    private static List<ItemStack> named(String... names) {
        List<ItemStack> out = new ArrayList<>();
        for (String name : names) {
            Material material = Material.getMaterial(name);
            if (material != null && material.isItem()) {
                out.add(new ItemStack(material));
            }
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private static boolean usable(Material material) {
        String name = material.name();
        return material.isItem() && !material.isAir() && !material.isLegacy()
                && !EXCLUDED.contains(name)
                && !name.contains("COMMAND_BLOCK")
                && !name.startsWith("TEST_")
                && !name.endsWith("_SPAWN_EGG");
    }

    private static boolean isPotion(Material material) {
        return material == Material.POTION || material == Material.SPLASH_POTION
                || material == Material.LINGERING_POTION || material == Material.TIPPED_ARROW;
    }

    private static List<PotionType> potionTypes() {
        List<PotionType> out = new ArrayList<>();
        for (PotionType type : RegistryAccess.registryAccess().getRegistry(RegistryKey.POTION)) {
            out.add(type);
        }
        out.sort(Comparator.comparing(type -> type.getKey().getKey()));
        return out;
    }

    private static ItemStack potion(Material form, PotionType type) {
        ItemStack item = new ItemStack(form);
        item.editMeta(PotionMeta.class, meta -> meta.setBasePotionType(type));
        return item;
    }
}
