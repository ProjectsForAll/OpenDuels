package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitSetting;
import gg.drak.openduels.mode.Rules;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Steps one number setting of a custom kit up or down by its small, medium and large steps. */
public final class NumberSettingMenu extends Menu implements EditorScreen {
    private final Rules rules;
    private final KitSetting setting;
    private final Runnable changed;
    private final Runnable back;

    public NumberSettingMenu(Player player, Rules rules, KitSetting setting, Runnable changed, Runnable back) {
        super(player, setting.getLabel(), "<light_purple>", 3);
        this.rules = rules;
        this.setting = setting;
        this.changed = changed;
        this.back = back;
    }

    @Override
    protected void draw() {
        int value = setting.get(rules);
        int[] steps = setting.getSteps();
        int[] deltas = {-steps[2], -steps[1], -steps[0], 0, steps[0], steps[1], steps[2]};
        for (int i = 0; i < deltas.length; i++) {
            int delta = deltas[i];
            int slot = 10 + i;
            if (delta == 0) {
                set(slot, Buttons.make(setting.getIcon(), Buttons.title("<light_purple>", setting.getLabel()),
                        Buttons.line("<yellow>", "Value", setting.format(value)),
                        Buttons.line("<gray>", "Range", setting.format(setting.getMin()) + " to " + setting.format(setting.getMax()))));
                continue;
            }
            int next = Math.max(setting.getMin(), Math.min(setting.getMax(), value + delta));
            set(slot, EditorButtons.adjust(delta, next != value, (delta > 0 ? "+" : "") + delta), Click.of(() -> {
                if (next == value) {
                    EditorButtons.deny(getPlayer());
                    return;
                }
                EditorButtons.click(getPlayer());
                setting.set(rules, next);
                changed.run();
                refresh();
            }));
        }
        set(22, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Done"), "<white>Back to the match settings"), Click.of(back));
    }
}
