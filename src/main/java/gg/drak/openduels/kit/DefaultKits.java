package gg.drak.openduels.kit;

import java.util.function.Consumer;
import lombok.experimental.UtilityClass;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.block.ShulkerBox;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

/**
 * The built-in loadout of every mode, matching PeakPVP Practice's preset kits. Admins can
 * replace any of them in game with {@code /duels admin kit set <kit>}.
 */
@UtilityClass
public class DefaultKits {
    public static Kit get(String modeId) {
        switch (modeId) {
            case "sword":
                return sword();
            case "mace":
                return mace();
            case "spear-elytra":
                return spearElytra();
            case "spear-mace":
                return spearMace();
            case "vanilla":
                return vanilla();
            case "uhc":
                return uhc();
            case "axe":
                return axe();
            case "diamond-potion":
                return diamondPotion();
            case "bedfight": case "bedrush":
                return bedFight();
            case "boxing":
                return boxing();
            case "bridge":
                return bridge();
            case "cart":
                return cart();
            case "netherite-smp":
                return netheriteSmp();
            case "netherite-potion":
                return netheritePotion();
            case "spleef":
                return spleef();
            default:
                return new Builder().build();
        }
    }

    // ---- kits ---------------------------------------------------------------------------

    private static Kit sword() {
        return new Builder()
                .armor(ench(Material.DIAMOND_HELMET, Enchantment.PROTECTION, 4),
                        ench(Material.DIAMOND_CHESTPLATE, Enchantment.PROTECTION, 4),
                        ench(Material.DIAMOND_LEGGINGS, Enchantment.PROTECTION, 3),
                        ench(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 3))
                .set(0, item(Material.DIAMOND_SWORD))
                .build();
    }

    private static Kit axe() {
        return new Builder()
                .armor(item(Material.DIAMOND_HELMET), item(Material.DIAMOND_CHESTPLATE),
                        item(Material.DIAMOND_LEGGINGS), item(Material.DIAMOND_BOOTS))
                .set(0, item(Material.DIAMOND_AXE))
                .set(1, item(Material.DIAMOND_SWORD))
                .set(2, item(Material.CROSSBOW))
                .set(3, item(Material.BOW))
                .set(8, item(Material.ARROW, 6))
                .offhand(item(Material.SHIELD))
                .build();
    }

    private static Kit bedFight() {
        return new Builder()
                .armor(unbreakable(Material.LEATHER_HELMET), unbreakable(Material.LEATHER_CHESTPLATE),
                        unbreakable(Material.LEATHER_LEGGINGS), unbreakable(Material.LEATHER_BOOTS))
                .set(0, unbreakable(Material.WOODEN_SWORD))
                .set(1, unbreakable(Material.SHEARS))
                .set(2, item(Material.WOODEN_PICKAXE, meta -> {
                    meta.addEnchant(Enchantment.EFFICIENCY, 1, true);
                    meta.setUnbreakable(true);
                }))
                .set(3, item(Material.WOODEN_AXE, meta -> {
                    meta.addEnchant(Enchantment.EFFICIENCY, 1, true);
                    meta.setUnbreakable(true);
                }))
                .offhand(item(Material.WHITE_WOOL, 64))
                .build();
    }

    private static Kit boxing() {
        return new Builder().set(0, item(Material.DIAMOND_SWORD)).build();
    }

    private static Kit bridge() {
        return new Builder()
                .armor(null, unbreakable(Material.LEATHER_CHESTPLATE),
                        unbreakable(Material.LEATHER_LEGGINGS), unbreakable(Material.LEATHER_BOOTS))
                .set(0, unbreakable(Material.IRON_SWORD))
                .set(1, item(Material.BOW, meta -> {
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.INFINITY, 1, true);
                    meta.setUnbreakable(true);
                }))
                .set(2, item(Material.DIAMOND_PICKAXE, meta -> {
                    meta.addEnchant(Enchantment.EFFICIENCY, 2, true);
                    meta.setUnbreakable(true);
                }))
                .set(3, item(Material.GOLDEN_APPLE, 8))
                .set(4, item(Material.ARROW))
                .set(5, item(Material.TERRACOTTA, 64))
                .offhand(item(Material.TERRACOTTA, 64))
                .build();
    }

    private static Kit cart() {
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        ItemStack fireRes = splash(PotionType.LONG_FIRE_RESISTANCE);
        ItemStack shulker = shulker(item(Material.TNT_MINECART), 15, speed, 5, strength, 5, fireRes, 2);
        Builder kit = new Builder()
                .armor(item(Material.NETHERITE_HELMET, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.RESPIRATION, 3, true);
                    meta.addEnchant(Enchantment.AQUA_AFFINITY, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), item(Material.NETHERITE_CHESTPLATE, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), item(Material.NETHERITE_LEGGINGS, meta -> {
                    meta.addEnchant(Enchantment.BLAST_PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.SWIFT_SNEAK, 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), item(Material.NETHERITE_BOOTS, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                    meta.addEnchant(Enchantment.DEPTH_STRIDER, 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(0, item(Material.NETHERITE_SWORD, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.KNOCKBACK, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(1, item(Material.OAK_LOG, 64))
                .set(3, item(Material.BOW, meta -> {
                    meta.addEnchant(Enchantment.POWER, 5, true);
                    meta.addEnchant(Enchantment.FLAME, 1, true);
                    meta.addEnchant(Enchantment.PUNCH, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.INFINITY, 1, true);
                }))
                .set(4, item(Material.GOLDEN_APPLE, 64))
                .set(5, item(Material.COBWEB, 64))
                .set(6, item(Material.ENDER_PEARL, 16))
                .set(7, item(Material.RAIL, 64))
                .set(9, item(Material.EXPERIENCE_BOTTLE, 64))
                .set(10, shulker)
                .set(15, strength).set(16, speed).set(17, strength)
                .set(18, item(Material.ENDER_PEARL, 16))
                .set(19, shulker)
                .set(20, item(Material.NETHERITE_PICKAXE, meta -> {
                    meta.addEnchant(Enchantment.SILK_TOUCH, 1, true);
                    meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(24, strength).set(25, speed).set(26, strength)
                .set(27, item(Material.ENDER_PEARL, 16))
                .set(28, item(Material.ENDER_PEARL, 16))
                .set(29, item(Material.ARROW, 64))
                .set(33, item(Material.GOLDEN_APPLE, 64))
                .set(34, speed).set(35, strength)
                .offhand(item(Material.TOTEM_OF_UNDYING));
        for (int slot : new int[]{2, 8, 11, 12, 13, 14, 21, 22, 23, 30, 31, 32}) {
            kit.set(slot, item(Material.TNT_MINECART));
        }
        return kit.build();
    }

    private static Kit diamondPotion() {
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack healing = splash(PotionType.STRONG_HEALING);
        ItemStack regen = item(Material.SPLASH_POTION, meta -> {
            PotionMeta potion = (PotionMeta) meta;
            potion.setBasePotionType(PotionType.MUNDANE);
            potion.addCustomEffect(new PotionEffect(PotionEffectType.REGENERATION, 1800, 1, false, true, true), true);
            potion.setColor(Color.fromRGB(205, 92, 171));
        });
        Builder kit = new Builder()
                .armor(protUnbreaking(Material.DIAMOND_HELMET), protUnbreaking(Material.DIAMOND_CHESTPLATE),
                        protUnbreaking(Material.DIAMOND_LEGGINGS), protUnbreaking(Material.DIAMOND_BOOTS))
                .set(0, item(Material.DIAMOND_SWORD, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(9, item(Material.ARROW, 8))
                .set(16, regen).set(17, regen)
                .set(18, item(Material.BOW, meta -> {
                    meta.addEnchant(Enchantment.POWER, 5, true);
                    meta.addEnchant(Enchantment.PUNCH, 2, true);
                }))
                .set(25, strength).set(26, strength)
                .set(34, speed).set(35, speed)
                .offhand(item(Material.COOKED_BEEF, 20));
        for (int slot : new int[]{1, 2, 3, 4, 5, 6, 7, 8, 11, 12, 13, 14, 15, 20, 21, 22, 23, 24, 28, 29, 30, 31, 32, 33}) {
            kit.set(slot, healing);
        }
        return kit.build();
    }

    private static Kit mace() {
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        Builder kit = new Builder()
                .armor(ench(Material.NETHERITE_HELMET, Enchantment.PROTECTION, 4),
                        ench(Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION, 4),
                        ench(Material.NETHERITE_LEGGINGS, Enchantment.PROTECTION, 4),
                        item(Material.NETHERITE_BOOTS, meta -> {
                            meta.addEnchant(Enchantment.PROTECTION, 4, true);
                            meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                        }))
                .set(0, sharpUnbreaking(Material.NETHERITE_SWORD, 5))
                .set(1, sharpUnbreaking(Material.NETHERITE_AXE, 5))
                .set(2, item(Material.ENDER_PEARL, 16))
                .set(3, item(Material.GOLDEN_APPLE, 64))
                .set(4, item(Material.MACE, meta -> {
                    meta.addEnchant(Enchantment.BREACH, 4, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(5, item(Material.ELYTRA, meta -> meta.addEnchant(Enchantment.UNBREAKING, 3, true)))
                .set(6, item(Material.WIND_CHARGE, 64))
                .set(7, item(Material.MACE, meta -> {
                    meta.addEnchant(Enchantment.WIND_BURST, 1, true);
                    meta.addEnchant(Enchantment.DENSITY, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(8, item(Material.SHIELD, meta -> {
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(9, item(Material.ENDER_PEARL, 16))
                .set(10, item(Material.ENDER_PEARL, 16))
                .set(11, item(Material.WIND_CHARGE, 64))
                .set(12, shulker(strength, 13, speed, 14))
                .set(34, item(Material.TOTEM_OF_UNDYING))
                .set(35, item(Material.GOLDEN_APPLE, 64))
                .offhand(item(Material.TOTEM_OF_UNDYING));
        for (int slot = 13; slot <= 33; slot++) {
            kit.set(slot, slot % 2 == 1 ? strength : speed);
        }
        return kit.build();
    }

    private static Kit netheritePotion() {
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack healing = splash(PotionType.STRONG_HEALING);
        Builder kit = new Builder()
                .armor(protUnbreakingMending(Material.NETHERITE_HELMET), protUnbreakingMending(Material.NETHERITE_CHESTPLATE),
                        protUnbreakingMending(Material.NETHERITE_LEGGINGS), protUnbreakingMending(Material.NETHERITE_BOOTS))
                .set(0, item(Material.NETHERITE_SWORD, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.SWEEPING_EDGE, 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(6, strength).set(7, speed).set(8, item(Material.TOTEM_OF_UNDYING))
                .set(15, strength).set(16, speed).set(17, item(Material.TOTEM_OF_UNDYING))
                .set(24, strength).set(25, speed).set(26, item(Material.EXPERIENCE_BOTTLE, 64))
                .set(32, strength).set(33, speed).set(34, strength).set(35, speed)
                .offhand(item(Material.GOLDEN_APPLE, 64));
        for (int slot : new int[]{1, 2, 3, 4, 5, 9, 10, 11, 12, 13, 14, 18, 19, 20, 21, 22, 23, 27, 28, 29, 30, 31}) {
            kit.set(slot, healing);
        }
        return kit.build();
    }

    private static Kit netheriteSmp() {
        ItemStack speed = splash(PotionType.LONG_SWIFTNESS);
        ItemStack strength = splash(PotionType.LONG_STRENGTH);
        ItemStack fireRes = splash(PotionType.LONG_FIRE_RESISTANCE);
        ItemStack pearls = item(Material.ENDER_PEARL, 16);
        Builder kit = new Builder()
                .armor(item(Material.NETHERITE_HELMET, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.RESPIRATION, 3, true);
                    meta.addEnchant(Enchantment.AQUA_AFFINITY, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), protUnbreakingMending(Material.NETHERITE_CHESTPLATE), protUnbreakingMending(Material.NETHERITE_LEGGINGS),
                        item(Material.NETHERITE_BOOTS, meta -> {
                            meta.addEnchant(Enchantment.PROTECTION, 4, true);
                            meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                            meta.addEnchant(Enchantment.DEPTH_STRIDER, 3, true);
                            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                            meta.addEnchant(Enchantment.MENDING, 1, true);
                        }))
                .set(0, item(Material.NETHERITE_SWORD, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.SWEEPING_EDGE, 3, true);
                    meta.addEnchant(Enchantment.FIRE_ASPECT, 2, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(1, item(Material.NETHERITE_AXE, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(2, pearls)
                .set(3, item(Material.GOLDEN_APPLE, 64))
                .set(4, item(Material.TOTEM_OF_UNDYING))
                .set(5, item(Material.SHIELD, meta -> {
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(6, speed).set(7, strength).set(8, fireRes)
                .set(9, pearls).set(10, pearls).set(11, pearls)
                .set(12, speed).set(13, speed).set(14, strength).set(15, speed)
                .set(16, fireRes).set(17, fireRes)
                .offhand(item(Material.TOTEM_OF_UNDYING));
        for (int slot = 18; slot <= 25; slot++) {
            kit.set(slot, speed);
        }
        for (int slot = 26; slot <= 35; slot++) {
            kit.set(slot, strength);
        }
        return kit.build();
    }

    private static Kit spearElytra() {
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        Builder kit = new Builder()
                .armor(ench(Material.NETHERITE_HELMET, Enchantment.PROTECTION, 2),
                        ench(Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION, 1),
                        ench(Material.NETHERITE_LEGGINGS, Enchantment.PROTECTION, 1),
                        item(Material.NETHERITE_BOOTS, meta -> {
                            meta.addEnchant(Enchantment.PROTECTION, 2, true);
                            meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                        }))
                .set(0, sharpUnbreaking(Material.NETHERITE_SWORD, 1))
                .set(1, item(Material.FIREWORK_ROCKET, 64, meta -> ((FireworkMeta) meta).setPower(1)))
                .set(2, item(Material.ENDER_PEARL, 16))
                .set(3, item(Material.NETHERITE_SPEAR, meta -> {
                    meta.addEnchant(Enchantment.LUNGE, 3, true);
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.KNOCKBACK, 2, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(4, item(Material.TOTEM_OF_UNDYING))
                .set(5, item(Material.ELYTRA))
                .set(6, item(Material.WIND_CHARGE, 64))
                .set(7, item(Material.GOLDEN_APPLE, 64))
                .set(8, item(Material.COOKED_BEEF, 64))
                .set(9, sharpUnbreaking(Material.NETHERITE_AXE, 1))
                .set(10, item(Material.GOLDEN_APPLE, 64))
                .set(11, strength).set(12, speed).set(13, strength).set(14, speed)
                .set(15, strength).set(16, speed).set(17, strength)
                .set(18, item(Material.ENDER_PEARL, 16))
                .set(26, strength)
                .set(27, item(Material.ENDER_PEARL, 16))
                .set(28, strength).set(29, speed).set(30, speed).set(31, strength)
                .set(32, speed).set(33, strength).set(34, speed).set(35, strength)
                .offhand(item(Material.TOTEM_OF_UNDYING));
        for (int slot = 19; slot <= 25; slot++) {
            kit.set(slot, speed);
        }
        return kit.build();
    }

    private static Kit spearMace() {
        ItemStack strength = splash(PotionType.STRONG_STRENGTH);
        ItemStack speed = splash(PotionType.STRONG_SWIFTNESS);
        return new Builder()
                .armor(ench(Material.NETHERITE_HELMET, Enchantment.PROTECTION, 4),
                        ench(Material.NETHERITE_CHESTPLATE, Enchantment.PROTECTION, 4),
                        ench(Material.NETHERITE_LEGGINGS, Enchantment.PROTECTION, 4),
                        item(Material.NETHERITE_BOOTS, meta -> {
                            meta.addEnchant(Enchantment.PROTECTION, 4, true);
                            meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                        }))
                .set(0, sharpUnbreaking(Material.NETHERITE_SWORD, 5))
                .set(1, sharpUnbreaking(Material.NETHERITE_AXE, 5))
                .set(2, item(Material.ENDER_PEARL, 16))
                .set(3, item(Material.GOLDEN_APPLE, 64))
                .set(4, item(Material.TOTEM_OF_UNDYING))
                .set(5, item(Material.WIND_CHARGE, 64))
                .set(6, item(Material.MACE, meta -> {
                    meta.addEnchant(Enchantment.WIND_BURST, 1, true);
                    meta.addEnchant(Enchantment.DENSITY, 5, true);
                }))
                .set(7, item(Material.NETHERITE_SPEAR, meta -> {
                    meta.addEnchant(Enchantment.LUNGE, 3, true);
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(8, item(Material.SHIELD, meta -> meta.addEnchant(Enchantment.UNBREAKING, 3, true)))
                .set(9, item(Material.ENDER_PEARL, 16))
                .set(10, strength).set(11, speed).set(12, strength).set(13, speed)
                .set(14, strength).set(15, speed).set(16, strength).set(17, speed)
                .set(18, item(Material.ENDER_PEARL, 16))
                .set(19, item(Material.COOKED_BEEF, 64))
                .set(20, speed).set(21, speed).set(22, strength).set(23, speed)
                .set(24, strength).set(25, speed).set(26, strength)
                .set(27, item(Material.WIND_CHARGE, 64))
                .set(28, item(Material.WIND_CHARGE, 64))
                .set(29, strength).set(30, speed).set(31, strength).set(32, speed)
                .set(33, strength).set(34, speed).set(35, strength)
                .offhand(item(Material.TOTEM_OF_UNDYING))
                .build();
    }

    private static Kit spleef() {
        return new Builder()
                .set(0, item(Material.DIAMOND_SHOVEL, meta -> {
                    meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                    meta.setUnbreakable(true);
                }))
                .build();
    }

    private static Kit uhc() {
        return new Builder()
                .armor(ench(Material.DIAMOND_HELMET, Enchantment.PROTECTION, 3),
                        ench(Material.DIAMOND_CHESTPLATE, Enchantment.PROTECTION, 2),
                        ench(Material.DIAMOND_LEGGINGS, Enchantment.PROTECTION, 2),
                        ench(Material.DIAMOND_BOOTS, Enchantment.PROTECTION, 3))
                .set(0, ench(Material.DIAMOND_SWORD, Enchantment.SHARPNESS, 3))
                .set(1, ench(Material.DIAMOND_AXE, Enchantment.EFFICIENCY, 3))
                .set(2, item(Material.GOLDEN_APPLE, 8))
                .set(3, GoldenHead.create(2))
                .set(4, item(Material.OAK_PLANKS, 64))
                .set(5, item(Material.OAK_PLANKS, 64))
                .set(6, item(Material.WATER_BUCKET))
                .set(7, item(Material.WATER_BUCKET))
                .set(8, ench(Material.DIAMOND_PICKAXE, Enchantment.EFFICIENCY, 3))
                .set(9, item(Material.WATER_BUCKET))
                .set(10, item(Material.WATER_BUCKET))
                .set(11, item(Material.LAVA_BUCKET))
                .set(12, item(Material.LAVA_BUCKET))
                .set(13, ench(Material.CROSSBOW, Enchantment.PIERCING, 1))
                .set(14, item(Material.COBWEB, 8))
                .set(15, ench(Material.BOW, Enchantment.POWER, 1))
                .set(16, item(Material.ARROW, 10))
                .build();
    }

    private static Kit vanilla() {
        ItemStack slowFalling = item(Material.TIPPED_ARROW, meta -> ((PotionMeta) meta).setBasePotionType(PotionType.LONG_SLOW_FALLING));
        ItemStack crossbow = new ItemStack(Material.CROSSBOW);
        crossbow.editMeta(CrossbowMeta.class, meta -> {
            meta.addEnchant(Enchantment.MULTISHOT, 1, true);
            meta.addEnchant(Enchantment.QUICK_CHARGE, 3, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            meta.addChargedProjectile(slowFalling.clone());
            meta.addChargedProjectile(slowFalling.clone());
            meta.addChargedProjectile(slowFalling.clone());
        });
        Builder kit = new Builder()
                .armor(item(Material.NETHERITE_HELMET, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.RESPIRATION, 3, true);
                    meta.addEnchant(Enchantment.AQUA_AFFINITY, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), protUnbreakingMending(Material.NETHERITE_CHESTPLATE), item(Material.NETHERITE_LEGGINGS, meta -> {
                    meta.addEnchant(Enchantment.BLAST_PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.SWIFT_SNEAK, 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }), item(Material.NETHERITE_BOOTS, meta -> {
                    meta.addEnchant(Enchantment.PROTECTION, 4, true);
                    meta.addEnchant(Enchantment.FEATHER_FALLING, 4, true);
                    meta.addEnchant(Enchantment.SOUL_SPEED, 3, true);
                    meta.addEnchant(Enchantment.DEPTH_STRIDER, 3, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(0, item(Material.NETHERITE_SWORD, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.SWEEPING_EDGE, 3, true);
                    meta.addEnchant(Enchantment.KNOCKBACK, 1, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(1, item(Material.OBSIDIAN, 64))
                .set(2, item(Material.END_CRYSTAL, 64))
                .set(3, item(Material.RESPAWN_ANCHOR, 64))
                .set(4, item(Material.GLOWSTONE, 64))
                .set(5, item(Material.ENDER_PEARL, 16))
                .set(6, item(Material.GOLDEN_APPLE, 64))
                .set(7, crossbow)
                .set(8, item(Material.TOTEM_OF_UNDYING))
                .set(9, item(Material.NETHERITE_AXE, meta -> {
                    meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                    meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(10, item(Material.NETHERITE_PICKAXE, meta -> {
                    meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                }))
                .set(11, item(Material.OBSIDIAN, 64))
                .set(12, item(Material.END_CRYSTAL, 64))
                .set(13, item(Material.ENDER_PEARL, 16))
                .set(14, item(Material.ENDER_PEARL, 16))
                .set(15, item(Material.ENDER_PEARL, 16))
                .set(16, item(Material.GOLDEN_APPLE, 64))
                .set(17, item(Material.EXPERIENCE_BOTTLE, 64))
                .set(18, item(Material.SHIELD, meta -> {
                    meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                    meta.addEnchant(Enchantment.MENDING, 1, true);
                }))
                .set(19, item(Material.EXPERIENCE_BOTTLE, 64))
                .set(20, item(Material.TIPPED_ARROW, 64, meta -> ((PotionMeta) meta).setBasePotionType(PotionType.LONG_SLOW_FALLING)))
                .set(21, item(Material.ENDER_PEARL, 16))
                .set(22, item(Material.ENDER_PEARL, 16))
                .set(23, item(Material.ENDER_PEARL, 16))
                .offhand(item(Material.TOTEM_OF_UNDYING));
        for (int slot = 24; slot <= 35; slot++) {
            kit.set(slot, item(Material.TOTEM_OF_UNDYING));
        }
        return kit.build();
    }

    // ---- item helpers -------------------------------------------------------------------

    private static ItemStack item(Material material) {
        return new ItemStack(material);
    }

    private static ItemStack item(Material material, int amount) {
        return new ItemStack(material, amount);
    }

    private static ItemStack item(Material material, Consumer<ItemMeta> edit) {
        return item(material, 1, edit);
    }

    private static ItemStack item(Material material, int amount, Consumer<ItemMeta> edit) {
        ItemStack stack = new ItemStack(material, amount);
        stack.editMeta(edit);
        return stack;
    }

    private static ItemStack ench(Material material, Enchantment enchantment, int level) {
        return item(material, meta -> meta.addEnchant(enchantment, level, true));
    }

    private static ItemStack unbreakable(Material material) {
        return item(material, meta -> meta.setUnbreakable(true));
    }

    private static ItemStack sharpUnbreaking(Material material, int sharpness) {
        return item(material, meta -> {
            meta.addEnchant(Enchantment.SHARPNESS, sharpness, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        });
    }

    private static ItemStack protUnbreaking(Material material) {
        return item(material, meta -> {
            meta.addEnchant(Enchantment.PROTECTION, 4, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
        });
    }

    private static ItemStack protUnbreakingMending(Material material) {
        return item(material, meta -> {
            meta.addEnchant(Enchantment.PROTECTION, 4, true);
            meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            meta.addEnchant(Enchantment.MENDING, 1, true);
        });
    }

    private static ItemStack splash(PotionType type) {
        return item(Material.SPLASH_POTION, meta -> ((PotionMeta) meta).setBasePotionType(type));
    }

    /** A purple shulker box filled with item and count pairs, in the order given. */
    private static ItemStack shulker(Object... itemsAndCounts) {
        ItemStack box = new ItemStack(Material.PURPLE_SHULKER_BOX);
        box.editMeta(BlockStateMeta.class, meta -> {
            ShulkerBox shulker = (ShulkerBox) meta.getBlockState();
            for (int i = 0; i + 1 < itemsAndCounts.length; i += 2) {
                fill(shulker, (ItemStack) itemsAndCounts[i], (Integer) itemsAndCounts[i + 1]);
            }
            meta.setBlockState(shulker);
        });
        return box;
    }

    private static void fill(ShulkerBox shulker, ItemStack item, int count) {
        for (int i = 0; item != null && i < count; i++) {
            shulker.getInventory().addItem(item.clone());
        }
    }

    /** Assembles a kit slot by slot. */
    private static final class Builder {
        private final ItemStack[] contents = new ItemStack[Kit.STORAGE];
        private final ItemStack[] armor = new ItemStack[4];
        private ItemStack offhand;

        Builder set(int slot, ItemStack item) {
            contents[slot] = item == null ? null : item.clone();
            return this;
        }

        Builder armor(ItemStack helmet, ItemStack chestplate, ItemStack leggings, ItemStack boots) {
            armor[3] = helmet;
            armor[2] = chestplate;
            armor[1] = leggings;
            armor[0] = boots;
            return this;
        }

        Builder offhand(ItemStack item) {
            offhand = item;
            return this;
        }

        Kit build() {
            return new Kit(contents, armor, offhand);
        }
    }
}
