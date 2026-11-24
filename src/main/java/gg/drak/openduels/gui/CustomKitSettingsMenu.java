package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitSetting;
import gg.drak.openduels.mode.Rules;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * The match settings of a custom kit: toggles flip on click, numbers open their own editor,
 * and the potion button sets effects given at the start of each round. {@code changed} runs
 * after every change; inside the kit editor it does nothing, since the kit is saved when the
 * editor closes.
 */
public final class CustomKitSettingsMenu extends PagedMenu<KitSetting> implements EditorScreen {
    private final Rules rules;
    private final Runnable changed;
    private final Runnable back;

    public CustomKitSettingsMenu(Player player, Rules rules, Runnable changed, Runnable back) {
        super(player, "Match Settings", "<light_purple>", 6);
        this.rules = rules;
        this.changed = changed;
        this.back = back;
    }

    @Override
    protected List<KitSetting> entries() {
        return Arrays.asList(KitSetting.values());
    }

    @Override
    protected ItemStack render(KitSetting setting) {
        int value = setting.get(rules);
        if (setting.isToggle()) {
            boolean on = value != 0;
            return EditorButtons.glint(Buttons.make(setting.getIcon(), Buttons.title(on ? "<green>" : "<red>", setting.getLabel()),
                    Buttons.line(on ? "<green>" : "<red>", "Currently", setting.format(value)), "", "<yellow>Click to toggle"), on);
        }
        return Buttons.make(setting.getIcon(), Buttons.title("<yellow>", setting.getLabel()),
                Buttons.line("<yellow>", "Value", setting.format(value)), "", "<yellow>Click to change");
    }

    @Override
    protected void click(KitSetting setting, InventoryClickEvent event) {
        EditorButtons.click(getPlayer());
        if (setting.isToggle()) {
            setting.set(rules, setting.isOn(rules) ? 0 : 1);
            changed.run();
            refresh();
        } else {
            new NumberSettingMenu(getPlayer(), rules, setting, changed, this::open).open();
        }
    }

    @Override
    protected void chrome() {
        int effects = rules.getStartEffects().size();
        set(4, Buttons.make(Material.BREWING_STAND, Buttons.title("<light_purple>", "Potion Effects"),
                Buttons.line("<light_purple>", "Active", effects), "", "<white>Given to both players", "<white>when each round starts.",
                "", "<yellow>Click to edit"), Click.of(() -> {
            EditorButtons.click(getPlayer());
            new PotionEffectsMenu(getPlayer(), rules, changed, this::open).open();
        }));
        set(bottomCentre(), EditorButtons.back("Done with the match settings"), Click.of(back));
    }
}
