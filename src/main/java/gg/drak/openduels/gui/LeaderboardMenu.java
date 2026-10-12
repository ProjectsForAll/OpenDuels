package gg.drak.openduels.gui;

import gg.drak.openduels.mode.Mode;
import gg.drak.openduels.storage.LeaderboardEntry;
import gg.drak.openduels.storage.PlayerStats;
import gg.drak.openduels.storage.StatType;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/**
 * The top players for one mode (or overall) by one stat. The bottom row cycles the mode
 * and the stat; boards come from the periodically refreshed cache.
 */
public final class LeaderboardMenu extends Menu {
    private static final int[] PODIUM = {13, 21, 22, 23, 29, 30, 31, 32, 33, 40};

    private final List<String> modeIds = new ArrayList<>();
    private int modeIndex;
    private StatType stat;

    /**
     * @param modeId a mode id, or null for the overall board
     * @param stat   the stat to rank by, or null for wins
     */
    public LeaderboardMenu(Player player, String modeId, StatType stat) {
        super(player, "Leaderboards", "<gold>", 6);
        modeIds.add(PlayerStats.GLOBAL);
        for (Mode mode : plugin.getModes().all()) {
            modeIds.add(mode.getId());
        }
        modeIds.add(Mode.CUSTOM_ID);
        this.modeIndex = Math.max(0, modeId == null ? 0 : modeIds.indexOf(modeId));
        this.stat = stat == null ? StatType.WINS : stat;
    }

    private String modeId() {
        return modeIds.get(modeIndex);
    }

    private String modeName() {
        String id = modeId();
        if (id.equals(PlayerStats.GLOBAL)) {
            return "<yellow>Overall</yellow>";
        }
        if (id.equals(Mode.CUSTOM_ID)) {
            return "<green>Custom Kits</green>";
        }
        Mode mode = plugin.getModes().get(id);
        return mode == null ? id : mode.getDisplayName();
    }

    private Material modeIcon() {
        Mode mode = plugin.getModes().get(modeId());
        return mode == null ? (modeId().equals(Mode.CUSTOM_ID) ? Material.CHEST : Material.NETHER_STAR) : mode.getIcon();
    }

    @Override
    protected void draw() {
        List<LeaderboardEntry> board = plugin.getData().leaderboard(modeId(), stat);
        for (int i = 0; i < PODIUM.length && i < board.size(); i++) {
            LeaderboardEntry entry = board.get(i);
            ItemStack head = Buttons.make(Material.PLAYER_HEAD,
                    "<gold><bold>#" + (i + 1) + " " + entry.name().toUpperCase(java.util.Locale.ROOT),
                    Buttons.line("<gold>", stat.getDisplay(), entry.value()));
            head.editMeta(SkullMeta.class, meta -> meta.setOwningPlayer(Bukkit.getOfflinePlayer(entry.uuid())));
            set(PODIUM[i], head);
        }
        if (board.isEmpty()) {
            set(22, Buttons.make(Material.BARRIER, Buttons.title("<red>", "Nobody Yet"), "<white>Play a game to get on the board"));
        }

        set(bottomCentre() - 2, Buttons.make(modeIcon(), "<bold>" + Buttons.upper(modeName()),
                "<white>Left click for the next kit", "<white>Right click for the previous kit"), this::cycleMode);
        set(bottomCentre() + 2, Buttons.make(Material.BOOK, Buttons.title("<gold>", stat.getDisplay()),
                "<white>Left click for the next stat", "<white>Right click for the previous stat"), this::cycleStat);
        set(bottomCentre(), Buttons.close(), Click.of(() -> closeThen(null)));
    }

    private void cycleMode(InventoryClickEvent event) {
        int step = Click.right(event) ? -1 : 1;
        modeIndex = Math.floorMod(modeIndex + step, modeIds.size());
        refresh();
    }

    private void cycleStat(InventoryClickEvent event) {
        StatType[] values = StatType.values();
        int step = Click.right(event) ? -1 : 1;
        stat = values[Math.floorMod(stat.ordinal() + step, values.length)];
        refresh();
    }
}
