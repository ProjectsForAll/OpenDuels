package gg.drak.openduels.arena.edit;

import gg.drak.openduels.gui.Buttons;
import java.util.List;
import lombok.experimental.UtilityClass;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;

/**
 * The arena editor's items, told apart by persistent data rather than name or material.
 *
 * <p>Two kinds of item exist:
 * <ul>
 *   <li><b>Session tools</b> carry {@link #TOOL_KEY}. They only exist in an arena editor's
 *   inventory and are removed wherever else they turn up
 *   ({@link gg.drak.openduels.profile.SurvivalGuard}).</li>
 *   <li><b>The standalone wand</b> carries {@link #WAND_KEY} only. It is handed out by the
 *   wand command into a survival inventory and stays there like any other item.</li>
 * </ul>
 */
@UtilityClass
public class ArenaTools {
    /** On every session tool; the value is the tool id. */
    public static final NamespacedKey TOOL_KEY = new NamespacedKey("openduels", "arena-edit-tool");
    /** On the standalone selection wand only. */
    public static final NamespacedKey WAND_KEY = new NamespacedKey("openduels", "arena-wand");
    /** The point setter's current target. */
    public static final NamespacedKey POINT_KEY = new NamespacedKey("openduels", "arena-edit-point");

    public static final String WAND = "wand";
    public static final String POINTS = "points";
    public static final String CLEAN = "clean";
    public static final String RESTORE = "restore";
    public static final String MENU = "menu";

    public static final int WAND_SLOT = 0;
    public static final int POINTS_SLOT = 1;
    public static final int CLEAN_SLOT = 7;
    public static final int MENU_SLOT = 8;

    // ---- identification -----------------------------------------------------------------

    /** The session tool id of {@code item}, or null when it is not a session tool. */
    public static String tool(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(TOOL_KEY, PersistentDataType.STRING);
    }

    public static boolean isSessionTool(ItemStack item) {
        return tool(item) != null;
    }

    public static boolean isStandaloneWand(ItemStack item) {
        return item != null && !item.getType().isAir() && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(WAND_KEY, PersistentDataType.BYTE);
    }

    /** Either wand: the session wand or the standalone one. */
    public static boolean isWand(ItemStack item) {
        return WAND.equals(tool(item)) || isStandaloneWand(item);
    }

    public static String pointOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        return item.getItemMeta().getPersistentDataContainer().get(POINT_KEY, PersistentDataType.STRING);
    }

    // ---- creation -----------------------------------------------------------------------

    private static ItemStack tool(Material material, String id, String name, List<String> lore) {
        ItemStack stack = Buttons.make(material, name, lore);
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(TOOL_KEY, PersistentDataType.STRING, id));
        return stack;
    }

    private static List<String> wandLore() {
        return List.of(
                "<white>Left click a block: <aqua>position 1",
                "<white>Right click a block: <aqua>position 2",
                "<white>Sneak + right click air: <aqua>regions menu",
                "",
                "<gray>Apply the selection from the regions menu");
    }

    public static ItemStack sessionWand() {
        return tool(Material.GOLDEN_AXE, WAND, Buttons.title("<gold>", "Selection Wand"), wandLore());
    }

    /** The wand given outside an edit session; survival keeps it like any other item. */
    public static ItemStack standaloneWand() {
        ItemStack stack = Buttons.make(Material.GOLDEN_AXE, Buttons.title("<gold>", "Arena Wand"), wandLore());
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(WAND_KEY, PersistentDataType.BYTE, (byte) 1));
        return stack;
    }

    public static ItemStack pointSetter(String point) {
        ItemStack stack = tool(Material.TOTEM_OF_UNDYING, POINTS, Buttons.title("<green>", "Point Setter [" + point + "]"), List.of(
                "<white>Right click: <green>set " + point + " here",
                "<white>Left click: <green>teleport to " + point,
                "<white>Sneak + right click: <green>next point",
                "<white>Sneak + left click: <green>previous point"));
        stack.editMeta(meta -> meta.getPersistentDataContainer().set(POINT_KEY, PersistentDataType.STRING, point));
        return stack;
    }

    public static ItemStack cleanToggle() {
        return tool(Material.NAME_TAG, CLEAN, Buttons.title("<yellow>", "Clean Build Mode"), List.of(
                "<white>Click: <yellow>put the tools away",
                "<gray>Frees your hotbar for building"));
    }

    public static ItemStack restoreTools() {
        return tool(Material.BUNDLE, RESTORE, Buttons.title("<yellow>", "Bring Back Tools"), List.of(
                "<white>Click: <yellow>leave clean build mode"));
    }

    public static ItemStack menu() {
        return tool(Material.NETHER_STAR, MENU, Buttons.title("<aqua>", "Arena Editor"), List.of(
                "<white>Click: <aqua>open the editor menu",
                "<gray>Settings, types, save and exit"));
    }

    // ---- hotbar -------------------------------------------------------------------------

    /** Puts every tool in its slot, moving whatever was there to a free slot. */
    public static void giveAll(Player player, String point) {
        PlayerInventory inventory = player.getInventory();
        removeAll(player);
        place(inventory, WAND_SLOT, sessionWand());
        place(inventory, POINTS_SLOT, pointSetter(point));
        place(inventory, CLEAN_SLOT, cleanToggle());
        place(inventory, MENU_SLOT, menu());
        player.updateInventory();
    }

    /** Clean build mode: only the item that brings the tools back stays. */
    public static void stow(Player player) {
        removeAll(player);
        place(player.getInventory(), MENU_SLOT, restoreTools());
        player.updateInventory();
    }

    /**
     * Places {@code item} at {@code slot}. Anything already there moves to a free slot; with
     * no free slot it is discarded, which only ever loses creative building blocks.
     */
    private static void place(PlayerInventory inventory, int slot, ItemStack item) {
        ItemStack existing = inventory.getItem(slot);
        inventory.setItem(slot, item);
        if (existing != null && !existing.getType().isAir()) {
            inventory.addItem(existing);
        }
    }

    /** Points every point setter in the player's inventory at {@code point}. */
    public static void retarget(Player player, String point) {
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (POINTS.equals(tool(contents[i]))) {
                inventory.setItem(i, pointSetter(point));
            }
        }
    }

    /** Removes every session tool from the player's inventory and cursor. Returns how many stacks went. */
    public static int removeAll(Player player) {
        int removed = 0;
        PlayerInventory inventory = player.getInventory();
        ItemStack[] contents = inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isSessionTool(contents[i])) {
                inventory.setItem(i, null);
                removed++;
            }
        }
        if (isSessionTool(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
            removed++;
        }
        return removed;
    }
}
