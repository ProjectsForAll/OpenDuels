package gg.drak.openduels.kit;

import gg.drak.openduels.mode.Rules;
import lombok.Getter;
import org.bukkit.Material;

/**
 * The match settings a custom kit can change, after PeakPVP Practice's custom kit settings.
 * Toggles read and write 0 or 1; numbers are clamped to their range.
 */
@Getter
public enum KitSetting {
    BREAK_BLOCKS("Break Blocks", Material.DIAMOND_PICKAXE),
    PLACE_BLOCKS("Place Blocks", Material.BRICKS),
    BLOCK_DROPS("Block Drops", Material.STONE),
    UNLIMITED_BLOCKS("Unlimited Blocks", Material.BRICK),
    NATURAL_REGEN("Natural Regeneration", Material.GOLDEN_APPLE),
    HUNGER("Hunger", Material.COOKED_BEEF),
    SATURATION_LOSS("Saturation Loss", Material.ROTTEN_FLESH),
    FALL_DAMAGE("Fall Damage", Material.FEATHER),
    ITEM_DROPS("Item Drops", Material.HOPPER),
    CRAFTING("Crafting", Material.CRAFTING_TABLE),
    DURABILITY("Durability", Material.ANVIL),
    COUNTDOWN_FREEZE("Countdown Freeze", Material.ICE),
    ROUNDS("Rounds", Material.REPEATER, 1, 15, 1, 2, 5),
    COUNTDOWN("Pre-Match Time", Material.CLOCK, 0, 30, 1, 5, 10),
    TIME_LIMIT("Round Duration", Material.RECOVERY_COMPASS, 0, 3600, 10, 60, 300),
    HIT_DELAY("Hit Delay", Material.WOODEN_SWORD, 0, 40, 1, 5, 10),
    MAX_HEALTH("Max Health", Material.RED_DYE, 2, 100, 2, 10, 20),
    STARTING_SATURATION("Starting Saturation", Material.GOLDEN_CARROT, -1, 20, 1, 5, 10),
    ENDER_PEARL_COOLDOWN("Ender Pearl Cooldown", Material.ENDER_PEARL, -1, 120, 1, 5, 15),
    GOLDEN_APPLE_COOLDOWN("Golden Apple Cooldown", Material.ENCHANTED_GOLDEN_APPLE, 0, 120, 1, 5, 15),
    DAMAGE_INCREASE("Damage Increase", Material.IRON_SWORD, 0, 200, 5, 25, 50);

    private final String label;
    private final Material icon;
    private final boolean toggle;
    private final int min;
    private final int max;
    /** Small, medium and large steps for the number editor. */
    private final int[] steps;

    KitSetting(String label, Material icon) {
        this.label = label;
        this.icon = icon;
        this.toggle = true;
        this.min = 0;
        this.max = 1;
        this.steps = new int[]{1, 1, 1};
    }

    KitSetting(String label, Material icon, int min, int max, int small, int medium, int large) {
        this.label = label;
        this.icon = icon;
        this.toggle = false;
        this.min = min;
        this.max = max;
        this.steps = new int[]{small, medium, large};
    }

    public int get(Rules rules) {
        switch (this) {
            case BREAK_BLOCKS: return bit(rules.isBreakBlocks());
            case PLACE_BLOCKS: return bit(rules.isPlaceBlocks());
            case BLOCK_DROPS: return bit(rules.isBlockDrops());
            case UNLIMITED_BLOCKS: return bit(rules.isUnlimitedBlocks());
            case NATURAL_REGEN: return bit(rules.isNaturalRegen());
            case HUNGER: return bit(rules.isHunger());
            case SATURATION_LOSS: return bit(rules.isSaturationLoss());
            case FALL_DAMAGE: return bit(rules.isFallDamage());
            case ITEM_DROPS: return bit(rules.isDropItems());
            case CRAFTING: return bit(rules.isCrafting());
            case DURABILITY: return bit(rules.isDurability());
            case COUNTDOWN_FREEZE: return bit(rules.isCountdownFreeze());
            case ROUNDS: return rules.getRounds();
            case COUNTDOWN: return rules.getCountdownSeconds();
            case TIME_LIMIT: return rules.getTimeLimitSeconds();
            case HIT_DELAY: return rules.getHitDelay();
            case MAX_HEALTH: return rules.getMaxHealth();
            case STARTING_SATURATION: return rules.getStartingSaturation();
            case ENDER_PEARL_COOLDOWN: return rules.getEnderPearlCooldown();
            case GOLDEN_APPLE_COOLDOWN: return rules.getGoldenAppleCooldown();
            case DAMAGE_INCREASE: return rules.getDamageIncrease();
            default: return 0;
        }
    }

    public void set(Rules rules, int raw) {
        int value = Math.max(min, Math.min(max, raw));
        boolean on = value != 0;
        switch (this) {
            case BREAK_BLOCKS: rules.setBreakBlocks(on); break;
            case PLACE_BLOCKS: rules.setPlaceBlocks(on); break;
            case BLOCK_DROPS: rules.setBlockDrops(on); break;
            case UNLIMITED_BLOCKS: rules.setUnlimitedBlocks(on); break;
            case NATURAL_REGEN: rules.setNaturalRegen(on); break;
            case HUNGER: rules.setHunger(on); break;
            case SATURATION_LOSS: rules.setSaturationLoss(on); break;
            case FALL_DAMAGE: rules.setFallDamage(on); break;
            case ITEM_DROPS: rules.setDropItems(on); break;
            case CRAFTING: rules.setCrafting(on); break;
            case DURABILITY: rules.setDurability(on); break;
            case COUNTDOWN_FREEZE: rules.setCountdownFreeze(on); break;
            case ROUNDS: rules.setRounds(value); break;
            case COUNTDOWN: rules.setCountdownSeconds(value); break;
            case TIME_LIMIT: rules.setTimeLimitSeconds(value); break;
            case HIT_DELAY: rules.setHitDelay(value); break;
            case MAX_HEALTH: rules.setMaxHealth(value); break;
            case STARTING_SATURATION: rules.setStartingSaturation(value); break;
            case ENDER_PEARL_COOLDOWN: rules.setEnderPearlCooldown(value); break;
            case GOLDEN_APPLE_COOLDOWN: rules.setGoldenAppleCooldown(value); break;
            case DAMAGE_INCREASE: rules.setDamageIncrease(value); break;
            default: break;
        }
    }

    public boolean isOn(Rules rules) {
        return get(rules) != 0;
    }

    /** The value as players read it. */
    public String format(int value) {
        if (toggle) {
            return value != 0 ? "Enabled" : "Disabled";
        }
        switch (this) {
            case ROUNDS: return "Best of " + value;
            case COUNTDOWN: return value + "s";
            case TIME_LIMIT: return value == 0 ? "None" : KitItems.duration(value * 20);
            case HIT_DELAY: return value + " ticks";
            case MAX_HEALTH: return (value / 2.0) + " hearts";
            case STARTING_SATURATION: return value < 0 ? "Full" : String.valueOf(value);
            case ENDER_PEARL_COOLDOWN: return value < 0 ? "Vanilla" : value + "s";
            case GOLDEN_APPLE_COOLDOWN: return value == 0 ? "None" : value + "s";
            case DAMAGE_INCREASE: return "+" + value + "%";
            default: return String.valueOf(value);
        }
    }

    private static int bit(boolean value) {
        return value ? 1 : 0;
    }
}
