package gg.drak.openduels.arena.edit;

import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.PagedMenu;
import gg.drak.openduels.mode.Mode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Which arena types the arena hosts: every map type (all kits sharing it), {@code custom},
 * then every kit on its own, as listed by {@code ModeRegistry.arenaTypes()}, plus any type the
 * arena already has. A kit only uses arenas whose types name its map type or the kit itself.
 */
final class ArenaTypesMenu extends PagedMenu<String> {
    private final ArenaEditService service;

    ArenaTypesMenu(ArenaEditService service, Player player) {
        super(player, "Arena Types", "<yellow>", 6);
        this.service = service;
    }

    @Override
    protected List<String> entries() {
        ArenaEditSession session = service.session(getPlayer());
        Set<String> types = new LinkedHashSet<>(plugin.getModes().arenaTypes());
        if (session != null) {
            types.addAll(session.getTypes());
        }
        return new ArrayList<>(types);
    }

    @Override
    protected ItemStack render(String type) {
        ArenaEditSession session = service.session(getPlayer());
        boolean hosted = session != null && session.getTypes().contains(type);
        Mode mode = plugin.getModes().get(type);
        boolean kit = mode != null && mode.getId().equals(type);
        List<String> lore = Buttons.lore(
                Buttons.line("<aqua>", "Kind", kit ? "Single kit" : "Map type"),
                Buttons.line(hosted ? "<green>" : "<red>", "Hosted", hosted ? "Yes" : "No"));
        if (!kit) {
            List<String> names = new ArrayList<>();
            for (Mode hostedMode : plugin.getModes().hostedBy(type)) {
                names.add(hostedMode.getId());
            }
            if (!names.isEmpty()) {
                lore.add("<gray>Kits: <white>" + String.join(", ", names));
            }
        }
        if (hosted) {
            List<String> missing = session.missing(type);
            lore.add(missing.isEmpty() ? "<green>Has everything it needs" : "<red>Needs: <white>" + String.join(", ", missing));
        }
        lore.add("");
        lore.add("<white>Click to toggle");
        Material icon = kit && mode.getIcon() != null ? mode.getIcon() : hosted ? Material.LIME_DYE : Material.GRAY_DYE;
        return Buttons.make(icon, Buttons.title(hosted ? "<green>" : "<red>", type), lore);
    }

    @Override
    protected void click(String type, InventoryClickEvent event) {
        ArenaEditSession current = service.session(getPlayer());
        if (current == null) {
            return;
        }
        if (!current.getTypes().remove(type)) {
            current.getTypes().add(type);
        }
        current.setDirty(true);
        plugin.getMessages().send(getPlayer(), "arena-edit.types-set",
                "types", current.getTypes().isEmpty() ? "none" : String.join(", ", current.getTypes()));
        refresh();
    }

    @Override
    protected void chrome() {
        set(bottomCentre(), Buttons.back(), Click.of(() -> new ArenaEditMenu(service, getPlayer()).open()));
    }
}
