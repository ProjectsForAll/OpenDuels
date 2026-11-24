package gg.drak.openduels.gui;

import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.KitEnchants;
import gg.drak.openduels.kit.KitItems;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.util.Text;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Potion effects every player gets when each round starts. Left click adds an effect or
 * raises its level, shift click cycles its duration, right click removes it.
 */
public final class PotionEffectsMenu extends PagedMenu<PotionEffectType> implements EditorScreen {
    private static final int MAX_AMPLIFIER = 4;
    private static final int[] DURATIONS = {600, 1200, 2400, 6000, 12000, PotionEffect.INFINITE_DURATION};

    private final Rules rules;
    private final Runnable changed;
    private final Runnable back;

    public PotionEffectsMenu(Player player, Rules rules, Runnable changed, Runnable back) {
        super(player, "Potion Effects", "<light_purple>", 6);
        this.rules = rules;
        this.changed = changed;
        this.back = back;
    }

    static String effectName(PotionEffectType type) {
        return Text.pretty(type.getKey().getKey());
    }

    private PotionEffect applied(PotionEffectType type) {
        for (PotionEffect effect : rules.getStartEffects()) {
            if (effect.getType().equals(type)) {
                return effect;
            }
        }
        return null;
    }

    private void put(PotionEffectType type, PotionEffect effect) {
        List<PotionEffect> effects = new ArrayList<>(rules.getStartEffects());
        effects.removeIf(existing -> existing.getType().equals(type));
        if (effect != null) {
            effects.add(effect);
        }
        rules.setStartEffects(effects);
        changed.run();
    }

    @Override
    protected List<PotionEffectType> entries() {
        List<PotionEffectType> out = new ArrayList<>();
        for (PotionEffectType type : RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)) {
            out.add(type);
        }
        out.sort(Comparator.comparing(type -> type.getKey().getKey()));
        return out;
    }

    @Override
    protected ItemStack render(PotionEffectType type) {
        PotionEffect effect = applied(type);
        List<String> lore = new ArrayList<>();
        if (effect != null) {
            lore.add(Buttons.line("<green>", "Level", KitEnchants.roman(effect.getAmplifier() + 1)));
            lore.add(Buttons.line("<green>", "Duration", KitItems.duration(effect.getDuration())));
            lore.add("");
            lore.add("<yellow>Left click to raise the level");
            lore.add("<yellow>Shift click to change the duration");
            lore.add("<red>Right click to remove");
        } else {
            lore.add("<yellow>Click to add");
        }
        ItemStack item = Buttons.make(Material.POTION, (effect != null ? "<green>" : "<white>") + Text.smallCaps(effectName(type)), lore);
        item.editMeta(PotionMeta.class, meta -> meta.setColor(type.getColor()));
        return EditorButtons.glint(item, effect != null);
    }

    @Override
    protected void click(PotionEffectType type, InventoryClickEvent event) {
        Player player = getPlayer();
        PotionEffect effect = applied(type);
        if (Click.right(event)) {
            if (effect == null) {
                EditorButtons.deny(player);
                return;
            }
            put(type, null);
        } else if (effect == null) {
            if (rules.getStartEffects().size() >= CustomKit.MAX_EFFECTS) {
                EditorButtons.deny(player);
                return;
            }
            put(type, new PotionEffect(type, PotionEffect.INFINITE_DURATION, 0, false, true));
        } else if (event.getClick().isShiftClick()) {
            put(type, new PotionEffect(type, nextDuration(effect.getDuration()), effect.getAmplifier(), false, true));
        } else {
            int amplifier = effect.getAmplifier() >= MAX_AMPLIFIER ? 0 : effect.getAmplifier() + 1;
            put(type, new PotionEffect(type, effect.getDuration(), amplifier, false, true));
        }
        EditorButtons.click(player);
        refresh();
    }

    private static int nextDuration(int current) {
        for (int i = 0; i < DURATIONS.length; i++) {
            if (DURATIONS[i] == current) {
                return DURATIONS[(i + 1) % DURATIONS.length];
            }
        }
        return DURATIONS[0];
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), EditorButtons.back("Back to the match settings"), Click.of(back));
    }
}
