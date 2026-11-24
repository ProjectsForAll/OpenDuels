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
 * <p>A custom kit session keeps the kit's 36 storage items in the player's real inventory,
 * where they can be arranged by hand. Everything else (armour, off hand, name, icon and a
 * working copy of the rules) lives here until the kit is saved, so discarding leaves the
 * saved kit untouched.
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
    /** Boots, leggings, chestplate, helmet, as {@code getArmorContents}. */
    private final ItemStack[] armor = new ItemStack[4];
    @Setter
    private ItemStack offhand;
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
        return session;
    }

    public boolean isCustom() {
        return type == Type.CUSTOM;
    }

    public enum Type {
        LAYOUT,
        CUSTOM
    }
}
