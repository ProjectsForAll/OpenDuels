package gg.drak.openduels.arena.edit;

import gg.drak.openduels.gui.Buttons;
import gg.drak.openduels.gui.Menu;
import gg.drak.openduels.mode.Mode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Which map types the arena hosts; a mode only uses arenas whose types include its map type. */
final class ArenaTypesMenu extends Menu {
    private final ArenaEditService service;

    ArenaTypesMenu(ArenaEditService service, Player player) {
        super(player, "Map Types", "<yellow>", 4);
        this.service = service;
    }

    /** The known map types, those the loaded modes use, and any the arena already has. */
    private List<String> types(ArenaEditSession session) {
        Set<String> types = new LinkedHashSet<>(ArenaEditSession.MAP_TYPES);
        for (Mode mode : plugin.getModes().all()) {
            types.add(mode.getMapType().toLowerCase(Locale.ROOT));
        }
        types.addAll(session.getTypes());
        return new ArrayList<>(types);
    }

    @Override
    protected void draw() {
        ArenaEditSession session = service.session(getPlayer());
        if (session == null) {
            return;
        }
        List<String> types = types(session);
        int[] slots = innerSlots(rows());
        for (int i = 0; i < types.size() && i < slots.length; i++) {
            String type = types.get(i);
            boolean hosted = session.getTypes().contains(type);
            List<String> lore = Buttons.lore(Buttons.line(hosted ? "<green>" : "<red>", "Hosted", hosted ? "Yes" : "No"));
            if (hosted) {
                List<String> missing = session.missing(type);
                lore.add(missing.isEmpty() ? "<green>Has everything it needs" : "<red>Needs: <white>" + String.join(", ", missing));
            }
            lore.add("");
            lore.add("<white>Click to toggle");
            set(slots[i], Buttons.make(hosted ? Material.LIME_DYE : Material.GRAY_DYE,
                    Buttons.title(hosted ? "<green>" : "<red>", type), lore), Click.of(() -> {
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
            }));
        }
        set(bottomCentre(), Buttons.back(), Click.of(() -> new ArenaEditMenu(service, getPlayer()).open()));
    }
}
