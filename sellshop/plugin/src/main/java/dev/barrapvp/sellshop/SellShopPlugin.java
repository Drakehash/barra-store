package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.Money;
import dev.barrapvp.sellshop.core.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * SellShop: /shop opens a double chest where woods and ores are sold for server money, /shop list opens the price list of every item in
 * the game. The money goes through Vault, so it works with whatever economy the server has (EssentialsX...).
 */
public final class SellShopPlugin extends JavaPlugin implements TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Prices prices;
    private VaultEco eco;
    private SellGui sellGui;
    private CatalogGui catalogGui;
    private final Map<UUID, SellHolder> sessions = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();
        loadPrices();
        sellGui = new SellGui(this);
        catalogGui = new CatalogGui(this);
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);

        PluginCommand shop = getCommand("shop");
        if (shop != null) {
            shop.setTabCompleter(this);
            takeOverShop(shop);
        }
        // Vault's economy may register after this plugin, so look for it once the server has finished starting.
        Bukkit.getScheduler().runTask(this, () -> {
            if (economy() == null) getLogger().severe("No Vault economy found. Install Vault and an economy plugin (EssentialsX works); until then /shop gives items back instead of selling them.");
            else getLogger().info("Paying through Vault.");
        });
    }

    @Override
    public void onDisable() {
        // Event handlers don't run any more once this method has started, so give back what is inside every open sell chest ourselves.
        for (SellHolder holder : new ArrayList<>(sessions.values())) {
            Player p = Bukkit.getPlayer(holder.owner);
            if (p != null) {
                sellGui.shutdown(p, holder);
                p.closeInventory();
            }
        }
        sessions.clear();
    }

    // ------------------------------------------------------------------------------------------------ pieces the windows use

    Prices prices() { return prices; }
    SellGui sellGui() { return sellGui; }
    CatalogGui catalogGui() { return catalogGui; }
    Map<UUID, SellHolder> sessions() { return sessions; }

    /** The server's economy, looked up again each time until it is found. */
    VaultEco economy() {
        if (eco == null) eco = VaultEco.find();
        return eco;
    }

    boolean sellOnClose() { return getConfig().getBoolean("settings.sell-on-close", true); }

    String symbol() { return getConfig().getString("settings.currency-symbol", "$"); }

    /** A text from the config, or "" when it isn't there. */
    String str(String path) { return getConfig().getString(path, ""); }

    List<String> strings(String path) { return getConfig().getStringList(path); }

    /** MiniMessage text for item names and lore: not italic unless the text says so. */
    Component comp(String template, String... keyValues) {
        return MM.deserialize("<!i>" + Text.fill(template, keyValues));
    }

    Component component(String path, String... keyValues) {
        return comp(str(path), keyValues);
    }

    List<Component> components(String path) {
        List<Component> out = new ArrayList<>();
        for (String line : strings(path)) out.add(comp(line));
        return out;
    }

    /** A button for a window: a name from the config and, if lorePath is given, lore lines from the config. */
    ItemStack button(Material material, String namePath, String lorePath) {
        ItemStack it = new ItemStack(material);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(component(namePath));
        if (lorePath != null) meta.lore(components(lorePath));
        it.setItemMeta(meta);
        return it;
    }

    /** A chat message from the config's messages section, with the prefix. */
    void msg(CommandSender to, String key, String... keyValues) {
        String text = str("messages." + key);
        if (text.isEmpty()) return;
        to.sendMessage(MM.deserialize(str("messages.prefix") + Text.fill(text, keyValues)));
    }

    private void loadPrices() {
        prices = Prices.load(getConfig(), getLogger());
        int custom = prices.customs.size();
        getLogger().info("Loaded " + prices.book.size() + " prices (" + custom + " custom resource" + (custom == 1 ? "" : "s")
            + ", multiplier " + prices.book.multiplier() + ").");
        if (!prices.skipped.isEmpty()) {
            getLogger().info("Skipped " + prices.skipped.size() + " price" + (prices.skipped.size() == 1 ? "" : "s")
                + " for items this Minecraft version doesn't have: " + String.join(", ", prices.skipped));
        }
    }

    // ------------------------------------------------------------------------------------------------ the /shop command

    /**
     * An old shop plugin may already own /shop. Taking it over here, while the plugins are still starting, makes it work at once
     * (the command list is sent to players after this). The other plugin keeps its own name-prefixed command, like /simpleshop:shop.
     */
    private void takeOverShop(PluginCommand mine) {
        if (!getConfig().getBoolean("settings.takeover-command", true)) return;
        try {
            Map<String, Command> known = Bukkit.getCommandMap().getKnownCommands();
            Command current = known.get("shop");
            if (current == null || current == mine) return;
            String owner = current instanceof PluginCommand pc ? pc.getPlugin().getName() : current.getClass().getSimpleName();
            known.put("shop", mine);
            getLogger().info(owner + " had /shop, so SellShop took it over (that command still works as /" + owner.toLowerCase(Locale.ROOT) + ":shop). "
                + "Set takeover-command to false in config.yml to leave it alone.");
        } catch (RuntimeException e) {
            getLogger().warning("Could not take over /shop from another plugin: " + e);
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "", "sell", "open" -> {
                if (player(sender) instanceof Player p) openSell(p);
            }
            case "list", "prices" -> {
                if (player(sender) instanceof Player p) catalogGui.open(p, pageArg(args), filterArg(args));
            }
            case "price", "check" -> price(sender, args);
            case "reload" -> {
                if (!sender.hasPermission("sellshop.admin")) {
                    msg(sender, "no-permission");
                    return true;
                }
                reloadConfig();
                loadPrices();
                msg(sender, "reloaded", "count", String.valueOf(prices.book.size()));
            }
            default -> msg(sender, "usage");
        }
        return true;
    }

    private Player player(CommandSender sender) {
        if (sender instanceof Player p) return p;
        msg(sender, "players-only");
        return null;
    }

    /** Opens the sell chest, if this player may sell here. */
    void openSell(Player p) {
        if (!worldAllowed(p)) {
            msg(p, "wrong-world");
            return;
        }
        GameMode mode = p.getGameMode();
        if ((mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) && !getConfig().getBoolean("settings.allow-creative", false)) {
            msg(p, "creative");
            return;
        }
        sellGui.open(p);
    }

    private boolean worldAllowed(Player p) {
        List<String> worlds = getConfig().getStringList("settings.worlds");
        if (worlds.isEmpty()) return true;
        String here = p.getWorld().getName();
        for (String w : worlds) if (w.equalsIgnoreCase(here)) return true;
        return false;
    }

    /** /shop list [page] [sellable|not] */
    private static int pageArg(String[] args) {
        for (int i = 1; i < args.length; i++) {
            try {
                return Math.max(0, Integer.parseInt(args[i]) - 1);
            } catch (NumberFormatException ignored) {
                // not a number
            }
        }
        return 0;
    }

    private static Catalog.Filter filterArg(String[] args) {
        for (int i = 1; i < args.length; i++) {
            String a = args[i].toLowerCase(Locale.ROOT);
            if (a.equals("sellable") || a.equals("sell")) return Catalog.Filter.SELLABLE;
            if (a.equals("not") || a.equals("unsellable") || a.equals("notsellable")) return Catalog.Filter.NOT_SELLABLE;
        }
        return Catalog.Filter.ALL;
    }

    /** /shop price [item]: the price of an item by name, or of the item in the main hand. */
    private void price(CommandSender sender, String[] args) {
        String symbol = symbol();
        if (args.length >= 2) {
            String input = args[1];
            Prices.Custom custom = prices.customById(input);
            if (custom != null) {
                priceMessage(sender, prices.nameTag(custom.key), prices.book.unitCents(custom.key), custom.material.getMaxStackSize(), symbol);
                return;
            }
            Material m = Material.matchMaterial(input);
            if (m == null || m.isLegacy() || m.isAir() || !m.isItem()) {
                msg(sender, "unknown-item", "input", MM.escapeTags(input));
                return;
            }
            priceMessage(sender, prices.nameTag(m), prices.plainCents(m), m.getMaxStackSize(), symbol);
            return;
        }
        if (!(sender instanceof Player p)) {
            msg(sender, "players-only");
            return;
        }
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            msg(p, "price-hold");
            return;
        }
        String key = prices.keyOf(hand);
        if (key != null) {
            priceMessage(p, prices.nameTag(key), prices.book.unitCents(key), hand.getMaxStackSize(), symbol);
        } else if (hand.hasItemMeta() && prices.isPriced(hand.getType())) {
            msg(p, "price-modified");
        } else {
            msg(p, "price-not", "item", prices.nameTag(hand.getType()));
        }
    }

    private void priceMessage(CommandSender to, String itemTag, long unitCents, int maxStack, String symbol) {
        if (unitCents <= 0) {
            msg(to, "price-not", "item", itemTag);
            return;
        }
        msg(to, "price-sellable", "item", itemTag, "price", Money.format(unitCents, symbol), "amount", String.valueOf(maxStack),
            "total", Money.format(Money.times(unitCents, maxStack), symbol));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String start = args[0].toLowerCase(Locale.ROOT);
            List<String> subs = new ArrayList<>(List.of("list", "price"));
            if (sender.hasPermission("sellshop.admin")) subs.add("reload");
            for (String s : subs) if (s.startsWith(start)) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("price")) {
            String start = args[1].toLowerCase(Locale.ROOT);
            for (String n : prices.names()) {
                if (n.startsWith(start)) out.add(n);
                if (out.size() >= 40) break;
            }
        } else if (args.length >= 2 && (args[0].equalsIgnoreCase("list") || args[0].equalsIgnoreCase("prices"))) {
            String start = args[args.length - 1].toLowerCase(Locale.ROOT);
            for (String s : List.of("sellable", "not")) if (s.startsWith(start)) out.add(s);
        }
        return out;
    }
}
