package gg.drak.openduels.gui;

import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/**
 * The match settings for the kit of a {@link DuelSetupMenu}: the server's default and the
 * sender's {@link SettingsPreset#MAX_SLOTS} numbered presets, one of which they can make
 * their default. Loading one sets it on the duel being set up; saving stores that duel's
 * current settings.
 */
public final class DuelPresetsMenu extends Menu {
    /** Preset slots 1 to 10, five to a row. */
    private static final int[] PRESET_SLOTS = {20, 21, 22, 23, 24, 29, 30, 31, 32, 33};
    private static final int DEFAULT_BUTTON = 13;

    private final DuelSetupMenu setup;

    public DuelPresetsMenu(Player player, DuelSetupMenu setup) {
        super(player, "Saved Settings", "<aqua>", 5);
        this.setup = setup;
    }

    @Override
    protected void draw() {
        Profile profile = setup.profile();
        if (profile == null) {
            set(bottomCentre(), Buttons.back(), Click.of(setup::open));
            return;
        }
        drawDefault();
        for (int i = 0; i < PRESET_SLOTS.length; i++) {
            drawPreset(profile, i + 1, PRESET_SLOTS[i]);
        }
        set(bottomCentre(), Buttons.back(), Click.of(setup::open));
    }

    /** The server's default for the kit, its own rules; used for every duel unless a preset is the default. */
    private void drawDefault() {
        Rules server = setup.serverDefault();
        List<String> lore = new ArrayList<>();
        lore.add(setup.isCustomKit() ? "<white>The settings saved with your kit." : "<white>The kit's own settings.");
        lore.add(setup.defaultNumber() < 0
                ? "<green>Your default for this kit."
                : "<gray>Your default is preset <white>" + setup.defaultNumber() + "<gray>.");
        lore.add("");
        lore.addAll(describe(server));
        lore.add("");
        lore.add("<green>Click: <white>use for this duel");
        set(DEFAULT_BUTTON, EditorButtons.glint(Buttons.make(Material.NETHER_STAR, Buttons.title("<gold>", "Server Default"), lore),
                server.sameAs(setup.rules())), Click.of(() -> {
            EditorButtons.click(getPlayer());
            setup.load(server);
            setup.open();
        }));
    }

    private void drawPreset(Profile profile, int number, int slot) {
        SettingsPreset preset = profile.preset(setup.kitKey(), number);
        if (preset == null) {
            set(slot, Buttons.make(Material.GRAY_DYE, Buttons.title("<gray>", "Preset " + number),
                    "<white>Empty.",
                    "",
                    "<aqua>Click: <white>save this duel's settings"), Click.of(() -> {
                save(profile, number);
            }));
            return;
        }
        Rules saved = setup.fromPreset(preset);
        boolean isDefault = setup.defaultNumber() == number;
        List<String> lore = new ArrayList<>();
        if (isDefault) {
            lore.add("<green>Your default for this kit.");
            lore.add("");
        }
        lore.addAll(describe(saved));
        lore.add("");
        lore.add("<green>Left click: <white>use for this duel");
        lore.add(isDefault
                ? "<gold>Shift + left click: <white>back to the server default"
                : "<gold>Shift + left click: <white>make your default");
        lore.add("<aqua>Right click: <white>overwrite with this duel's");
        lore.add("<red>Shift + right click: <white>delete");
        set(slot, EditorButtons.glint(Buttons.make(isDefault ? Material.ENCHANTED_BOOK : Material.PAPER,
                Buttons.title(isDefault ? "<green>" : "<aqua>", "Preset " + number), lore),
                saved.sameAs(setup.rules())), event -> {
            Player player = getPlayer();
            if (event.getClick() == ClickType.SHIFT_RIGHT) {
                EditorButtons.confirm(player);
                if (isDefault) {
                    plugin.getProfiles().deletePreset(profile, setup.kitKey(), SettingsPreset.DEFAULT_SLOT);
                }
                plugin.getProfiles().deletePreset(profile, setup.kitKey(), number);
                plugin.getMessages().send(player, "duel.preset-deleted", "preset", number);
                refresh();
            } else if (event.getClick() == ClickType.SHIFT_LEFT) {
                EditorButtons.confirm(player);
                if (setup.toggleDefault(number)) {
                    plugin.getMessages().send(player, "duel.default-set", "preset", number);
                } else {
                    plugin.getMessages().send(player, "duel.default-reset");
                }
                refresh();
            } else if (Click.right(event)) {
                save(profile, number);
            } else {
                EditorButtons.click(player);
                setup.load(saved);
                setup.open();
            }
        });
    }

    private void save(Profile profile, int number) {
        EditorButtons.confirm(getPlayer());
        plugin.getProfiles().savePreset(profile, SettingsPreset.of(profile.getUuid(), setup.kitKey(), number, setup.rules()));
        plugin.getMessages().send(getPlayer(), "duel.preset-saved", "preset", number);
        refresh();
    }

    /** Rounds and every setting that differs from the kit's own, for lore. */
    private List<String> describe(Rules rules) {
        List<String> out = new ArrayList<>();
        out.add(Buttons.line("<gold>", "Rounds", "Best of " + rules.getRounds()));
        List<String> changed = DuelSetupMenu.changes(setup.mode(), rules);
        out.add(Buttons.line("<gold>", "Settings", changed.isEmpty() ? "Kit default" : changed.size() + " changed"));
        out.addAll(changed);
        return out;
    }
}
