package gg.drak.openduels.kit;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.mode.Rules;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/** A kit a player built from the item palette, with its own match rules. */
@Getter
@Setter
public final class CustomKit {
    private final UUID owner;
    /** 1-based, unique per owner. */
    private final int slot;
    private String name;
    private Kit kit;
    private Rules rules;

    public CustomKit(UUID owner, int slot, String name, Kit kit, Rules rules) {
        this.owner = owner;
        this.slot = slot;
        this.name = name;
        this.kit = kit;
        this.rules = rules;
    }

    /** The default rules for a new custom kit: a plain fight with blocks allowed. */
    public static Rules defaultRules() {
        Rules rules = new Rules();
        rules.setPlaceBlocks(true);
        rules.setBreakBlocks(true);
        return rules;
    }

    /** The first item of the kit's hotbar, shown as its icon. */
    public Material icon() {
        for (int i = 0; i < Kit.LAYOUT_SLOTS; i++) {
            ItemStack item = kit.slot(i);
            if (item != null) {
                return item.getType();
            }
        }
        return Material.CHEST;
    }

    public Mode toMode() {
        return Mode.custom(name, icon(), kit, rules);
    }
}
