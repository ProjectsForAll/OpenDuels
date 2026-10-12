package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.Profile;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** The match rules of one custom kit. Every change is saved at once. */
public final class CustomKitSettingsMenu extends Menu {
    private final CustomKit kit;

    public CustomKitSettingsMenu(Player player, CustomKit kit) {
        super(player, "Kit Rules", "<green>", 5);
        this.kit = kit;
    }

    @Override
    protected void draw() {
        Rules rules = kit.getRules();
        toggle(10, Material.DIAMOND_PICKAXE, "Break Blocks", rules.isBreakBlocks(), rules::setBreakBlocks);
        toggle(11, Material.BRICKS, "Place Blocks", rules.isPlaceBlocks(), rules::setPlaceBlocks);
        toggle(12, Material.FEATHER, "Fall Damage", rules.isFallDamage(), rules::setFallDamage);
        toggle(13, Material.GOLDEN_APPLE, "Natural Regen", rules.isNaturalRegen(), rules::setNaturalRegen);
        toggle(14, Material.COOKED_BEEF, "Hunger", rules.isHunger(), rules::setHunger);
        toggle(15, Material.HOPPER, "Item Drops", rules.isDropItems(), rules::setDropItems);
        toggle(16, Material.ICE, "Countdown Freeze", rules.isCountdownFreeze(), rules::setCountdownFreeze);

        number(19, Material.REPEATER, "Rounds", rules.getRounds(), 1, 15, 2, rules::setRounds,
                value -> "Best of " + value);
        number(20, Material.WOODEN_SWORD, "Hit Delay", rules.getHitDelay(), 0, 40, 1, rules::setHitDelay,
                value -> value + " ticks");
        number(21, Material.RED_DYE, "Max Health", rules.getMaxHealth(), 2, 100, 2, rules::setMaxHealth,
                value -> (value / 2.0) + " hearts");
        number(22, Material.CLOCK, "Countdown", rules.getCountdownSeconds(), 0, 30, 1, rules::setCountdownSeconds,
                value -> value + " seconds");
        number(23, Material.RECOVERY_COMPASS, "Time Limit", rules.getTimeLimitSeconds() / 60, 0, 60, 1,
                value -> rules.setTimeLimitSeconds(value * 60), value -> value == 0 ? "None" : value + " minutes");

        set(bottomCentre(), Buttons.back(), Click.of(() -> new CustomKitsMenu(getPlayer()).open()));
    }

    private void toggle(int slot, Material icon, String name, boolean value, Consumer<Boolean> setter) {
        set(slot, Buttons.make(icon, Buttons.title(value ? "<green>" : "<red>", name),
                Buttons.line(value ? "<green>" : "<red>", "Enabled", value ? "Yes" : "No"),
                "",
                "<white>Click to toggle"), Click.of(() -> {
            setter.accept(!value);
            save();
        }));
    }

    private void number(int slot, Material icon, String name, int value, int min, int max, int step,
                        Consumer<Integer> setter, Function<Integer, String> format) {
        set(slot, Buttons.make(icon, Buttons.title("<yellow>", name),
                Buttons.line("<yellow>", "Value", format.apply(value)),
                "",
                "<white>Left click to raise",
                "<white>Right click to lower"), event -> change(event, value, min, max, step, setter));
    }

    private void change(InventoryClickEvent event, int value, int min, int max, int step, Consumer<Integer> setter) {
        int next = Click.right(event) ? value - step : value + step;
        setter.accept(Math.max(min, Math.min(max, next)));
        save();
    }

    private void save() {
        Profile profile = plugin.getProfiles().get(getPlayer());
        if (profile != null) {
            plugin.getProfiles().saveCustomKit(profile, kit);
        }
        refresh();
    }
}
