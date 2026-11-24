package gg.drak.openduels.command;

import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.gui.CustomKitSettingsMenu;
import gg.drak.openduels.gui.CustomKitsMenu;
import gg.drak.openduels.gui.PaletteMenu;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.profile.Profile;
import host.plas.bou.commands.CommandContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;

/**
 * {@code /customkit (create (name)|edit <slot>|rules <slot>|rename <slot> <name>|delete <slot>|palette|save|cancel)}
 */
public final class CustomKitCommand extends DuelsCommand {
    private static final String USAGE =
            "/customkit (create (name)|edit <slot>|rules <slot>|rename <slot> <name>|delete <slot>|palette|save|cancel)";

    public CustomKitCommand() {
        super("customkit", "openduels.customkit");
    }

    @Override
    protected void execute(CommandContext ctx) {
        Player player = player(ctx);
        if (player == null) {
            return;
        }
        Profile profile = plugin.getProfiles().get(player);
        if (profile == null) {
            return;
        }
        if (args(ctx) < 1) {
            new CustomKitsMenu(player).open();
            return;
        }
        switch (arg(ctx, 0).toLowerCase(Locale.ROOT)) {
            case "create": {
                int slot = plugin.getEditors().freeSlot(profile);
                if (slot < 0) {
                    msg(ctx, "editor.custom-limit", "max", plugin.getMainConfig().maxCustomKits());
                    return;
                }
                String name = args(ctx) > 1 ? ctx.concatFrom(1) : "Kit " + slot;
                if (!EditorService.validName(name)) {
                    msg(ctx, "editor.custom-name-invalid");
                    return;
                }
                plugin.getEditors().startCustom(player, slot, name);
                break;
            }
            case "edit": {
                CustomKit kit = kit(ctx, profile);
                if (kit != null) {
                    plugin.getEditors().startCustom(player, kit.getSlot(), kit.getName());
                }
                break;
            }
            case "rules": case "settings": {
                CustomKit kit = kit(ctx, profile);
                if (kit != null) {
                    new CustomKitSettingsMenu(player, kit).open();
                }
                break;
            }
            case "rename": {
                CustomKit kit = kit(ctx, profile);
                if (kit == null) {
                    return;
                }
                String name = args(ctx) > 2 ? ctx.concatFrom(2) : "";
                if (!EditorService.validName(name)) {
                    msg(ctx, "editor.custom-name-invalid");
                    return;
                }
                kit.setName(name);
                plugin.getProfiles().saveCustomKit(profile, kit);
                msg(ctx, "editor.custom-renamed", "name", name);
                break;
            }
            case "delete": {
                CustomKit kit = kit(ctx, profile);
                if (kit != null) {
                    plugin.getProfiles().deleteCustomKit(profile, kit);
                    msg(ctx, "editor.custom-deleted", "name", kit.getName());
                }
                break;
            }
            case "palette": {
                if (plugin.getEditors().isBuildingCustom(player)) {
                    new PaletteMenu(player).open();
                } else {
                    msg(ctx, "editor.not-editing");
                }
                break;
            }
            case "save":
                plugin.getEditors().save(player);
                break;
            case "cancel":
                plugin.getEditors().cancel(player, true);
                break;
            default:
                usage(ctx, USAGE);
                break;
        }
    }

    /** The kit in the slot named by the second argument, or null after telling the player. */
    private CustomKit kit(CommandContext ctx, Profile profile) {
        String raw = arg(ctx, 1);
        try {
            CustomKit kit = profile.customKit(Integer.parseInt(raw));
            if (kit == null) {
                msg(ctx, "editor.custom-unknown", "slot", raw);
            }
            return kit;
        } catch (NumberFormatException exception) {
            usage(ctx, USAGE);
            return null;
        }
    }

    @Override
    protected List<String> complete(CommandContext ctx) {
        if (args(ctx) == 1) {
            return filter(List.of("create", "edit", "rules", "rename", "delete", "palette", "save", "cancel"), arg(ctx, 0));
        }
        Player player = ctx.getCommandSender() instanceof Player ? (Player) ctx.getCommandSender() : null;
        if (args(ctx) == 2 && player != null
                && List.of("edit", "rules", "rename", "delete").contains(arg(ctx, 0).toLowerCase(Locale.ROOT))) {
            Profile profile = plugin.getProfiles().get(player);
            List<String> slots = new ArrayList<>();
            if (profile != null) {
                for (CustomKit kit : profile.getCustomKits()) {
                    slots.add(String.valueOf(kit.getSlot()));
                }
            }
            return filter(slots, arg(ctx, 1));
        }
        return List.of();
    }
}
