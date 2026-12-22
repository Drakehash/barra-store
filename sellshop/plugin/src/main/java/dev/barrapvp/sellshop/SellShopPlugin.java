package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.Curve;
import dev.barrapvp.sellshop.core.Money;
import dev.barrapvp.sellshop.core.Pressure;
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
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * SellShop: /sell opens a double chest where woods and ores are sold for server money (the more of one thing is sold at once, the
 * less each pays), /sell list opens the price list of every item in the game, and /shop opens the shop where cobwebs, name tags and
 * potion ingredients are bought. The money goes through Vault, so it works with whatever economy the server has (EssentialsX...).
 */
public final class SellShopPlugin extends JavaPlugin implements TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Prices prices;
    private VaultEco eco;
    private SellGui sellGui;
    private CatalogGui catalogGui;
    private ShopGui shopGui;
    private final Map<UUID, SellHolder> sessions = new HashMap<>();

    /** The bulk price, and what each player has sold lately (so selling in small bits doesn't dodge it). */
    private Curve curve = Curve.off();
    private double recoverPerMinute = 8;
    private final Map<UUID, Pressure> pressure = new HashMap<>();
    /** The clock for the bulk price. A field so the tests can move time. */
    LongSupplier clock = System::currentTimeMillis;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();
        sellGui = new SellGui(this);
        catalogGui = new CatalogGui(this);
        shopGui = new ShopGui(this);
        loadPrices();
        loadSold();
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        getServer().getPluginManager().registerEvents(new CommandGuard(this), this);

        for (String name : List.of("sell", "shop")) {
            PluginCommand command = getCommand(name);
            if (command != null) {
                command.setTabCompleter(this);
                takeOver(command);
            }
        }
        // Vault's economy may register after this plugin, so look for it once the server has finished starting.
        Bukkit.getScheduler().runTask(this, () -> {
            if (economy() == null) getLogger().severe("No Vault economy found. Install Vault and an economy plugin (EssentialsX works); until then /sell gives items back instead of selling them and /shop can not sell anything.");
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
        saveSold();
    }

    // ------------------------------------------------------------------------------------------------ pieces the windows use

    Prices prices() { return prices; }
    SellGui sellGui() { return sellGui; }
    CatalogGui catalogGui() { return catalogGui; }
    ShopGui shopGui() { return shopGui; }
    Curve curve() { return curve; }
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
        loadCurve();
        shopGui.load(prices);
        getLogger().info("The shop sells " + shopGui.items().size() + " item" + (shopGui.items().size() == 1 ? "" : "s") + ".");
    }

    // ------------------------------------------------------------------------------------------------ the bulk price

    private int percentBp(ConfigurationSection s, String key, double fallbackPercent) {
        double v = s.getDouble(key, fallbackPercent);
        if (Double.isNaN(v) || v < 0 || v > 100) {
            getLogger().warning("dynamic-pricing." + key + " must be from 0 to 100 (it is " + s.get(key) + "), using " + fallbackPercent + " instead.");
            v = fallbackPercent;
        }
        return (int) Math.round(v * 100);
    }

    private int wholeNumber(ConfigurationSection s, String key, int fallback, int min) {
        int v = s.getInt(key, fallback);
        if (v < min) {
            getLogger().warning("dynamic-pricing." + key + " must be at least " + min + " (it is " + s.get(key) + "), using " + fallback + " instead.");
            v = fallback;
        }
        return v;
    }

    /** Reads dynamic-pricing from the config; a missing or broken part falls back to its default and says so. */
    private void loadCurve() {
        ConfigurationSection s = getConfig().getConfigurationSection("dynamic-pricing");
        if (s == null || !s.getBoolean("enabled", true)) {
            curve = Curve.off();
            getLogger().info("Bulk pricing is off: every item pays the same price however many are sold.");
            return;
        }
        curve = new Curve(true, wholeNumber(s, "full-price-amount", 64, 0), wholeNumber(s, "step-size", 64, 1),
            percentBp(s, "drop-percent-per-step", 10), percentBp(s, "minimum-percent", 40));
        double rate = s.getDouble("recover-per-minute", 8);
        if (Double.isNaN(rate) || Double.isInfinite(rate) || rate < 0) {
            getLogger().warning("dynamic-pricing.recover-per-minute must be 0 or more (it is " + s.get("recover-per-minute") + "), using 8 instead.");
            rate = 8;
        }
        recoverPerMinute = rate;
        getLogger().info("Bulk pricing is on: " + curve.freeAmount() + " of an item pay full price, then every " + curve.stepSize()
            + " more pay " + (curve.dropBp() / 100.0) + "% less, down to " + (curve.minBp() / 100.0) + "% (" + recoverPerMinute + " items come back per minute).");
    }

    /** Items of this kind this player sold lately (after recovering). */
    double soldLately(UUID player, String key) {
        Pressure p = pressure.get(player);
        return p == null ? 0 : p.current(key, clock.getAsLong(), recoverPerMinute);
    }

    /** What these items are worth to this player now, in cents: the curve starts from what they sold lately. */
    long worth(UUID player, String key, int amount) {
        return curve.value(prices.book.unitCents(key), soldLately(player, key), amount);
    }

    /** Remembers a finished sale, so the next one starts from a lower price. */
    void recordSale(UUID player, Map<String, Integer> sold) {
        if (!curve.enabled() || sold.isEmpty()) return;
        long now = clock.getAsLong();
        Pressure p = pressure.computeIfAbsent(player, k -> new Pressure());
        for (Map.Entry<String, Integer> e : sold.entrySet()) p.add(e.getKey(), e.getValue(), now, recoverPerMinute);
        saveSold();
    }

    private File soldFile() {
        return new File(getDataFolder(), "sold.yml");
    }

    /** What players sold lately is kept over restarts, so a restart is not a way around the bulk price. */
    private void loadSold() {
        pressure.clear();
        File f = soldFile();
        if (!f.isFile()) return;
        try {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            ConfigurationSection players = y.getConfigurationSection("players");
            if (players == null) return;
            for (String id : players.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(id);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                Pressure p = new Pressure();
                for (String line : players.getStringList(id)) {
                    int b = line.lastIndexOf(';'), a = b < 0 ? -1 : line.lastIndexOf(';', b - 1);
                    if (a <= 0) continue;
                    try {
                        p.put(line.substring(0, a), Double.parseDouble(line.substring(a + 1, b)), Long.parseLong(line.substring(b + 1)));
                    } catch (NumberFormatException ignored) {
                        // a damaged line is skipped
                    }
                }
                if (!p.isEmpty()) pressure.put(uuid, p);
            }
        } catch (RuntimeException e) {
            getLogger().log(java.util.logging.Level.WARNING, "Could not read sold.yml; everybody starts with full prices.", e);
            pressure.clear();
        }
    }

    private void saveSold() {
        long now = clock.getAsLong();
        YamlConfiguration y = new YamlConfiguration();
        pressure.values().forEach(p -> p.prune(now, recoverPerMinute));
        pressure.values().removeIf(Pressure::isEmpty);
        for (Map.Entry<UUID, Pressure> e : pressure.entrySet()) {
            List<String> lines = new ArrayList<>();
            for (Map.Entry<String, Pressure.Entry> x : e.getValue().entries().entrySet()) {
                lines.add(x.getKey() + ";" + x.getValue().amount() + ";" + x.getValue().atMillis());
            }
            y.set("players." + e.getKey(), lines);
        }
        try {
            getDataFolder().mkdirs();
            y.save(soldFile());
        } catch (IOException | RuntimeException e) {
            getLogger().log(java.util.logging.Level.WARNING, "Could not save sold.yml (bulk prices will start fresh after a restart).", e);
        }
    }

    // ------------------------------------------------------------------------------------------------ the /sell and /shop commands

    /**
     * An old shop plugin (or EssentialsX, which has its own /sell) may already own the command. Taking it over here, while the plugins
     * are still starting, makes ours work at once (the command list is sent to players after this). The other plugin keeps its own
     * name-prefixed command, like /simpleshop:shop.
     */
    /** Claims /sell (and its /sellshop alias) and /shop again, then refreshes players' command lists. Safe to call any time. */
    void claimCommands() {
        boolean changed = false;
        for (String name : List.of("sell", "shop")) {
            PluginCommand command = getCommand(name);
            if (command != null) changed |= takeOver(command);
        }
        PluginCommand sell = getCommand("sell");
        if (sell != null && getConfig().getBoolean("settings.takeover-command", true)) {
            Map<String, Command> known = Bukkit.getCommandMap().getKnownCommands();
            if (known.get("sellshop") != sell) { known.put("sellshop", sell); changed = true; }
        }
        if (changed) Bukkit.getOnlinePlayers().forEach(Player::updateCommands);
    }

    private boolean takeOver(PluginCommand mine) {
        if (!getConfig().getBoolean("settings.takeover-command", true)) return false;
        String name = mine.getName();
        try {
            Map<String, Command> known = Bukkit.getCommandMap().getKnownCommands();
            Command current = known.get(name);
            if (current == mine) return false;
            if (current == null) { known.put(name, mine); return true; }
            String owner = current instanceof PluginCommand pc ? pc.getPlugin().getName() : current.getClass().getSimpleName();
            known.put(name, mine);
            getLogger().info(owner + " had /" + name + ", so SellShop took it over (that command still works as /" + owner.toLowerCase(Locale.ROOT) + ":" + name + "). "
                + "Set takeover-command to false in config.yml to leave it alone.");
            return true;
        } catch (RuntimeException e) {
            getLogger().warning("Could not take over /" + name + " from another plugin: " + e);
            return false;
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean shopCommand = command.getName().equalsIgnoreCase("shop");
        switch (sub) {
            case "" -> {
                if (player(sender) instanceof Player p) {
                    if (shopCommand) openShop(p);
                    else openSell(p);
                }
            }
            case "sell", "open" -> {
                if (player(sender) instanceof Player p) openSell(p);
            }
            case "shop", "buy" -> {
                if (player(sender) instanceof Player p) openShop(p);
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
                msg(sender, "reloaded", "count", String.valueOf(prices.book.size()), "shop", String.valueOf(shopGui.items().size()));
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

    /** Opens the buy shop, if it is open in this world. */
    void openShop(Player p) {
        if (!shopWorldAllowed(p)) {
            msg(p, "wrong-world");
            return;
        }
        shopGui.open(p);
    }

    private boolean worldAllowed(Player p) {
        return inWorlds(p, getConfig().getStringList("settings.worlds"));
    }

    /** The buy shop's own world list (shop.worlds); when that is empty it follows settings.worlds. */
    boolean shopWorldAllowed(Player p) {
        List<String> own = getConfig().getStringList("shop.worlds");
        return inWorlds(p, own.isEmpty() ? getConfig().getStringList("settings.worlds") : own);
    }

    private static boolean inWorlds(Player p, List<String> worlds) {
        if (worlds.isEmpty()) return true;
        String here = p.getWorld().getName();
        for (String w : worlds) if (w.equalsIgnoreCase(here)) return true;
        return false;
    }

    /** /sell list [page] [sellable|not] */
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

    /** /sell price [item]: the price of an item by name, or of the item in the main hand. */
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
        String bulk = curve.enabled() ? Text.fill(str("messages.price-bulk"), "free", String.valueOf(curve.freeAmount())) : "";
        msg(to, "price-sellable", "item", itemTag, "price", Money.format(unitCents, symbol), "amount", String.valueOf(maxStack),
            "total", Money.format(curve.value(unitCents, 0, maxStack), symbol), "bulk", bulk);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            String start = args[0].toLowerCase(Locale.ROOT);
            List<String> subs = new ArrayList<>(List.of("list", "price", command.getName().equalsIgnoreCase("shop") ? "sell" : "shop"));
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
