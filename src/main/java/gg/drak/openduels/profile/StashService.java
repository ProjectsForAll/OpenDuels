package gg.drak.openduels.profile;

import gg.drak.openduels.OpenDuels;
import gg.drak.openduels.kit.Kit;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;

/**
 * A player's survival state, set aside while they duel, spectate or edit a kit and put back
 * afterwards: inventory, location, game mode, health, food, experience, effects and scale.
 *
 * <p>Each stash is written to {@code stashes/<uuid>.yml} before the player is touched and
 * deleted only once it has been put back, so a crash mid-duel loses nothing: the stash is
 * applied the next time the player joins. A stash is never overwritten, so moving from one
 * activity straight into another keeps the original survival state.
 */
public final class StashService {
    private final OpenDuels plugin;
    private final File folder;

    public StashService(OpenDuels plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "stashes");
    }

    private File file(UUID uuid) {
        return new File(folder, uuid + ".yml");
    }

    public boolean has(Player player) {
        return file(player.getUniqueId()).isFile();
    }

    /**
     * Saves the player's survival state, unless one is already saved. Returns false when it
     * could not be written, in which case the caller must leave the player untouched.
     */
    public boolean stash(Player player) {
        File existing = file(player.getUniqueId());
        if (existing.isFile()) {
            if (!YamlConfiguration.loadConfiguration(existing).getBoolean("inventory-restored", false)) {
                return true;
            }
            // Only a return location was still pending; the player already holds their real
            // inventory, so it is what gets saved now.
            delete(existing);
        }
        plugin.getHooks().beforeStash(player);
        player.closeInventory();
        if (player.isInsideVehicle()) {
            player.leaveVehicle();
        }
        for (Entity passenger : player.getPassengers()) {
            player.removePassenger(passenger);
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("name", player.getName());
        Location location = player.getLocation();
        yaml.set("location.world", location.getWorld().getName());
        yaml.set("location.x", location.getX());
        yaml.set("location.y", location.getY());
        yaml.set("location.z", location.getZ());
        yaml.set("location.yaw", (double) location.getYaw());
        yaml.set("location.pitch", (double) location.getPitch());
        yaml.set("game-mode", player.getGameMode().name());
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        yaml.set("max-health", maxHealth == null ? 20.0 : maxHealth.getBaseValue());
        yaml.set("health", player.getHealth());
        yaml.set("absorption", player.getAbsorptionAmount());
        yaml.set("food", player.getFoodLevel());
        yaml.set("saturation", (double) player.getSaturation());
        yaml.set("exhaustion", (double) player.getExhaustion());
        yaml.set("level", player.getLevel());
        yaml.set("exp", (double) player.getExp());
        yaml.set("total-exp", player.getTotalExperience());
        yaml.set("fire-ticks", player.getFireTicks());
        yaml.set("freeze-ticks", player.getFreezeTicks());
        yaml.set("remaining-air", player.getRemainingAir());
        yaml.set("allow-flight", player.getAllowFlight());
        yaml.set("flying", player.isFlying());
        yaml.set("walk-speed", (double) player.getWalkSpeed());
        yaml.set("fly-speed", (double) player.getFlySpeed());
        yaml.set("effects", new ArrayList<>(player.getActivePotionEffects()));
        PlayerScale.save(player, yaml);
        yaml.set("inventory", Kit.of(player).toBase64());
        ItemStack cursor = player.getItemOnCursor();
        if (!cursor.getType().isAir()) {
            yaml.set("cursor", new Kit(new ItemStack[]{cursor}, null, null).toBase64());
        }
        try {
            plugin.getHooks().save(player, yaml);
            write(player.getUniqueId(), yaml);
            return true;
        } catch (IOException | RuntimeException | LinkageError exception) {
            plugin.logSevere("Could not save the survival state of " + player.getName() + "; leaving them untouched.", exception);
            // Not every caller restores a player whose stash failed, so whatever beforeStash set up ends here.
            plugin.getHooks().release(player);
            return false;
        }
    }

    private void write(UUID uuid, YamlConfiguration yaml) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Could not create " + folder);
        }
        File target = file(uuid);
        File temp = new File(folder, uuid + ".yml.tmp");
        yaml.save(temp);
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /**
     * Puts the saved survival state back and forgets it, then marks the profile free. Does
     * nothing to a player without a stash beyond clearing their activity.
     */
    public void restore(Player player) {
        plugin.getHooks().release(player);
        Profile profile = plugin.getProfiles().get(player);
        if (profile != null) {
            profile.clearActivity();
        }
        File file = file(player.getUniqueId());
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        if (player.isDead()) {
            player.spigot().respawn();
        }
        if (!yaml.getBoolean("inventory-restored", false)) {
            try {
                apply(player, yaml);
            } catch (RuntimeException exception) {
                plugin.logSevere("Could not restore the survival state of " + player.getName()
                        + "; it stays saved in " + file.getName() + ".", exception);
                return;
            }
        }
        if (player.isInsideVehicle()) {
            player.leaveVehicle();
        }
        for (Entity passenger : player.getPassengers()) {
            player.removePassenger(passenger);
        }
        Location location = location(yaml);
        if (location != null && player.teleport(location)) {
            delete(file);
            return;
        }
        // The items are back but the player could not be moved (their world is unloaded, or
        // they are mid-quit); the location is applied the next time they join.
        yaml.set("inventory-restored", true);
        try {
            write(player.getUniqueId(), yaml);
        } catch (IOException exception) {
            plugin.logWarning("Could not record the pending return location of " + player.getName() + ".");
        }
    }

    /** On join or enable: applies a stash left behind by a crash or an interrupted return. */
    public void recover(Player player) {
        if (has(player)) {
            plugin.logInfo("Restoring the saved survival state of " + player.getName() + ".");
            restore(player);
        }
    }

    /** Restores every online player with a stash. For plugin shutdown. */
    public void restoreAll(Collection<? extends Player> players) {
        for (Player player : players) {
            if (has(player)) {
                try {
                    restore(player);
                } catch (Throwable throwable) {
                    plugin.logSevere("Could not restore " + player.getName() + " on shutdown.", throwable);
                }
            }
        }
    }

    private void apply(Player player, YamlConfiguration yaml) {
        Kit inventory = Kit.fromBase64(yaml.getString("inventory", ""));
        ItemStack cursor = null;
        if (yaml.isString("cursor")) {
            cursor = Kit.fromBase64(yaml.getString("cursor")).slot(0);
        }
        player.closeInventory();
        // A stash written without a scale leaves the player's current one alone, which the
        // reset below would otherwise set to 1.0.
        YamlConfiguration scale = yaml;
        if (!yaml.isSet("scale.base")) {
            scale = new YamlConfiguration();
            PlayerScale.save(player, scale);
        }
        PlayerReset.reset(player, gameMode(yaml.getString("game-mode")), false);
        PlayerInventory items = player.getInventory();
        items.setStorageContents(copy(inventory.getContents()));
        items.setArmorContents(copy(inventory.getArmor()));
        items.setItemInOffHand(inventory.getOffhand() == null ? null : inventory.getOffhand().clone());
        // After the inventory, so a curio whose slot is gone lands in it.
        plugin.getHooks().load(player, yaml);
        PlayerScale.load(player, scale);
        if (cursor != null) {
            // Never left on the cursor: it would drop wherever the player next closes a screen.
            for (ItemStack overflow : items.addItem(cursor).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), overflow);
            }
        }
        PlayerReset.setMaxHealth(player, yaml.getDouble("max-health", 20.0));
        // Against the full maximum: modifiers restored above (an origin's extra hearts) count.
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHealth == null ? yaml.getDouble("max-health", 20.0) : maxHealth.getValue();
        player.setHealth(Math.max(0.5, Math.min(max, yaml.getDouble("health", 20.0))));
        player.setAbsorptionAmount(yaml.getDouble("absorption", 0.0));
        player.setFoodLevel(yaml.getInt("food", 20));
        player.setSaturation((float) yaml.getDouble("saturation", 5.0));
        player.setExhaustion((float) yaml.getDouble("exhaustion", 0.0));
        player.setLevel(yaml.getInt("level", 0));
        player.setExp((float) Math.max(0.0, Math.min(1.0, yaml.getDouble("exp", 0.0))));
        player.setTotalExperience(yaml.getInt("total-exp", 0));
        player.setFireTicks(yaml.getInt("fire-ticks", 0));
        player.setFreezeTicks(yaml.getInt("freeze-ticks", 0));
        player.setRemainingAir(yaml.getInt("remaining-air", player.getMaximumAir()));
        for (Object effect : yaml.getList("effects", new ArrayList<>())) {
            if (effect instanceof PotionEffect) {
                player.addPotionEffect((PotionEffect) effect);
            }
        }
        boolean allowFlight = yaml.getBoolean("allow-flight", false);
        player.setAllowFlight(allowFlight);
        player.setFlying(allowFlight && yaml.getBoolean("flying", false));
        player.setWalkSpeed(speed(yaml.getDouble("walk-speed", 0.2)));
        player.setFlySpeed(speed(yaml.getDouble("fly-speed", 0.1)));
        player.setInvulnerable(false);
        player.setNoDamageTicks(20);
        player.setFallDistance(0F);
        player.updateInventory();
    }

    /** Bukkit rejects speeds outside -1 to 1. */
    private static float speed(double value) {
        return (float) Math.max(-1.0, Math.min(1.0, value));
    }

    private static ItemStack[] copy(ItemStack[] items) {
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = items[i] == null ? null : items[i].clone();
        }
        return out;
    }

    private static GameMode gameMode(String name) {
        try {
            return GameMode.valueOf(name == null ? "SURVIVAL" : name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return GameMode.SURVIVAL;
        }
    }

    private static Location location(YamlConfiguration yaml) {
        World world = Bukkit.getWorld(yaml.getString("location.world", ""));
        if (world == null) {
            return null;
        }
        return new Location(world, yaml.getDouble("location.x"), yaml.getDouble("location.y"), yaml.getDouble("location.z"),
                (float) yaml.getDouble("location.yaw"), (float) yaml.getDouble("location.pitch"));
    }

    private void delete(File file) {
        try {
            Files.deleteIfExists(file.toPath());
        } catch (IOException exception) {
            plugin.logWarning("Could not delete " + file.getName() + "; it will be applied again on the next join.");
        }
    }
}
