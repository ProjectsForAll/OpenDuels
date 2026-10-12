package gg.drak.openduels.gui;

import host.plas.bou.gui.GuiLayout;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/**
 * A menu that lays a list of entries across pages. Previous/next arrows appear only when
 * there is a page to move to.
 */
public abstract class PagedMenu<T> extends Menu {
    private int page;

    protected PagedMenu(Player player, String title, String color, int rows) {
        super(player, title, color, rows);
    }

    /** The full list, fetched fresh on every draw. */
    protected abstract List<T> entries();

    protected abstract ItemStack render(T entry);

    protected abstract void click(T entry, InventoryClickEvent event);

    /** Fixed buttons, drawn before the entries. */
    protected void chrome() {
    }

    protected int[] contentSlots() {
        return innerSlots(rows());
    }

    @Override
    protected final void draw() {
        chrome();
        List<T> all = entries();
        int[] slots = contentSlots();
        int pages = Math.max(1, (all.size() + slots.length - 1) / slots.length);
        page = Math.max(0, Math.min(page, pages - 1));
        int start = page * slots.length;
        for (int i = 0; i < slots.length; i++) {
            int index = start + i;
            if (index >= all.size()) {
                break;
            }
            T entry = all.get(index);
            set(slots[i], render(entry), event -> click(entry, event));
        }
        int back = GuiLayout.defaultBackSlot(size());
        if (page > 0) {
            set(GuiLayout.pagePrevSlot(back), Buttons.previousPage(page), Click.of(() -> {
                page--;
                refresh();
            }));
        }
        if (page < pages - 1) {
            set(GuiLayout.pageNextSlot(back), Buttons.nextPage(page + 2), Click.of(() -> {
                page++;
                refresh();
            }));
        }
    }
}
