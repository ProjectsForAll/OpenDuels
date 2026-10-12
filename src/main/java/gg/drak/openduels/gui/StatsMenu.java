package gg.drak.openduels.gui;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.storage.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** A player's overall record and their record in each mode. */
public final class StatsMenu extends PagedMenu<Mode> {
    private final String name;
    private final Map<String, PlayerStats> stats;

    public StatsMenu(Player viewer, String name, Map<String, PlayerStats> stats) {
        super(viewer, name + " Stats", "<yellow>", 6);
        this.name = name;
        this.stats = stats;
    }

    @Override
    protected List<Mode> entries() {
        List<Mode> out = new ArrayList<>(plugin.getModes().all());
        if (stats.containsKey(Mode.CUSTOM_ID)) {
            out.add(new Mode(Mode.CUSTOM_ID, "<green>Custom Kits</green>", Material.CHEST, Mode.CUSTOM_ID,
                    gg.drak.openduels.mode.MatchType.STANDARD, false, null, null));
        }
        return out;
    }

    private List<String> lines(PlayerStats row, boolean ranked) {
        List<String> lore = new ArrayList<>();
        if (row == null) {
            lore.add("<white>No games played yet");
            return lore;
        }
        lore.add(Buttons.line("<yellow>", "Wins", row.getWins()));
        lore.add(Buttons.line("<yellow>", "Losses", row.getLosses()));
        lore.add(Buttons.line("<yellow>", "Win Rate", row.games() == 0 ? "0%" : Math.round(row.getWins() * 100.0 / row.games()) + "%"));
        lore.add(Buttons.line("<yellow>", "Kills", row.getKills()));
        lore.add(Buttons.line("<yellow>", "Deaths", row.getDeaths()));
        lore.add(Buttons.line("<yellow>", "KDR", row.killDeathRatio()));
        lore.add(Buttons.line("<yellow>", "Win Streak", row.getStreak()));
        lore.add(Buttons.line("<yellow>", "Best Streak", row.getBestStreak()));
        if (ranked) {
            lore.add(Buttons.line("<gold>", "ELO", row.getRankedPlayed() > 0 ? row.getElo() + "" : "Unranked"));
        }
        return lore;
    }

    @Override
    protected ItemStack render(Mode mode) {
        return Buttons.make(mode.getIcon(), "<bold>" + Buttons.upper(mode.getDisplayName()),
                lines(stats.get(mode.getId()), mode.isRanked()));
    }

    @Override
    protected void click(Mode mode, InventoryClickEvent event) {
    }

    @Override
    protected void chrome() {
        set(4, Buttons.make(Material.NETHER_STAR, Buttons.title("<yellow>", name + " Overall"),
                lines(stats.get(PlayerStats.GLOBAL), false)));
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }
}
