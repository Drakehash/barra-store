package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Basket;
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
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * The sell chest: a double chest whose first 45 slots take items and whose last row holds the buttons.
 * Items only ever leave it in one of three ways: sold (and paid) in one step, given back, or taken out by the player.
 */
final class SellGui {
    /** Item slots 0..44; the button row is 45..53. */
    static final int AREA = 45;
    static final int SLOT_LIST = 45;
    static final int SLOT_SELL = 49;
    static final int SLOT_CLOSE = 53;

    private final SellShopPlugin plugin;

    SellGui(SellShopPlugin plugin) {
        this.plugin = plugin;
    }

    void open(Player p) {
        SellHolder holder = new SellHolder(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, 54, plugin.component("gui.sell-title"));
        holder.inventory = inv;
        ItemStack filler = plugin.button(Material.GRAY_STAINED_GLASS_PANE, "gui.filler", null);
        for (int slot = AREA; slot < 54; slot++) inv.setItem(slot, filler);
        inv.setItem(SLOT_LIST, plugin.button(Material.BOOK, "gui.list-button", "gui.list-button-lore"));
        inv.setItem(SLOT_CLOSE, plugin.button(Material.BARRIER, "gui.close-button", null));
        refresh(holder);
        plugin.sessions().put(p.getUniqueId(), holder);
        p.openInventory(inv); // an older sell chest of this player closes (and is settled) by this
    }

    // ------------------------------------------------------------------------------------------------ the SELL button

    /** What a chest full of things is worth to one player: the money, and what it would be at the normal price. */
    record Quote(Basket basket, long normalCents) {}

    /**
     * Adds up how many of each kind there are, then prices each kind as a whole: the bulk price counts every item of a kind together,
     * whichever slot it is in, and starts from what this player sold lately.
     */
    Quote quote(UUID player, Map<String, Integer> counts) {
        Basket basket = new Basket();
        long normal = 0;
        Prices prices = plugin.prices();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            long unit = prices.book.unitCents(e.getKey());
            basket.addValue(e.getKey(), e.getValue(), plugin.worth(player, e.getKey(), e.getValue()));
            normal = Math.addExact(normal, Money.times(unit, e.getValue()));
        }
        return new Quote(basket, normal);
    }

    /** How many of each priced kind are in the chest. */
    Map<String, Integer> count(Inventory inv) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Prices prices = plugin.prices();
        for (int i = 0; i < AREA; i++) {
            ItemStack s = inv.getItem(i);
            String key = prices.keyOf(s);
            if (key != null) counts.merge(key, s.getAmount(), Math::addExact);
        }
        return counts;
    }

    void refresh(SellHolder holder) {
        holder.getInventory().setItem(SLOT_SELL, sellButton(quote(holder.owner, count(holder.getInventory()))));
    }

    /** Updates the SELL button after the click that is being processed has finished (the chest changes after the event). */
    void queueRefresh(SellHolder holder) {
        if (holder.refreshQueued) return;
        holder.refreshQueued = true;
        Bukkit.getScheduler().runTask(plugin, () -> {
            holder.refreshQueued = false;
            if (!holder.settled) refresh(holder);
        });
    }

    private ItemStack sellButton(Quote quote) {
        Basket basket = quote.basket();
        ItemStack it = new ItemStack(Material.LIME_DYE);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plugin.component("gui.sell-button"));
        List<Component> lore = new ArrayList<>();
        if (basket.isEmpty()) {
            for (String line : plugin.strings("gui.sell-button-empty-lore")) lore.add(plugin.comp(line));
        } else {
            String items = String.valueOf(basket.items());
            String total = Money.format(basket.total(), plugin.symbol());
            for (String line : plugin.strings("gui.sell-button-lore")) {
                if (line.trim().equals("<lines>")) lore.addAll(breakdown(basket));
                else lore.add(plugin.comp(line, "items", items, "total", total));
            }
            if (quote.normalCents() > basket.total()) {
                long percent = basket.total() * 100 / quote.normalCents();
                lore.add(Component.empty());
                for (String line : plugin.strings("gui.sell-bulk-lore")) {
                    lore.add(plugin.comp(line, "percent", String.valueOf(percent), "normal", Money.format(quote.normalCents(), plugin.symbol())));
                }
            }
        }
        lore.add(plugin.comp(plugin.str(plugin.sellOnClose() ? "gui.close-note-sell" : "gui.close-note-return")));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private List<Component> breakdown(Basket basket) {
        int max = Math.max(0, plugin.getConfig().getInt("settings.breakdown-lines", 6));
        List<Basket.Line> lines = basket.sorted();
        List<Component> out = new ArrayList<>();
        for (int i = 0; i < Math.min(max, lines.size()); i++) {
            Basket.Line l = lines.get(i);
            out.add(plugin.comp(plugin.str("gui.sell-line"), "amount", String.valueOf(l.amount()), "item", plugin.prices().nameTag(l.key()),
                "value", Money.format(l.cents(), plugin.symbol())));
        }
        if (lines.size() > max) out.add(plugin.comp(plugin.str("gui.sell-more"), "more", String.valueOf(lines.size() - max)));
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the buttons

    void pressSell(Player p, SellHolder holder) {
        sell(p, holder, true);
        refresh(holder);
        queueRefresh(holder);
    }

    /** Gives the items back first (nothing is ever sold by looking at the price list), then opens it a tick later. */
    void pressList(Player p, SellHolder holder) {
        if (returnAll(p, holder) > 0) plugin.msg(p, "returned");
        refresh(holder);
        Bukkit.getScheduler().runTask(plugin, () -> plugin.catalogGui().open(p, 0, Catalog.Filter.ALL));
    }

    void pressClose(Player p) {
        Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
    }

    // ------------------------------------------------------------------------------------------------ selling and giving back

    /**
     * Sells everything in the chest that has a price: the items are taken out, then the money is paid; if it can't be paid, the items
     * are given back. Anything in the chest that can't be sold goes back to the player too.
     *
     * @return true when something was sold
     */
    boolean sell(Player p, SellHolder holder, boolean tellWhenEmpty) {
        Inventory inv = holder.getInventory();
        Prices prices = plugin.prices();

        // 1. work out what is there, changing nothing
        Basket basket;
        Map<String, Integer> counts = new LinkedHashMap<>();
        List<Integer> soldSlots = new ArrayList<>(), otherSlots = new ArrayList<>();
        try {
            for (int i = 0; i < AREA; i++) {
                ItemStack s = inv.getItem(i);
                if (s == null || s.getType().isAir()) continue;
                String key = prices.keyOf(s);
                if (key == null) {
                    otherSlots.add(i);
                } else {
                    counts.merge(key, s.getAmount(), Math::addExact);
                    soldSlots.add(i);
                }
            }
            basket = quote(p.getUniqueId(), counts).basket();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not add up the sell chest of " + p.getName() + "; nothing was changed.", e);
            return false;
        }

        // 2. take everything out of the chest
        List<ItemStack> sold = take(inv, soldSlots), others = take(inv, otherSlots);
        if (sold.isEmpty()) {
            give(p, others);
            if (tellWhenEmpty) plugin.msg(p, "nothing-to-sell");
            return false;
        }

        // 3. pay; if that fails the items go back
        boolean paid = false;
        VaultEco eco = plugin.economy();
        if (eco != null) {
            try {
                paid = eco.deposit(p, Money.dollars(basket.total()));
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Paying " + p.getName() + " failed.", t);
            }
        }
        give(p, others);
        if (!paid) {
            give(p, sold);
            plugin.msg(p, "no-economy");
            return false;
        }

        // 4. remember it for the bulk price, and tell them (the sale is done, so nothing here may undo it)
        try {
            plugin.recordSale(p.getUniqueId(), counts);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not remember the sale of " + p.getName() + " for the bulk price", e);
        }
        try {
            String total = Money.format(basket.total(), plugin.symbol());
            plugin.msg(p, "sold", "items", String.valueOf(basket.items()), "total", total);
            if (plugin.getConfig().getBoolean("settings.log-sales", true)) {
                StringBuilder what = new StringBuilder();
                for (Basket.Line l : basket.sorted()) what.append(what.length() == 0 ? "" : ", ").append(l.amount()).append("x ").append(l.key());
                plugin.getLogger().info(p.getName() + " sold " + what + " for " + total);
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not announce the sale to " + p.getName(), e);
        }
        return true;
    }

    /** Gives everything in the chest back. @return how many stacks were given back */
    int returnAll(Player p, SellHolder holder) {
        Inventory inv = holder.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < AREA; i++) {
            ItemStack s = inv.getItem(i);
            if (s != null && !s.getType().isAir()) slots.add(i);
        }
        List<ItemStack> back = take(inv, slots);
        give(p, back);
        return back.size();
    }

    /** The chest was closed (by the player, by a teleport, by leaving...): sell or give back, once. */
    void settleClose(Player p, SellHolder holder) {
        if (holder.settled) return;
        holder.settled = true;
        try {
            if (plugin.sellOnClose()) sell(p, holder, false);
            else if (returnAll(p, holder) > 0) plugin.msg(p, "returned");
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Closing the sell chest of " + p.getName() + " failed; giving everything back.", e);
            returnAll(p, holder);
        }
    }

    /** The plugin is being switched off: give everything back (never sell, the economy may be going away too). */
    void shutdown(Player p, SellHolder holder) {
        if (holder.settled) return;
        holder.settled = true;
        if (returnAll(p, holder) > 0) plugin.msg(p, "returned");
    }

    private static List<ItemStack> take(Inventory inv, List<Integer> slots) {
        List<ItemStack> out = new ArrayList<>();
        for (int slot : slots) {
            ItemStack s = inv.getItem(slot);
            if (s == null || s.getType().isAir()) continue;
            out.add(s.clone());
            inv.setItem(slot, null);
        }
        return out;
    }

    /** Puts the items into the player's inventory; whatever doesn't fit is dropped at their feet. */
    static void give(Player p, Collection<ItemStack> items) {
        for (ItemStack s : items) {
            if (s == null || s.getType().isAir()) continue;
            if (p.isDead()) {
                p.getWorld().dropItem(p.getLocation(), s);
                continue;
            }
            for (ItemStack left : p.getInventory().addItem(s).values()) p.getWorld().dropItem(p.getLocation(), left);
        }
    }
}
