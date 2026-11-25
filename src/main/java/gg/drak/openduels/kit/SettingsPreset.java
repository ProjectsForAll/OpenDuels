package gg.drak.openduels.kit;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import java.util.UUID;
import lombok.Getter;

/**
 * Match settings a player saved for one kit: one of {@link #MAX_SLOTS} numbered presets, or
 * the row in slot {@link #DEFAULT_SLOT} that names which of them is the player's default.
 *
 * <p>The settings are kept in their stored text form and only become {@link Rules} over a
 * mode's own rules ({@link #applyTo}), so settings the text does not carry (a mode's hits to
 * win, its respawn time) always come from the mode.
 */
@Getter
public final class SettingsPreset {
    /**
     * The row naming the player's default preset for the kit, its rules text being
     * {@link #DEFAULT_PREFIX} and the preset number. With no such row the default is the
     * server's: the kit's own rules.
     */
    public static final int DEFAULT_SLOT = 0;
    private static final String DEFAULT_PREFIX = "default-preset=";
    /** Numbered presets each kit can hold, slots 1 to this. */
    public static final int MAX_SLOTS = 10;

    private final UUID owner;
    /** {@link #keyOf}: a mode id, or {@code custom:<slot>} for a custom kit. */
    private final String kit;
    private final int slot;
    /** {@link Rules#serialize()} output. */
    private final String rules;
    /** {@link CustomKit#writeEffects} output. */
    private final String effects;

    public SettingsPreset(UUID owner, String kit, int slot, String rules, String effects) {
        this.owner = owner;
        this.kit = kit;
        this.slot = slot;
        this.rules = rules == null ? "" : rules;
        this.effects = effects == null ? "" : effects;
    }

    public static SettingsPreset of(UUID owner, String kit, int slot, Rules rules) {
        return new SettingsPreset(owner, kit, slot, rules.serialize(), CustomKit.writeEffects(rules.getStartEffects()));
    }

    /** The {@link #DEFAULT_SLOT} row making preset {@code number} the default for {@code kit}. */
    public static SettingsPreset defaultPointer(UUID owner, String kit, int number) {
        return new SettingsPreset(owner, kit, DEFAULT_SLOT, DEFAULT_PREFIX + number, "");
    }

    /**
     * The preset number a {@link #DEFAULT_SLOT} row names, or -1 for any other row, including
     * one holding settings of its own rather than a preset number.
     */
    public int defaultPreset() {
        if (slot != DEFAULT_SLOT || !rules.startsWith(DEFAULT_PREFIX)) {
            return -1;
        }
        try {
            int number = Integer.parseInt(rules.substring(DEFAULT_PREFIX.length()).trim());
            return number > DEFAULT_SLOT && number <= MAX_SLOTS ? number : -1;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    public static boolean validSlot(int slot) {
        return slot >= DEFAULT_SLOT && slot <= MAX_SLOTS;
    }

    /** The preset key for a mode, or for a custom kit when {@code customKit} is set. */
    public static String keyOf(Mode mode, CustomKit customKit) {
        return customKit != null ? customKitKey(customKit.getSlot()) : mode.getId();
    }

    public static String customKitKey(int slot) {
        return Mode.CUSTOM_ID + ":" + slot;
    }

    /** These settings over a copy of {@code base}. */
    public Rules applyTo(Rules base) {
        Rules out = Rules.parse(rules, base);
        out.setStartEffects(CustomKit.parseEffects(effects));
        return out;
    }
}
