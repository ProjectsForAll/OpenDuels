package gg.drak.openduels.kit;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.util.Text;
import host.plas.bou.items.PdcTags;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import lombok.experimental.UtilityClass;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * The UHC golden head: a textured player head that, when right-clicked, gives
 * Absorption II (2:00), Regeneration III (0:02) and Fire Resistance (0:10).
 */
@UtilityClass
public class GoldenHead {
    private static final String TEXTURE = "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzU2NmYyZjg3Y2NkYzU4ZjY3ODI5ZDQ2Njc3ZjIyYmUyNWRmMTdjMDFlMmQ5NDRlZmE3ZWJlNjI2MjI5ZjgyZSJ9fX0=";
    private static final UUID PROFILE_ID = UUID.nameUUIDFromBytes("golden_head".getBytes(StandardCharsets.UTF_8));

    private static NamespacedKey key() {
        return PdcTags.key(OpenDuels.getInstance(), "golden_head");
    }

    public static ItemStack create(int amount) {
        ItemStack stack = new ItemStack(Material.PLAYER_HEAD, Math.max(1, amount));
        stack.editMeta(SkullMeta.class, meta -> {
            PlayerProfile profile = Bukkit.createProfile(PROFILE_ID, "GoldenHead");
            profile.setProperty(new ProfileProperty("textures", TEXTURE));
            meta.setPlayerProfile(profile);
            meta.addItemFlags(ItemFlag.values());
            meta.displayName(Text.item("<gold>Golden Head"));
            meta.lore(Text.items(List.of(
                    "<yellow>Absorption II (2:00)",
                    "<yellow>Regeneration III (0:02)",
                    "<yellow>Fire Resistance (0:10)")));
        });
        PdcTags.setMarker(stack, key());
        return stack;
    }

    public static boolean is(ItemStack item) {
        return item != null && item.getType() == Material.PLAYER_HEAD && PdcTags.hasMarker(item, key());
    }

    /** Eats one head from {@code item} (the stack in the player's hand). */
    public static void consume(Player player, ItemStack item) {
        item.setAmount(item.getAmount() - 1);
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 2400, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 40, 2));
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 200, 0));
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_BURP, 1F, 1F);
    }
}
