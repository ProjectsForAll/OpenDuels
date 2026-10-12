package gg.drak.openduels.kit;

import java.util.Arrays;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * A player's arrangement of a preset kit: for each of the 37 layout slots (storage and
 * off hand), the kit slot whose item goes there, or {@code -1} for empty.
 *
 * <p>A layout only ever moves the kit's own items, so it can never add, duplicate or drop
 * anything. It is tied to the kit {@link #getFingerprint() fingerprint} it was built from.
 */
public final class Layout {
    private final int[] sources;
    private final String fingerprint;

    public Layout(int[] sources, String fingerprint) {
        this.sources = Arrays.copyOf(sources, Kit.LAYOUT_SLOTS);
        this.fingerprint = fingerprint;
    }

    public int source(int target) {
        return sources[target];
    }

    public String getFingerprint() {
        return fingerprint;
    }

    /** Whether this layout was built for {@code kit} as it is now. */
    public boolean fits(Kit kit) {
        return fingerprint != null && fingerprint.equals(kit.fingerprint());
    }

    /**
     * Reads how the player has arranged {@code kit} in their inventory. Returns null when
     * the inventory holds anything other than exactly the kit's items.
     */
    public static Layout capture(Player player, Kit kit) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] current = new ItemStack[Kit.LAYOUT_SLOTS];
        ItemStack[] storage = inventory.getStorageContents();
        for (int i = 0; i < Kit.STORAGE; i++) {
            current[i] = empty(storage[i]) ? null : storage[i];
        }
        current[Kit.OFFHAND] = empty(inventory.getItemInOffHand()) ? null : inventory.getItemInOffHand();
        if (!empty(player.getItemOnCursor())) {
            return null;
        }

        boolean[] used = new boolean[Kit.LAYOUT_SLOTS];
        int[] sources = new int[Kit.LAYOUT_SLOTS];
        Arrays.fill(sources, -1);
        for (int target = 0; target < Kit.LAYOUT_SLOTS; target++) {
            ItemStack item = current[target];
            if (item == null) {
                continue;
            }
            int match = -1;
            // Prefer the slot the item started in, so identical stacks keep stable indexes.
            if (!used[target] && same(kit.slot(target), item)) {
                match = target;
            } else {
                for (int source = 0; source < Kit.LAYOUT_SLOTS; source++) {
                    if (!used[source] && same(kit.slot(source), item)) {
                        match = source;
                        break;
                    }
                }
            }
            if (match < 0) {
                return null;
            }
            used[match] = true;
            sources[target] = match;
        }
        for (int source = 0; source < Kit.LAYOUT_SLOTS; source++) {
            if (kit.slot(source) != null && !used[source]) {
                return null;
            }
        }
        return new Layout(sources, kit.fingerprint());
    }

    private static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    private static boolean same(ItemStack kitItem, ItemStack item) {
        return kitItem != null && kitItem.getAmount() == item.getAmount() && kitItem.isSimilar(item);
    }

    /** {@code "3,0,-1,..."}, the stored form. */
    public String serialize() {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < sources.length; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(sources[i]);
        }
        return out.toString();
    }

    public static Layout parse(String text, String fingerprint) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] parts = text.split(",");
        if (parts.length != Kit.LAYOUT_SLOTS) {
            return null;
        }
        int[] sources = new int[Kit.LAYOUT_SLOTS];
        boolean[] seen = new boolean[Kit.LAYOUT_SLOTS];
        try {
            for (int i = 0; i < parts.length; i++) {
                sources[i] = Integer.parseInt(parts[i].trim());
                if (sources[i] < -1 || sources[i] >= Kit.LAYOUT_SLOTS) {
                    return null;
                }
                // A source used twice would duplicate that item.
                if (sources[i] >= 0) {
                    if (seen[sources[i]]) {
                        return null;
                    }
                    seen[sources[i]] = true;
                }
            }
        } catch (NumberFormatException exception) {
            return null;
        }
        return new Layout(sources, fingerprint);
    }
}
