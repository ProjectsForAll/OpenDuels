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
 * The sender's saved match settings for the kit of a {@link DuelSetupMenu}: their default
 * for the kit and {@link SettingsPreset#MAX_SLOTS} numbered presets. Loading one sets it on
 * the duel being set up; saving stores that duel's current settings.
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

    private void drawDefault() {
        Rules current = setup.defaultRules();
        List<String> lore = new ArrayList<>();
        lore.add(setup.isCustomKit() ? "<white>Saved with your custom kit." : "<white>Used whenever you duel with this kit.");
        lore.add("");
        lore.addAll(describe(current));
        lore.add("");
        lore.add("<green>Left click: <white>use for this duel");
        lore.add("<aqua>Right click: <white>save this duel's settings");
        boolean savedRow = !setup.isCustomKit()
                && setup.profile().preset(setup.kitKey(), SettingsPreset.DEFAULT_SLOT) != null;
        if (savedRow) {
            lore.add("<red>Shift + right click: <white>back to the kit's own");
        }
        set(DEFAULT_BUTTON, EditorButtons.glint(Buttons.make(Material.NETHER_STAR, Buttons.title("<gold>", "Your Default"), lore),
                current.sameAs(setup.rules())), event -> {
            Player player = getPlayer();
            if (event.getClick() == ClickType.SHIFT_RIGHT) {
                if (!savedRow) {
                    EditorButtons.deny(player);
                    return;
                }
                EditorButtons.confirm(player);
                plugin.getProfiles().deletePreset(setup.profile(), setup.kitKey(), SettingsPreset.DEFAULT_SLOT);
                plugin.getMessages().send(player, "duel.default-reset");
                refresh();
            } else if (Click.right(event)) {
                if (!setup.saveDefault()) {
                    EditorButtons.deny(player);
                    return;
                }
                EditorButtons.confirm(player);
                plugin.getMessages().send(player, "duel.default-saved");
                refresh();
            } else {
                EditorButtons.click(player);
                setup.load(current);
                setup.open();
            }
        });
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
        List<String> lore = new ArrayList<>(describe(saved));
        lore.add("");
        lore.add("<green>Left click: <white>use for this duel");
        lore.add("<aqua>Right click: <white>overwrite with this duel's");
        lore.add("<red>Shift + right click: <white>delete");
        set(slot, EditorButtons.glint(Buttons.make(Material.PAPER, Buttons.title("<aqua>", "Preset " + number), lore),
                saved.sameAs(setup.rules())), event -> {
            Player player = getPlayer();
            if (event.getClick() == ClickType.SHIFT_RIGHT) {
                EditorButtons.confirm(player);
                plugin.getProfiles().deletePreset(profile, setup.kitKey(), number);
                plugin.getMessages().send(player, "duel.preset-deleted", "preset", number);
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
