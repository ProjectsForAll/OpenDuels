package gg.drak.openduels.gui;

import gg.drak.openduels.kit.KitItems;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/**
 * Changes how long each effect of a potion lasts: pick an effect, then step its duration
 * or choose a preset.
 */
public final class PotionDurationMenu extends Menu implements EditorScreen {
    private static final int[] STEPS = {-1200, -600, -200, 0, 200, 600, 1200};
    private static final String[] STEP_LABELS = {"-60s", "-30s", "-10s", "", "+10s", "+30s", "+60s"};
    private static final int[] PRESETS = {200, 600, 1200, 2400, 3600, 6000, 9600};

    private ItemStack item;
    private final Consumer<ItemStack> done;
    private final Runnable back;
    private int selected;
    private int duration;

    public PotionDurationMenu(Player player, ItemStack item, Consumer<ItemStack> done, Runnable back) {
        super(player, "Edit Potion Duration", "<dark_aqua>", 5);
        this.item = item.clone();
        this.done = done;
        this.back = back;
        List<PotionEffect> effects = KitItems.potionEffects(item);
        this.duration = effects.isEmpty() ? 600 : Math.max(20, effects.get(0).getDuration());
    }

    @Override
    protected void draw() {
        Player player = getPlayer();
        List<PotionEffect> effects = KitItems.potionEffects(item);
        set(36, EditorButtons.back("Go back without changing it"), Click.of(back));
        if (effects.isEmpty()) {
            set(22, Buttons.make(Material.GLASS_BOTTLE, Buttons.title("<red>", "No Effects"), "<white>This potion has no effects to change"));
            return;
        }
        selected = Math.max(0, Math.min(selected, effects.size() - 1));
        for (int i = 0; i < effects.size() && i < 7; i++) {
            PotionEffect effect = effects.get(i);
            int index = i;
            boolean active = i == selected;
            ItemStack button = Buttons.make(active ? Material.POTION : Material.GLASS_BOTTLE,
                    (active ? "<green>" : "<white>") + PotionEffectsMenu.effectName(effect.getType()),
                    List.of(Buttons.line("<yellow>", "Duration", KitItems.duration(active ? duration : effect.getDuration())),
                            "", active ? "<green>Selected" : "<yellow>Click to select"));
            set(10 + i, EditorButtons.glint(button, active), Click.of(() -> {
                EditorButtons.click(player);
                selected = index;
                duration = Math.max(20, effects.get(index).getDuration());
                refresh();
            }));
        }
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            int slot = 19 + i;
            if (step == 0) {
                ItemStack preview = item.clone();
                set(slot, EditorButtons.show(preview, List.of(Buttons.line("<yellow>", "Duration", KitItems.duration(duration)))));
                continue;
            }
            int next = Math.max(20, duration + step);
            set(slot, EditorButtons.adjust(step, next != duration, STEP_LABELS[i]), Click.of(() -> {
                if (next == duration) {
                    EditorButtons.deny(player);
                    return;
                }
                EditorButtons.click(player);
                duration = next;
                refresh();
            }));
        }
        for (int i = 0; i < PRESETS.length; i++) {
            int ticks = PRESETS[i];
            boolean current = ticks == duration;
            set(28 + i, EditorButtons.glint(Buttons.make(Material.CLOCK, (current ? "<green>" : "<white>") + KitItems.duration(ticks),
                    "<yellow>Click to use this duration"), current), Click.of(() -> {
                EditorButtons.click(player);
                duration = ticks;
                refresh();
            }));
        }
        PotionEffect target = effects.get(selected);
        set(40, Buttons.make(Material.LIME_DYE, Buttons.title("<green>", "Confirm"),
                "<white>Set " + PotionEffectsMenu.effectName(target.getType()) + " to " + KitItems.duration(duration)), Click.of(() -> {
            EditorButtons.confirm(player);
            item = KitItems.withDuration(item, target, duration);
            done.accept(item.clone());
        }));
    }
}
