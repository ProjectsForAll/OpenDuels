package gg.drak.openduels.gui;

import gg.drak.openduels.duel.DuelService;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.KitSetting;
import gg.drak.openduels.kit.SettingsPreset;
import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import gg.drak.openduels.profile.Profile;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Sets up a duel request once its kit is picked: the rounds, every other match setting the
 * kit allows, the sender's saved presets, then Send. The request's rules are this menu's own
 * copy, starting from the sender's default for the kit ({@link SettingsPreset#DEFAULT_SLOT}
 * for a preset kit, the kit's own rules for a custom kit), so only saving a default or a
 * preset in {@link DuelPresetsMenu} changes anything stored.
 */
public final class DuelSetupMenu extends Menu {
    /** Settings current-inventory duels keep off: copied inventories never leave the players. */
    private static final Set<KitSetting> INVENTORY_LOCKED = EnumSet.of(KitSetting.BREAK_BLOCKS,
            KitSetting.PLACE_BLOCKS, KitSetting.BLOCK_DROPS, KitSetting.UNLIMITED_BLOCKS, KitSetting.ITEM_DROPS);

    private final Player target;
    /** The kit's mode; rebuilt from {@link #customKit} when that kit's default is saved. */
    private Mode mode;
    /** The custom kit being dueled with, or null for a preset or inventory kit. */
    private final CustomKit customKit;
    /** This kit's key for {@link SettingsPreset}s. */
    private final String kitKey;
    /** This request's own copy of the settings. */
    private Rules rules;
    private final Runnable back;

    public DuelSetupMenu(Player player, Player target, Mode mode, int rounds, Runnable back) {
        this(player, target, mode, null, rounds, back);
    }

    /**
     * @param customKit the custom kit {@code mode} was made from, or null
     * @param rounds    best of this many rounds, or 0 for the default's own count
     * @param back      reopens the kit menu this was reached from
     */
    public DuelSetupMenu(Player player, Player target, Mode mode, CustomKit customKit, int rounds, Runnable back) {
        super(player, "Duel " + target.getName(), "<red>", 4);
        this.target = target;
        this.mode = mode;
        this.customKit = customKit;
        this.kitKey = SettingsPreset.keyOf(mode, customKit);
        this.back = back;
        this.rules = defaultRules();
        if (rounds > 0) {
            rules.setRounds(Math.min(DuelService.MAX_ROUNDS, rounds));
        }
    }

    Mode mode() {
        return mode;
    }

    String kitKey() {
        return kitKey;
    }

    boolean isCustomKit() {
        return customKit != null;
    }

    Rules rules() {
        return rules;
    }

    Profile profile() {
        return plugin.getProfiles().get(getPlayer());
    }

    /** The sender's default for this kit: a saved default over the kit's rules, else the kit's rules. */
    Rules defaultRules() {
        Profile profile = profile();
        SettingsPreset saved = customKit == null && profile != null ? profile.preset(kitKey, SettingsPreset.DEFAULT_SLOT) : null;
        return saved == null ? new Rules(mode.getRules()) : fit(saved.applyTo(mode.getRules()));
    }

    /** Uses {@code loaded} for this request, keeping settings the kit cannot change at the kit's values. */
    void load(Rules loaded) {
        rules = fit(new Rules(loaded));
    }

    /** A preset's settings over this kit's rules. */
    Rules fromPreset(SettingsPreset preset) {
        return fit(preset.applyTo(mode.getRules()));
    }

    /**
     * Saves the current settings as the sender's default for this kit. A custom kit's
     * default is its own rules; a preset kit's is a stored row, removed when it matches the kit.
     *
     * @return false when there is nowhere to save them
     */
    boolean saveDefault() {
        Profile profile = profile();
        if (profile == null) {
            return false;
        }
        if (customKit != null) {
            if (profile.customKit(customKit.getSlot()) != customKit) {
                return false;
            }
            customKit.setRules(new Rules(rules));
            plugin.getProfiles().saveCustomKit(profile, customKit);
            mode = customKit.toMode();
            return true;
        }
        if (rules.sameAs(mode.getRules())) {
            plugin.getProfiles().deletePreset(profile, kitKey, SettingsPreset.DEFAULT_SLOT);
        } else {
            plugin.getProfiles().savePreset(profile, SettingsPreset.of(profile.getUuid(), kitKey, SettingsPreset.DEFAULT_SLOT, rules));
        }
        return true;
    }

    /** {@code out} with the settings this kit locks put back to the kit's own values. */
    private Rules fit(Rules out) {
        if (mode.usesInventories()) {
            for (KitSetting setting : INVENTORY_LOCKED) {
                setting.set(out, setting.get(mode.getRules()));
            }
        }
        return out;
    }

    /** The match settings a duel in {@code mode} can change, in menu order. */
    public static List<KitSetting> settingsFor(Mode mode) {
        List<KitSetting> out = new ArrayList<>();
        for (KitSetting setting : KitSetting.values()) {
            if (setting != KitSetting.ROUNDS && !(mode.usesInventories() && INVENTORY_LOCKED.contains(setting))) {
                out.add(setting);
            }
        }
        return out;
    }

    /** {@code rules} as changed lines against the mode's own, for menu lore; empty when they match. */
    static List<String> changes(Mode mode, Rules rules) {
        List<String> out = new ArrayList<>();
        Rules base = mode.getRules();
        for (KitSetting setting : KitSetting.values()) {
            if (setting != KitSetting.ROUNDS && setting.get(base) != setting.get(rules)) {
                out.add("<gray>• <white>" + setting.getLabel() + ": <yellow>" + setting.format(setting.get(rules)));
            }
        }
        if (!rules.sameEffects(base)) {
            out.add("<gray>• <white>Potion Effects: <yellow>" + rules.getStartEffects().size() + " active");
        }
        return out;
    }

    @Override
    protected void draw() {
        List<String> summary = new ArrayList<>();
        summary.add(Buttons.line("<gold>", "Opponent", target.getName()));
        summary.add(Buttons.line("<gold>", "Rounds", "Best of " + rules.getRounds()));
        List<String> changed = changes(mode, rules);
        summary.add(Buttons.line("<gold>", "Settings", changed.isEmpty() ? "Kit default" : changed.size() + " changed"));
        summary.addAll(changed);
        set(13, Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()), summary));

        set(11, Buttons.make(Material.REPEATER, Buttons.title("<gold>", "Rounds"),
                "<white>Best of <gold>" + rules.getRounds(),
                "",
                "<green>Left click: <white>more rounds",
                "<red>Right click: <white>fewer rounds"), event -> {
            int next = rules.getRounds() + (Click.right(event) ? -1 : 1);
            next = Math.max(1, Math.min(DuelService.MAX_ROUNDS, next));
            if (next == rules.getRounds()) {
                EditorButtons.deny(getPlayer());
                return;
            }
            EditorButtons.click(getPlayer());
            rules.setRounds(next);
            refresh();
        });

        set(15, Buttons.make(Material.COMPARATOR, Buttons.title("<light_purple>", "Match Settings"),
                "<white>Block rules, hunger, health,",
                "<white>cooldowns and potion effects.",
                "",
                "<yellow>Click to change"), Click.of(() -> {
            EditorButtons.click(getPlayer());
            new CustomKitSettingsMenu(getPlayer(), rules, () -> { }, this::open, settingsFor(mode), false).open();
        }));

        set(22, Buttons.make(Material.WRITABLE_BOOK, Buttons.title("<aqua>", "Saved Settings"),
                "<white>Save these settings as your",
                "<white>default or one of <aqua>" + SettingsPreset.MAX_SLOTS + " <white>presets",
                "<white>for this kit, or load one.",
                "",
                "<yellow>Click to open"), Click.of(() -> {
            EditorButtons.click(getPlayer());
            new DuelPresetsMenu(getPlayer(), this).open();
        }));

        set(bottomCentre() - 2, Buttons.back(), Click.of(back));
        if (!rules.sameAs(mode.getRules())) {
            set(bottomCentre() + 2, Buttons.make(Material.WATER_BUCKET, Buttons.title("<yellow>", "Reset Settings"),
                    "<white>Go back to the kit's own", "<white>rounds and match settings."), Click.of(() -> {
                EditorButtons.click(getPlayer());
                rules = new Rules(mode.getRules());
                refresh();
            }));
        }
        ItemStack send = Buttons.make(Material.LIME_CONCRETE, Buttons.title("<green>", "Send Duel"),
                "<white>Challenge <green>" + target.getName() + " <white>with these settings.");
        set(bottomCentre(), send, Click.of(() -> {
            Rules chosen = new Rules(rules);
            closeThen(() -> {
                if (target.isOnline()) {
                    plugin.getDuels().send(getPlayer(), target, mode, chosen);
                } else {
                    plugin.getMessages().send(getPlayer(), "general.unknown-player", "player", target.getName());
                }
            });
        }));
    }
}
