package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.Money;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * The price list: every item in the game, 45 to a page, each with "Sellable" and its price (or "Not sellable") under its name.
 * Nothing in it can be taken out; the bottom row has the page buttons.
 */
final class CatalogGui {
    static final int PER_PAGE = 45;
    static final int SLOT_PREV = 45;
    static final int SLOT_FILTER = 46;
    static final int SLOT_INFO = 49;
    static final int SLOT_SELL = 52;
    static final int SLOT_NEXT = 53;

    private final SellShopPlugin plugin;

    CatalogGui(SellShopPlugin plugin) {
        this.plugin = plugin;
    }

    void open(Player p, int page, Catalog.Filter filter) {
        CatalogHolder holder = new CatalogHolder();
        holder.filter = filter;
        holder.page = Math.max(0, page);
        Inventory inv = Bukkit.createInventory(holder, 54, plugin.component("gui.list-title"));
        holder.inventory = inv;
        render(holder);
        p.openInventory(inv);
    }

    /** Fills the window with the current page. Used for the first draw and for every page or filter change. */
    void render(CatalogHolder holder) {
        List<Catalog.Entry> view = Catalog.filter(plugin.prices().catalog, holder.filter);
        int pages = Catalog.pages(view.size(), PER_PAGE);
        holder.page = Catalog.clamp(holder.page, pages);
        Inventory inv = holder.getInventory();
        int from = holder.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE; i++) {
            int index = from + i;
            inv.setItem(i, index < view.size() ? item(view.get(index)) : null);
        }

        ItemStack filler = plugin.button(Material.GRAY_STAINED_GLASS_PANE, "gui.filler", null);
        for (int slot = PER_PAGE; slot < 54; slot++) inv.setItem(slot, filler);
        if (holder.page > 0) inv.setItem(SLOT_PREV, plugin.button(Material.ARROW, "gui.prev", null));
        if (holder.page < pages - 1) inv.setItem(SLOT_NEXT, plugin.button(Material.ARROW, "gui.next", null));
        inv.setItem(SLOT_FILTER, filterButton(holder.filter));
        inv.setItem(SLOT_INFO, infoButton(holder.page + 1, pages, view.size()));
        inv.setItem(SLOT_SELL, plugin.button(Material.CHEST, "gui.to-sell", "gui.to-sell-lore"));
    }

    /** A press on one of the buttons in the bottom row. */
    void click(Player p, CatalogHolder holder, int slot) {
        switch (slot) {
            case SLOT_PREV -> {
                holder.page--;
                render(holder);
            }
            case SLOT_NEXT -> {
                holder.page++;
                render(holder);
            }
            case SLOT_FILTER -> {
                holder.filter = holder.filter.next();
                holder.page = 0;
                render(holder);
            }
            case SLOT_SELL -> Bukkit.getScheduler().runTask(plugin, () -> plugin.openSell(p));
            default -> { }
        }
    }

    // ------------------------------------------------------------------------------------------------ pieces

    private ItemStack item(Catalog.Entry entry) {
        ItemStack it = plugin.prices().display(entry);
        if (it == null) return null;
        ItemMeta meta = it.getItemMeta();
        meta.lore(lore(entry, it.getMaxStackSize()));
        it.setItemMeta(meta);
        return it;
    }

    /** The lines under an item's name: whether it sells, and for how much. */
    private List<Component> lore(Catalog.Entry entry, int maxStack) {
        List<Component> lore = new ArrayList<>();
        lore.add(Component.empty());
        if (entry.custom()) {
            String tag = plugin.str("lore.custom");
            if (!tag.isEmpty()) lore.add(plugin.comp(tag));
        }
        if (entry.sellable()) {
            String symbol = plugin.symbol();
            lore.add(plugin.comp(plugin.str("lore.sellable")));
            lore.add(plugin.comp(plugin.str("lore.price"), "price", Money.format(entry.unitCents(), symbol)));
            if (maxStack > 1) {
                lore.add(plugin.comp(plugin.str("lore.stack"), "amount", String.valueOf(maxStack),
                    "total", Money.format(plugin.curve().value(entry.unitCents(), 0, maxStack), symbol)));
            }
            if (plugin.curve().enabled()) lore.add(plugin.comp(plugin.str("lore.bulk"), "free", String.valueOf(plugin.curve().freeAmount())));
        } else {
            lore.add(plugin.comp(plugin.str("lore.not-sellable")));
        }
        return lore;
    }

    private ItemStack filterButton(Catalog.Filter filter) {
        String label = plugin.str(switch (filter) {
            case ALL -> "gui.filter-all";
            case SELLABLE -> "gui.filter-sellable";
            case NOT_SELLABLE -> "gui.filter-not";
        });
        ItemStack it = new ItemStack(Material.HOPPER);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plugin.comp(plugin.str("gui.filter-name"), "filter", label));
        meta.lore(plugin.components("gui.filter-lore"));
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack infoButton(int page, int pages, int shown) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plugin.comp(plugin.str("gui.page-info"), "page", String.valueOf(page), "pages", String.valueOf(pages)));
        List<Component> lore = new ArrayList<>();
        for (String line : plugin.strings("gui.page-info-lore")) lore.add(plugin.comp(line, "shown", String.valueOf(shown)));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }
}
