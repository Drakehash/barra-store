package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.Money;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * The buy shop (/shop): a double chest with a purple frame, cobwebs and name tags in the middle and potion ingredients under them.
 * Nothing in it can be taken out. A click on an item buys it: the money is taken first, then the items are handed over; if they can't
 * be (they always fit, the room is checked first) the money is paid back.
 */
final class ShopGui {
    static final int SLOT_INFO = 4;
    static final int SLOT_SELL = 45;
    static final int SLOT_CLOSE = 49;
    static final int SLOT_LIST = 53;
    /** Where the label of the lower section goes, when no item sits there. */
    static final int SLOT_LABEL = 22;

    /** One thing for sale. */
    record Item(String id, Material material, long cents, int slot) {}

    private final SellShopPlugin plugin;
    private List<Item> items = List.of();
    private final Map<Integer, Item> bySlot = new HashMap<>();

    ShopGui(SellShopPlugin plugin) {
        this.plugin = plugin;
    }

    List<Item> items() { return items; }

    Item itemAt(int slot) { return bySlot.get(slot); }

    // ------------------------------------------------------------------------------------------------ loading shop.items

    /** A slot an item may sit in: inside the frame (rows 2 to 5, columns 2 to 8). */
    static boolean validSlot(int slot) {
        return slot >= 9 && slot <= 44 && slot % 9 >= 1 && slot % 9 <= 7;
    }

    /** Reads shop.items from the config. Anything wrong with an entry is logged, and only that entry is left out. */
    void load(Prices prices) {
        List<Item> out = new ArrayList<>();
        Map<Integer, String> taken = new HashMap<>();
        // An older config.yml has no shop: section. Bukkit then hands out an empty section for it (not the jar's), so ask the jar's own
        // copy: the shop works the day the plugin is updated, without anybody editing the file. (Asked before anything else touches the path.)
        ConfigurationSection sec = null;
        if (plugin.getConfig().contains("shop.items", true)) {
            sec = plugin.getConfig().getConfigurationSection("shop.items");
        } else if (plugin.getConfig().getDefaults() != null) {
            sec = plugin.getConfig().getDefaults().getConfigurationSection("shop.items");
        }
        if (sec != null) {
            for (String id : sec.getKeys(false)) {
                ConfigurationSection c = sec.getConfigurationSection(id);
                String where = "shop.items." + id;
                if (c == null) {
                    plugin.getLogger().warning(where + " is not a section with a material, a price and a slot, so it is left out.");
                    continue;
                }
                Material m = Material.matchMaterial(c.getString("material", id));
                if (m == null || m.isLegacy() || m.isAir() || !m.isItem()) {
                    plugin.getLogger().warning(where + ".material is not an item on this server (" + c.getString("material", id) + "), so it is left out.");
                    continue;
                }
                long cents = Money.parse(c.get("price"));
                if (cents <= 0) {
                    plugin.getLogger().warning(where + ".price is not a valid price (" + c.get("price") + "), so it is left out.");
                    continue;
                }
                int slot = c.getInt("slot", -1);
                if (!validSlot(slot)) {
                    plugin.getLogger().warning(where + ".slot must be inside the frame: 10 to 16, 19 to 25, 28 to 34 or 37 to 43 (it is " + c.get("slot") + "), so it is left out.");
                    continue;
                }
                if (taken.containsKey(slot)) {
                    plugin.getLogger().warning(where + ".slot " + slot + " is already used by " + taken.get(slot) + ", so it is left out.");
                    continue;
                }
                long sells = prices.plainCents(m);
                if (sells >= cents) {
                    plugin.getLogger().severe(where + " costs " + Money.format(cents, plugin.symbol()) + " but sells for " + Money.format(sells, plugin.symbol())
                        + " in /sell, which would print money. It is left out: make the shop price higher than the sell price.");
                    continue;
                }
                taken.put(slot, id);
                out.add(new Item(id, m, cents, slot));
            }
        }
        items = List.copyOf(out);
        bySlot.clear();
        for (Item it : items) bySlot.put(it.slot(), it);
    }

    // ------------------------------------------------------------------------------------------------ the window

    void open(Player p) {
        ShopHolder holder = new ShopHolder();
        Inventory inv = Bukkit.createInventory(holder, 54, plugin.component("shop.title"));
        holder.inventory = inv;
        render(inv, p);
        p.openInventory(inv);
    }

    private Material pane(String path, Material fallback) {
        Material m = Material.matchMaterial(plugin.str(path));
        return m == null || m.isLegacy() || m.isAir() || !m.isItem() ? fallback : m;
    }

    private ItemStack plain(Material m) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plugin.comp(" "));
        it.setItemMeta(meta);
        return it;
    }

    private void render(Inventory inv, Player p) {
        ItemStack frame = plain(pane("shop.frame-material", Material.PURPLE_STAINED_GLASS_PANE));
        ItemStack back = plain(pane("shop.background-material", Material.BLACK_STAINED_GLASS_PANE));
        ItemStack divider = plain(pane("shop.divider-material", Material.MAGENTA_STAINED_GLASS_PANE));
        for (int slot = 0; slot < 54; slot++) {
            boolean edge = slot < 9 || slot >= 45 || slot % 9 == 0 || slot % 9 == 8;
            inv.setItem(slot, edge ? frame : back);
        }
        for (int slot = 19; slot <= 25; slot++) inv.setItem(slot, divider);
        inv.setItem(SLOT_LABEL, plugin.button(Material.CAULDRON, "shop.label", "shop.label-lore"));
        for (Item it : items) inv.setItem(it.slot(), display(it));
        inv.setItem(SLOT_SELL, plugin.button(Material.CHEST, "shop.to-sell", "shop.to-sell-lore"));
        inv.setItem(SLOT_CLOSE, plugin.button(Material.BARRIER, "gui.close-button", null));
        inv.setItem(SLOT_LIST, plugin.button(Material.BOOK, "gui.list-button", "shop.list-lore"));
        inv.setItem(SLOT_INFO, info(p));
    }

    private int amount(String path, int fallback, Material m) {
        int n = plugin.getConfig().getInt(path, fallback);
        return Math.max(1, Math.min(n, m.getMaxStackSize()));
    }

    /** How many a click of this kind buys: shop.click-amounts.left / right / shift, never more than a full stack. */
    int amountFor(ClickType type, Material m) {
        return switch (type) {
            case LEFT -> amount("shop.click-amounts.left", 1, m);
            case RIGHT -> amount("shop.click-amounts.right", 8, m);
            case SHIFT_LEFT, SHIFT_RIGHT -> amount("shop.click-amounts.shift", 64, m);
            default -> 0;
        };
    }

    private ItemStack display(Item item) {
        ItemStack it = new ItemStack(item.material());
        ItemMeta meta = it.getItemMeta();
        String symbol = plugin.symbol();
        int left = amountFor(ClickType.LEFT, item.material());
        int right = amountFor(ClickType.RIGHT, item.material());
        int shift = amountFor(ClickType.SHIFT_LEFT, item.material());
        List<Component> lore = new ArrayList<>();
        for (String line : plugin.strings("shop.item-lore")) {
            lore.add(plugin.comp(line, "price", Money.format(item.cents(), symbol),
                "left", String.valueOf(left), "left-total", Money.format(Money.times(item.cents(), left), symbol),
                "right", String.valueOf(right), "right-total", Money.format(Money.times(item.cents(), right), symbol),
                "shift", String.valueOf(shift), "shift-total", Money.format(Money.times(item.cents(), shift), symbol)));
        }
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    private ItemStack info(Player p) {
        ItemStack it = new ItemStack(Material.EMERALD);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plugin.component("shop.balance-name"));
        String balance = plugin.str("shop.balance-none");
        VaultEco eco = plugin.economy();
        if (eco != null) {
            try {
                balance = Money.format(Money.cents(eco.balance(p)), plugin.symbol());
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Could not read the balance of " + p.getName(), e);
            }
        }
        List<Component> lore = new ArrayList<>();
        for (String line : plugin.strings("shop.balance-lore")) lore.add(plugin.comp(line, "balance", balance));
        meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    // ------------------------------------------------------------------------------------------------ clicks

    /** A real press on a slot of the shop window. */
    void click(Player p, ShopHolder holder, int slot, ClickType type) {
        switch (slot) {
            case SLOT_SELL -> Bukkit.getScheduler().runTask(plugin, () -> plugin.openSell(p));
            case SLOT_CLOSE -> Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            case SLOT_LIST -> Bukkit.getScheduler().runTask(plugin, () -> plugin.catalogGui().open(p, 0, Catalog.Filter.ALL));
            default -> {
                Item item = bySlot.get(slot);
                if (item != null) buy(p, holder, item, amountFor(type, item.material()));
            }
        }
    }

    /** How many of this plain item fit into the player's inventory (the 36 normal slots), counting the free room in matching stacks. */
    static int room(Player p, Material m) {
        ItemStack probe = new ItemStack(m);
        int max = m.getMaxStackSize();
        long room = 0;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (ItemStack s : contents) {
            if (s == null || s.getType().isAir()) room += max;
            else if (probe.isSimilar(s)) room += Math.max(0, max - s.getAmount());
        }
        return (int) Math.min(room, Integer.MAX_VALUE);
    }

    private void buy(Player p, ShopHolder holder, Item item, int want) {
        if (want <= 0) return;
        if (!plugin.shopWorldAllowed(p)) {
            plugin.msg(p, "wrong-world");
            return;
        }
        VaultEco eco = plugin.economy();
        if (eco == null) {
            plugin.msg(p, "shop-no-economy");
            return;
        }
        String symbol = plugin.symbol();
        String itemTag = plugin.prices().nameTag(item.material());
        long balance;
        try {
            balance = Money.cents(eco.balance(p));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read the balance of " + p.getName(), e);
            plugin.msg(p, "shop-no-economy");
            return;
        }
        int room = room(p, item.material());
        long afford = Money.affordable(balance, item.cents());
        if (room <= 0) {
            plugin.msg(p, "shop-full");
            return;
        }
        if (afford <= 0) {
            plugin.msg(p, "shop-poor", "item", itemTag, "price", Money.format(item.cents(), symbol), "balance", Money.format(balance, symbol));
            return;
        }
        int n = (int) Math.min(want, Math.min(afford, room));
        long cost = Money.times(item.cents(), n);

        boolean charged = false;
        try {
            charged = eco.withdraw(p, Money.dollars(cost));
        } catch (Throwable t) {
            plugin.getLogger().log(Level.SEVERE, "Charging " + p.getName() + " failed.", t);
            plugin.msg(p, "shop-no-economy");
            return;
        }
        if (!charged) {
            plugin.msg(p, "shop-poor", "item", itemTag, "price", Money.format(item.cents(), symbol), "balance", Money.format(balance, symbol));
            return;
        }

        // the room was counted first, so this always fits; if it somehow doesn't, the rest is paid back (or dropped if even that fails)
        int left = 0;
        try {
            ItemStack stack = new ItemStack(item.material(), n);
            for (ItemStack rest : p.getInventory().addItem(stack).values()) left += rest.getAmount();
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Handing " + n + "x " + item.material() + " to " + p.getName() + " failed.", e);
            left = n;
        }
        if (left > 0) {
            boolean refunded = false;
            try {
                refunded = eco.deposit(p, Money.dollars(Money.times(item.cents(), left)));
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Paying " + p.getName() + " back failed.", t);
            }
            if (!refunded) SellGui.give(p, List.of(new ItemStack(item.material(), left)));
            n -= left;
            cost = Money.times(item.cents(), n);
        }

        try {
            if (n <= 0) plugin.msg(p, "shop-full");
            if (n > 0) {
                plugin.msg(p, "shop-bought", "amount", String.valueOf(n), "item", itemTag, "total", Money.format(cost, symbol));
                if (n < want) plugin.msg(p, afford <= room ? "shop-short-money" : "shop-short-room", "got", String.valueOf(n), "wanted", String.valueOf(want));
                if (plugin.getConfig().getBoolean("shop.log-purchases", true)) {
                    plugin.getLogger().info(p.getName() + " bought " + n + "x " + item.material().name() + " for " + Money.format(cost, symbol));
                }
            }
            holder.getInventory().setItem(SLOT_INFO, info(p));
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not announce the purchase to " + p.getName(), e);
        }
    }
}
