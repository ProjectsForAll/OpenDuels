package gg.drak.openduels.command;

import gg.drak.openduels.editor.EditorService;
import gg.drak.openduels.gui.CustomKitSettingsMenu;
import gg.drak.openduels.gui.CustomKitsMenu;
import gg.drak.openduels.kit.CustomKit;
import gg.drak.openduels.kit.SharedKits;
import gg.drak.openduels.profile.Profile;
import host.plas.bou.commands.CommandContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;

/**
 * {@code /customkit (create (name)|edit <slot>|rules <slot>|rename <slot> <name>|delete <slot>|share <slot>|import <code>|save|cancel)}
 *
 * <p>With no arguments it opens the custom kit slots, or returns to the editor when one is open.
 */
public final class CustomKitCommand extends DuelsCommand {
    private static final String USAGE = "/customkit (create (name)|edit <slot>|rules <slot>|rename <slot> <name>"
            + "|delete <slot>|share <slot>|import <code>|save|cancel)";
    private static final List<String> SLOT_ACTIONS = List.of("edit", "rules", "rename", "delete", "share");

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
        EditorService editors = plugin.getEditors();
        String action = args(ctx) < 1 ? "" : arg(ctx, 0).toLowerCase(Locale.ROOT);
        // A kit being built when custom kits are disabled can still be saved or cancelled.
        if (!plugin.getModes().customKitsEnabled() && !editors.isBuildingCustom(player)) {
            msg(ctx, "editor.custom-disabled");
            return;
        }
        if (editors.isBuildingCustom(player) && !action.equals("save") && !action.equals("cancel")) {
            editors.reopen(player);
            return;
        }
        switch (action) {
            case "":
                new CustomKitsMenu(player).open();
                break;
            case "create": {
                int slot = editors.freeSlot(player, profile);
                if (slot < 0) {
                    msg(ctx, "editor.custom-limit", "max", editors.allowedSlots(player));
                    return;
                }
                String name = args(ctx) > 1 ? ctx.concatFrom(1) : null;
                if (name != null && !EditorService.validName(name)) {
                    msg(ctx, "editor.custom-name-invalid");
                    return;
                }
                editors.startCustom(player, slot);
                if (name != null && editors.isBuildingCustom(player)) {
                    editors.custom(player).setName(name);
                }
                break;
            }
            case "edit": {
                Integer slot = slot(ctx);
                if (slot != null) {
                    editors.startCustom(player, slot);
                }
                break;
            }
            case "rules":
            case "settings": {
                CustomKit kit = kit(ctx, profile);
                if (kit != null) {
                    new CustomKitSettingsMenu(player, kit.getRules(), () -> plugin.getProfiles().saveCustomKit(profile, kit),
                            () -> new CustomKitsMenu(player).open()).open();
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
            case "share": {
                CustomKit kit = kit(ctx, profile);
                if (kit == null) {
                    return;
                }
                if (kit.getKit().isEmpty()) {
                    msg(ctx, "customkit.share-empty");
                    return;
                }
                msg(ctx, "customkit.share-code", "code", SharedKits.share(kit));
                break;
            }
            case "import": {
                if (args(ctx) < 2) {
                    usage(ctx, USAGE);
                    return;
                }
                int slot = editors.freeSlot(player, profile);
                if (slot < 0) {
                    msg(ctx, "customkit.import-no-slot");
                    return;
                }
                CustomKit imported = SharedKits.redeem(arg(ctx, 1), player.getUniqueId(), slot);
                if (imported == null) {
                    msg(ctx, "customkit.import-invalid");
                    return;
                }
                plugin.getProfiles().saveCustomKit(profile, imported);
                msg(ctx, "customkit.imported", "slot", slot);
                break;
            }
            case "palette":
            case "editor":
                msg(ctx, "editor.not-editing");
                break;
            case "save":
                editors.save(player);
                break;
            case "cancel":
                editors.cancel(player, true);
                break;
            default:
                usage(ctx, USAGE);
                break;
        }
    }

    /** The slot number in the second argument, or null after showing the usage. */
    private Integer slot(CommandContext ctx) {
        try {
            return Integer.parseInt(arg(ctx, 1));
        } catch (NumberFormatException exception) {
            usage(ctx, USAGE);
            return null;
        }
    }

    /** The kit in the slot named by the second argument, or null after telling the player. */
    private CustomKit kit(CommandContext ctx, Profile profile) {
        Integer slot = slot(ctx);
        if (slot == null) {
            return null;
        }
        CustomKit kit = profile.customKit(slot);
        if (kit == null) {
            msg(ctx, "editor.custom-unknown", "slot", slot);
        }
        return kit;
    }

    @Override
    protected List<String> complete(CommandContext ctx) {
        if (args(ctx) == 1) {
            return filter(List.of("create", "edit", "rules", "rename", "delete", "share", "import", "save", "cancel"), arg(ctx, 0));
        }
        Player player = ctx.getCommandSender() instanceof Player ? (Player) ctx.getCommandSender() : null;
        if (args(ctx) == 2 && player != null && SLOT_ACTIONS.contains(arg(ctx, 0).toLowerCase(Locale.ROOT))) {
            List<String> slots = new ArrayList<>();
            if (arg(ctx, 0).equalsIgnoreCase("edit")) {
                for (int slot = 1; slot <= plugin.getEditors().allowedSlots(player); slot++) {
                    slots.add(String.valueOf(slot));
                }
            } else {
                Profile profile = plugin.getProfiles().get(player);
                if (profile != null) {
                    for (CustomKit kit : profile.getCustomKits()) {
                        slots.add(String.valueOf(kit.getSlot()));
                    }
                }
            }
            return filter(slots, arg(ctx, 1));
        }
        return List.of();
    }
}
