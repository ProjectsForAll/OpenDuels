package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import lombok.experimental.UtilityClass;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

/** Puts a player into a clean state: empty inventory, full health and food, no effects, scale 1.0. */
@UtilityClass
public class PlayerReset {
    public static void reset(Player player, GameMode mode) {
        reset(player, mode, true);
    }

    /**
     * {@code hooks} also empties other plugins' player items (Curios' slots); a stash restore
     * passes false and puts those back itself.
     */
    public static void reset(Player player, GameMode mode, boolean hooks) {
        player.closeInventory();
        java.util.Set<org.bukkit.NamespacedKey> equipped = PlayerScale.equipmentKeys(player);
        player.getInventory().clear();
        PlayerScale.normalize(player, equipped);
        OpenDuels plugin = OpenDuels.getInstance();
        if (hooks && plugin != null && plugin.getHooks() != null) {
            plugin.getHooks().reset(player);
        }
        player.setItemOnCursor(null);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        setMaxHealth(player, 20);
        player.setHealth(20);
        player.setAbsorptionAmount(0);
        player.setFoodLevel(20);
        player.setSaturation(5F);
        player.setExhaustion(0F);
        player.setFireTicks(0);
        player.setFreezeTicks(0);
        player.setFallDistance(0F);
        player.setArrowsInBody(0, false);
        player.setLevel(0);
        player.setExp(0F);
        player.setGameMode(mode);
        // Bukkit lets flight be switched off even in spectator mode, where the player would then
        // fall through the void; spectators and creative players always keep it.
        boolean flies = mode == GameMode.SPECTATOR || mode == GameMode.CREATIVE;
        player.setAllowFlight(flies);
        player.setFlying(mode == GameMode.SPECTATOR);
        player.setGliding(false);
        player.setInvulnerable(false);
        player.setMaximumNoDamageTicks(20);
        player.setNoDamageTicks(0);
        player.setVelocity(new org.bukkit.util.Vector());
        player.setCollidable(true);
        for (org.bukkit.Material material : COOLDOWN_ITEMS) {
            player.setCooldown(material, 0);
        }
        player.updateInventory();
    }

    public static void setMaxHealth(Player player, double max) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute != null) {
            attribute.setBaseValue(max);
        }
        if (player.getHealth() > max) {
            player.setHealth(max);
        }
    }

    private static final org.bukkit.Material[] COOLDOWN_ITEMS = {
            org.bukkit.Material.ENDER_PEARL, org.bukkit.Material.CHORUS_FRUIT, org.bukkit.Material.SHIELD,
            org.bukkit.Material.WIND_CHARGE, org.bukkit.Material.GOLDEN_APPLE, org.bukkit.Material.ENCHANTED_GOLDEN_APPLE,
            org.bukkit.Material.MACE, org.bukkit.Material.NETHERITE_SPEAR, org.bukkit.Material.BOW, org.bukkit.Material.CROSSBOW};
}
