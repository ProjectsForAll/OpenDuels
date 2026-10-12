package gg.drak.openduels.profile;

import gg.drak.openduels.mode.Mode;
import lombok.Getter;

/** What a player in {@link ProfileState#EDITING} is working on. */
@Getter
public final class EditSession {
    private final Type type;
    /** The preset mode whose layout is being arranged ({@link Type#LAYOUT}). */
    private final Mode mode;
    /** The custom kit slot being built ({@link Type#CUSTOM}). */
    private final int slot;
    private final String name;

    private EditSession(Type type, Mode mode, int slot, String name) {
        this.type = type;
        this.mode = mode;
        this.slot = slot;
        this.name = name;
    }

    public static EditSession layout(Mode mode) {
        return new EditSession(Type.LAYOUT, mode, 0, null);
    }

    public static EditSession custom(int slot, String name) {
        return new EditSession(Type.CUSTOM, null, slot, name);
    }

    public enum Type {
        LAYOUT,
        CUSTOM
    }
}
