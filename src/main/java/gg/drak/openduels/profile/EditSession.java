package gg.drak.openduels.profile;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * What a player in {@link ProfileState#EDITING} is working on.
 *
 * <p>A custom kit session holds the whole kit being built (36 storage items, armour, off
 * hand, name, icon and a working copy of the rules) until it is saved, so discarding leaves
 * the saved kit untouched. The editor menu shows and edits these arrays directly; the
 * player's real inventory stays empty.
 *
 * <p>Kit positions number every editable slot: {@code 0..35} storage (0-8 the hotbar),
 * {@code 36..39} armour as {@code getArmorContents} (boots first), {@code 40} the off hand.
 */
@Getter
public final class EditSession {
    private final Type type;
    /** The preset mode whose layout is being arranged ({@link Type#LAYOUT}). */
    private final Mode mode;
    /** The custom kit slot being built ({@link Type#CUSTOM}). */
    private final int slot;
    @Setter
    private String name;
    @Setter
    private Material icon;
    /** The working copy of the custom kit's rules. */
    @Setter
    private Rules rules;
    public static final int ARMOR_START = 36;
    public static final int OFFHAND = 40;
    public static final int NONE = -1;

    /** The kit's 36 storage slots, as {@code getStorageContents}. */
    private final ItemStack[] storage = new ItemStack[36];
    /** Boots, leggings, chestplate, helmet, as {@code getArmorContents}. */
    private final ItemStack[] armor = new ItemStack[4];
    @Setter
    private ItemStack offhand;
    /** The kit position the item on the player's cursor was picked up from, or {@link #NONE}. */
    @Setter
    private int heldFrom = NONE;
    /** The editor screen, kept so the player returns to the same category and page. */
    @Setter
    private Object editor;
    /** Set while the player is asked to type something in chat. */
    @Setter
    private Consumer<String> prompt;
    /** Set once the session is saved or discarded, so it ends only once. */
    @Setter
    private boolean finished;

    private EditSession(Type type, Mode mode, int slot, String name, Rules rules) {
        this.type = type;
        this.mode = mode;
        this.slot = slot;
        this.name = name;
        this.rules = rules;
    }

    public static EditSession layout(Mode mode) {
        return new EditSession(Type.LAYOUT, mode, 0, null, null);
    }

    /** A custom kit session for {@code slot}, starting from {@code existing} when there is one. */
    public static EditSession custom(int slot, CustomKit existing) {
        if (existing == null) {
            return new EditSession(Type.CUSTOM, null, slot, "Custom Kit #" + slot, CustomKit.defaultRules());
        }
        EditSession session = new EditSession(Type.CUSTOM, null, slot, existing.getName(), new Rules(existing.getRules()));
        session.icon = existing.getIcon();
        ItemStack[] pieces = existing.getKit().getArmor();
        for (int i = 0; i < 4; i++) {
            session.armor[i] = pieces[i] == null ? null : pieces[i].clone();
        }
        ItemStack offhand = existing.getKit().getOffhand();
        session.offhand = offhand == null ? null : offhand.clone();
        for (int i = 0; i < session.storage.length; i++) {
            ItemStack item = existing.getKit().slot(i);
            session.storage[i] = item == null ? null : item.clone();
        }
        return session;
    }

    /** The item at a kit position, or null. */
    public ItemStack get(int position) {
        if (position >= 0 && position < ARMOR_START) {
            return storage[position];
        }
        if (position >= ARMOR_START && position < OFFHAND) {
            return armor[position - ARMOR_START];
        }
        return position == OFFHAND ? offhand : null;
    }

    /** Puts {@code item} (null to clear) at a kit position. */
    public void put(int position, ItemStack item) {
        if (position >= 0 && position < ARMOR_START) {
            storage[position] = item;
        } else if (position >= ARMOR_START && position < OFFHAND) {
            armor[position - ARMOR_START] = item;
        } else if (position == OFFHAND) {
            offhand = item;
        }
    }

    /** Empties every storage, armour and off hand slot. */
    public void clearItems() {
        java.util.Arrays.fill(storage, null);
        java.util.Arrays.fill(armor, null);
        offhand = null;
        heldFrom = NONE;
    }

    public boolean isCustom() {
        return type == Type.CUSTOM;
    }

    public enum Type {
        LAYOUT,
        CUSTOM
    }
}
