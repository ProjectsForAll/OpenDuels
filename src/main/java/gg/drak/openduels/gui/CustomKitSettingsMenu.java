package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitSetting;
import gg.drak.openduels.mode.Rules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * Match settings: toggles flip on click, numbers open their own editor, and the potion button
 * sets effects given at the start of each round. {@code changed} runs after every change;
 * inside the kit editor it does nothing, since the kit is saved when the editor closes.
 *
 * <p>The same menu sets up a duel request (over the request's own copy of the rules, limited
 * to the settings its mode can change) and, read-only, shows the challenged player what they
 * are accepting.
 */
public final class CustomKitSettingsMenu extends PagedMenu<KitSetting> implements EditorScreen {
    private final Rules rules;
    private final Runnable changed;
    private final Runnable back;
    private final List<KitSetting> settings;
    private final boolean readOnly;

    public CustomKitSettingsMenu(Player player, Rules rules, Runnable changed, Runnable back) {
        this(player, rules, changed, back, Arrays.asList(KitSetting.values()), false);
    }

    public CustomKitSettingsMenu(Player player, Rules rules, Runnable changed, Runnable back,
                                 List<KitSetting> settings, boolean readOnly) {
        super(player, "Match Settings", "<light_purple>", 6);
        this.rules = rules;
        this.changed = changed;
        this.back = back;
        this.settings = new ArrayList<>(settings);
        this.readOnly = readOnly;
    }

    /** A view of {@code rules} that changes nothing. */
    public static CustomKitSettingsMenu view(Player player, Rules rules, List<KitSetting> settings, Runnable back) {
        return new CustomKitSettingsMenu(player, rules, () -> { }, back, settings, true);
    }

    @Override
    protected List<KitSetting> entries() {
        return settings;
    }

    @Override
    protected ItemStack render(KitSetting setting) {
        int value = setting.get(rules);
        if (setting.isToggle()) {
            boolean on = value != 0;
            List<String> lore = Buttons.lore(Buttons.line(on ? "<green>" : "<red>", "Currently", setting.format(value)));
            if (!readOnly) {
                lore.add("");
                lore.add("<yellow>Click to toggle");
            }
            return EditorButtons.glint(Buttons.make(setting.getIcon(), Buttons.title(on ? "<green>" : "<red>", setting.getLabel()), lore), on);
        }
        List<String> lore = Buttons.lore(Buttons.line("<yellow>", "Value", setting.format(value)));
        if (!readOnly) {
            lore.add("");
            lore.add("<yellow>Click to change");
        }
        return Buttons.make(setting.getIcon(), Buttons.title("<yellow>", setting.getLabel()), lore);
    }

    @Override
    protected void click(KitSetting setting, InventoryClickEvent event) {
        if (readOnly) {
            return;
        }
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
        List<String> lore = Buttons.lore(Buttons.line("<light_purple>", "Active", rules.getStartEffects().size()), "",
                "<white>Given to both players", "<white>when each round starts.");
        if (readOnly) {
            if (!rules.getStartEffects().isEmpty()) {
                lore.add("");
                for (PotionEffect effect : rules.getStartEffects()) {
                    lore.add("<light_purple>" + PotionEffectsMenu.effectName(effect.getType()) + " " + (effect.getAmplifier() + 1));
                }
            }
            set(4, Buttons.make(Material.BREWING_STAND, Buttons.title("<light_purple>", "Potion Effects"), lore));
            set(bottomCentre(), EditorButtons.back("Back to the duel"), Click.of(back));
            return;
        }
        lore.add("");
        lore.add("<yellow>Click to edit");
        set(4, Buttons.make(Material.BREWING_STAND, Buttons.title("<light_purple>", "Potion Effects"), lore), Click.of(() -> {
            EditorButtons.click(getPlayer());
            new PotionEffectsMenu(getPlayer(), rules, changed, this::open).open();
        }));
        set(bottomCentre(), EditorButtons.back("Done with the match settings"), Click.of(back));
    }
}
