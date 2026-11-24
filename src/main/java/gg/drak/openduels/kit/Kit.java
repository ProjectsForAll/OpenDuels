package gg.drak.openduels.kit;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import lombok.Getter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * A loadout: 36 storage slots, four armour pieces, and the off hand.
 *
 * <p>Items are serialised with Paper's {@code serializeItemsAsBytes}, which records the
 * data version so stored kits survive server upgrades.
 */
@Getter
public final class Kit {
    public static final int STORAGE = 36;
    /** Storage slots plus the off hand: the slots a layout can rearrange. */
    public static final int LAYOUT_SLOTS = STORAGE + 1;
    public static final int OFFHAND = STORAGE;

    /** Storage slots 0 to 35, hotbar first, as {@link PlayerInventory#getStorageContents()}. */
    private final ItemStack[] contents;
    /** Boots, leggings, chestplate, helmet, as {@link PlayerInventory#getArmorContents()}. */
    private final ItemStack[] armor;
    private final ItemStack offhand;
    /** Kits never change once built, so the digest is computed once. */
    @Getter(lombok.AccessLevel.NONE)
    private volatile String fingerprint;

    public Kit(ItemStack[] contents, ItemStack[] armor, ItemStack offhand) {
        this.contents = new ItemStack[STORAGE];
        this.armor = new ItemStack[4];
        for (int i = 0; i < STORAGE && contents != null && i < contents.length; i++) {
            this.contents[i] = clean(contents[i]);
        }
        for (int i = 0; i < 4 && armor != null && i < armor.length; i++) {
            this.armor[i] = clean(armor[i]);
        }
        this.offhand = clean(offhand);
    }

    public static Kit of(Player player) {
        PlayerInventory inventory = player.getInventory();
        return new Kit(inventory.getStorageContents(), inventory.getArmorContents(), inventory.getItemInOffHand());
    }

    private static ItemStack clean(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0 ? null : item.clone();
    }

    /** The item in a layout slot: storage 0 to 35, or {@link #OFFHAND}. */
    public ItemStack slot(int index) {
        return index == OFFHAND ? offhand : contents[index];
    }

    public boolean isEmpty() {
        for (int i = 0; i < LAYOUT_SLOTS; i++) {
            if (slot(i) != null) {
                return false;
            }
        }
        for (ItemStack piece : armor) {
            if (piece != null) {
                return false;
            }
        }
        return true;
    }

    /** Clears the player's inventory and gives this kit, rearranged by {@code layout} when it is valid. */
    public void apply(Player player, Layout layout) {
        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        player.setItemOnCursor(null);
        ItemStack[] arranged = new ItemStack[LAYOUT_SLOTS];
        if (layout != null && layout.fits(this)) {
            for (int target = 0; target < LAYOUT_SLOTS; target++) {
                int source = layout.source(target);
                arranged[target] = source < 0 ? null : copy(slot(source));
            }
        } else {
            for (int i = 0; i < LAYOUT_SLOTS; i++) {
                arranged[i] = copy(slot(i));
            }
        }
        ItemStack[] storage = new ItemStack[STORAGE];
        System.arraycopy(arranged, 0, storage, 0, STORAGE);
        inventory.setStorageContents(storage);
        inventory.setItemInOffHand(arranged[OFFHAND]);
        ItemStack[] pieces = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            pieces[i] = copy(armor[i]);
        }
        inventory.setArmorContents(pieces);
        player.updateInventory();
    }

    /** Adds copies of every item to the player's inventory without clearing it; what does not fit drops at their feet. */
    public void give(Player player) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < LAYOUT_SLOTS; i++) {
            if (slot(i) != null) {
                items.add(slot(i).clone());
            }
        }
        for (ItemStack piece : armor) {
            if (piece != null) {
                items.add(piece.clone());
            }
        }
        for (ItemStack overflow : player.getInventory().addItem(items.toArray(new ItemStack[0])).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), overflow);
        }
        player.updateInventory();
    }

    private static ItemStack copy(ItemStack item) {
        return item == null ? null : item.clone();
    }

    /** Every slot, storage then armour then off hand, with air for empty slots. */
    private ItemStack[] all() {
        ItemStack[] out = new ItemStack[STORAGE + 5];
        for (int i = 0; i < STORAGE; i++) {
            out[i] = contents[i] == null ? ItemStack.empty() : contents[i];
        }
        for (int i = 0; i < 4; i++) {
            out[STORAGE + i] = armor[i] == null ? ItemStack.empty() : armor[i];
        }
        out[STORAGE + 4] = offhand == null ? ItemStack.empty() : offhand;
        return out;
    }

    public byte[] toBytes() {
        return ItemStack.serializeItemsAsBytes(all());
    }

    public String toBase64() {
        return Base64.getEncoder().encodeToString(toBytes());
    }

    public static Kit fromBytes(byte[] bytes) {
        ItemStack[] all = ItemStack.deserializeItemsFromBytes(bytes);
        ItemStack[] contents = new ItemStack[STORAGE];
        ItemStack[] armor = new ItemStack[4];
        for (int i = 0; i < STORAGE && i < all.length; i++) {
            contents[i] = all[i];
        }
        for (int i = 0; i < 4 && STORAGE + i < all.length; i++) {
            armor[i] = all[STORAGE + i];
        }
        ItemStack offhand = all.length > STORAGE + 4 ? all[STORAGE + 4] : null;
        return new Kit(contents, armor, offhand);
    }

    public static Kit fromBase64(String base64) {
        return fromBytes(Base64.getDecoder().decode(base64));
    }

    /**
     * A digest of every item. Saved layouts carry the fingerprint of the kit they were made
     * for and are ignored once the kit changes.
     */
    public String fingerprint() {
        String cached = fingerprint;
        if (cached != null) {
            return cached;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(toBytes());
            StringBuilder hex = new StringBuilder(32);
            for (int i = 0; i < 16; i++) {
                hex.append(Character.forDigit((hash[i] >> 4) & 0xF, 16)).append(Character.forDigit(hash[i] & 0xF, 16));
            }
            cached = hex.toString();
            fingerprint = cached;
            return cached;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
