package dev.barrapvp.bounty;

import dev.barrapvp.bounty.core.BountyBook;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class BountyPlugin extends JavaPlugin implements Listener, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final BountyBook book = new BountyBook();
    private final Set<UUID> hidden = new HashSet<>();
    private final Map<UUID, Scoreboard> boards = new HashMap<>();
    private VaultEco eco;
    private File dataFile;
    private List<String> worlds = List.of();
    private List<String> sidebarWorlds = List.of();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();
        worlds = getConfig().getStringList("worlds");
        sidebarWorlds = getConfig().getStringList("sidebar.worlds");
        dataFile = new File(getDataFolder(), "bounties.yml");
        loadData();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("bounty")).setTabCompleter(this);
        // Vault's economy may register after us, so look it up once the server has started.
        Bukkit.getScheduler().runTask(this, () -> {
            eco = VaultEco.find();
            if (eco == null) getLogger().severe("No Vault economy found. Install Vault and EssentialsX (or another economy).");
        });
        Bukkit.getScheduler().runTaskTimer(this, this::refreshAll, 20L, Math.max(5, getConfig().getLong("sidebar.update-ticks", 20)));
    }

    @Override
    public void onDisable() {
        saveData();
        for (Player p : Bukkit.getOnlinePlayers()) if (boards.containsKey(p.getUniqueId())) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        boards.clear();
    }

    // ---------- data ----------

    private void loadData() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection s = y.getConfigurationSection("bounties");
        if (s != null) for (String k : s.getKeys(false)) {
            try {
                double amt = s.getDouble(k + ".amount");
                if (amt > 0) book.add(UUID.fromString(k), s.getString(k + ".name", "?"), amt);
            } catch (IllegalArgumentException ignored) {}
        }
        for (String k : y.getStringList("hidden-sidebar")) {
            try { hidden.add(UUID.fromString(k)); } catch (IllegalArgumentException ignored) {}
        }
    }

    private void saveData() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Double> e : book.all().entrySet()) {
            y.set("bounties." + e.getKey() + ".name", book.name(e.getKey()));
            y.set("bounties." + e.getKey() + ".amount", e.getValue());
        }
        List<String> h = new ArrayList<>();
        for (UUID u : hidden) h.add(u.toString());
        y.set("hidden-sidebar", h);
        try { y.save(dataFile); } catch (IOException e) { getLogger().warning("Could not save bounties.yml: " + e.getMessage()); }
    }

    private boolean inWorld(Player p) { return listed(worlds, p); }

    /** Sidebar worlds; an empty list means every world. */
    private boolean showsSidebar(Player p) { return sidebarWorlds.isEmpty() || listed(sidebarWorlds, p); }

    private static boolean listed(List<String> list, Player p) {
        String w = p.getWorld().getName();
        for (String s : list) if (s.equalsIgnoreCase(w)) return true;
        return false;
    }

    // ---------- messages ----------

    private String raw(String key) { return getConfig().getString("messages." + key, ""); }

    private Component fmt(String template, String... kv) {
        String s = template;
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace("<" + kv[i] + ">", kv[i + 1]);
        return MM.deserialize(s);
    }

    private void send(CommandSender to, String key, String... kv) {
        String t = raw(key);
        if (!t.isEmpty()) to.sendMessage(fmt(raw("prefix") + t, kv));
    }

    private void broadcast(String key, String... kv) {
        String t = raw(key);
        if (!t.isEmpty()) Bukkit.broadcast(fmt(raw("prefix") + t, kv));
    }

    // ---------- commands ----------

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        String sub = a.length == 0 ? "" : a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "", "top", "list" -> { showTop(s); return true; }
            case "check" -> {
                if (a.length < 2) { send(s, "usage"); return true; }
                OfflinePlayer t = findPlayer(a[1]);
                if (t == null) { send(s, "unknown-player", "player", a[1]); return true; }
                double amt = book.get(t.getUniqueId());
                send(s, amt > 0 ? "check" : "check-none", "player", nameOf(t), "amount", BountyBook.format(amt));
                return true;
            }
            case "toggle", "sidebar" -> {
                if (!(s instanceof Player p)) return true;
                if (!hidden.remove(p.getUniqueId())) hidden.add(p.getUniqueId());
                saveData();
                refresh(p);
                send(p, hidden.contains(p.getUniqueId()) ? "sidebar-off" : "sidebar-on");
                return true;
            }
            case "remove" -> {
                if (!s.hasPermission("bounty.admin")) { send(s, "no-permission"); return true; }
                if (a.length < 2) { send(s, "usage"); return true; }
                OfflinePlayer t = findPlayer(a[1]);
                if (t == null) { send(s, "unknown-player", "player", a[1]); return true; }
                double amt = book.claim(t.getUniqueId());
                saveData();
                send(s, "removed", "player", nameOf(t), "amount", BountyBook.format(amt));
                return true;
            }
            case "reload" -> {
                if (!s.hasPermission("bounty.admin")) { send(s, "no-permission"); return true; }
                reloadConfig();
                worlds = getConfig().getStringList("worlds");
                sidebarWorlds = getConfig().getStringList("sidebar.worlds");
                for (Player p : Bukkit.getOnlinePlayers()) { boards.remove(p.getUniqueId()); refresh(p); }
                send(s, "reloaded");
                return true;
            }
            case "set", "add", "place" -> { return place(s, Arrays.copyOfRange(a, 1, a.length)); }
            default -> { return place(s, a); } // /bounty <player> <amount>
        }
    }

    private boolean place(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) { send(s, "players-only"); return true; }
        if (a.length < 2) { send(s, "usage"); return true; }
        if (eco == null) { send(s, "no-economy"); return true; }
        OfflinePlayer t = findPlayer(a[0]);
        if (t == null) { send(s, "unknown-player", "player", a[0]); return true; }
        if (t.getUniqueId().equals(p.getUniqueId())) { send(s, "not-self"); return true; }
        double amt = BountyBook.parse(a[1]);
        double min = getConfig().getDouble("min-amount", 100);
        if (amt < min) { send(s, "too-low", "min", BountyBook.format(min)); return true; }
        if (!eco.has(p, amt) || !eco.withdraw(p, amt)) { send(s, "not-enough", "amount", BountyBook.format(amt)); return true; }
        double total = book.add(t.getUniqueId(), nameOf(t), amt);
        saveData();
        broadcast("placed", "placer", p.getName(), "player", nameOf(t), "amount", BountyBook.format(amt), "total", BountyBook.format(total));
        refreshAll();
        return true;
    }

    private void showTop(CommandSender s) {
        List<UUID> top = book.top(getConfig().getInt("chat-top", 10));
        send(s, "top-header");
        if (top.isEmpty()) { send(s, "top-empty"); return; }
        int i = 1;
        for (UUID u : top) s.sendMessage(fmt(raw("top-line"), "pos", String.valueOf(i++), "player", book.name(u), "amount", BountyBook.format(book.get(u))));
    }

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer off = Bukkit.getOfflinePlayerIfCached(name);
        return off != null && off.hasPlayedBefore() ? off : null;
    }

    private String nameOf(OfflinePlayer p) { return p.getName() != null ? p.getName() : book.name(p.getUniqueId()); }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            List<String> opts = new ArrayList<>(List.of("top", "check", "toggle"));
            if (s.hasPermission("bounty.admin")) { opts.add("remove"); opts.add("reload"); }
            for (Player p : Bukkit.getOnlinePlayers()) opts.add(p.getName());
            for (String o : opts) if (o.toLowerCase(Locale.ROOT).startsWith(a[0].toLowerCase(Locale.ROOT))) out.add(o);
        } else if (a.length == 2 && Set.of("check", "remove", "set", "add", "place").contains(a[0].toLowerCase(Locale.ROOT))) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(a[1].toLowerCase(Locale.ROOT))) out.add(p.getName());
        } else if (a.length == 2 || a.length == 3) {
            out.addAll(List.of("1000", "5k", "10k", "50k"));
        }
        return out;
    }

    // ---------- claiming ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim) || !inWorld(victim)) return;
        double amt = book.claim(victim.getUniqueId());
        if (amt <= 0) return;
        if (eco == null || !eco.deposit(killer, amt)) {
            book.add(victim.getUniqueId(), victim.getName(), amt); // put it back rather than lose it
            return;
        }
        saveData();
        broadcast("claimed", "killer", killer.getName(), "player", victim.getName(), "amount", BountyBook.format(amt));
        refreshAll();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (book.get(e.getPlayer().getUniqueId()) > 0) book.rename(e.getPlayer().getUniqueId(), e.getPlayer().getName());
        Bukkit.getScheduler().runTaskLater(this, () -> refresh(e.getPlayer()), 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { boards.remove(e.getPlayer().getUniqueId()); }

    // ---------- sidebar ----------

    private void refreshAll() { for (Player p : Bukkit.getOnlinePlayers()) refresh(p); }

    private void refresh(Player p) {
        boolean show = getConfig().getBoolean("sidebar.enabled", true) && showsSidebar(p) && !hidden.contains(p.getUniqueId());
        Scoreboard board = boards.get(p.getUniqueId());
        if (!show) {
            if (board != null) {
                boards.remove(p.getUniqueId());
                if (p.getScoreboard() == board) p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }
            return;
        }
        if (board == null) {
            board = Bukkit.getScoreboardManager().getNewScoreboard();
            Objective o = board.registerNewObjective("bounty", Criteria.DUMMY, MM.deserialize(getConfig().getString("sidebar.title", "Bounties")));
            o.setDisplaySlot(DisplaySlot.SIDEBAR);
            o.numberFormat(NumberFormat.blank());
            boards.put(p.getUniqueId(), board);
        }
        if (p.getScoreboard() != board) p.setScoreboard(board);
        Objective o = board.getObjective("bounty");
        if (o == null) return;

        List<Component> lines = buildLines(p);
        // Entries are fixed ids ("l0", "l1"...) shown with a custom name, so the text can repeat and never flickers.
        Set<String> used = new HashSet<>();
        for (int i = 0; i < lines.size() && i < 15; i++) {
            String id = "l" + i;
            used.add(id);
            Score sc = o.getScore(id);
            sc.setScore(15 - i);
            sc.customName(lines.get(i));
        }
        for (String entry : new ArrayList<>(board.getEntries())) if (!used.contains(entry)) board.resetScores(entry);
    }

    private List<Component> buildLines(Player p) {
        ConfigurationSection s = getConfig().getConfigurationSection("sidebar");
        List<Component> out = new ArrayList<>();
        if (s == null) return out;
        String cash = BountyBook.format(eco == null ? 0 : eco.balance(p));
        String mine = BountyBook.format(book.get(p.getUniqueId()));
        List<String> rankColours = s.getStringList("rank-colours");
        int n = Math.max(1, Math.min(6, s.getInt("top", 5)));
        for (String row : s.getStringList("layout")) {
            if (row.equals("{top}")) {
                List<UUID> top = book.top(n);
                if (top.isEmpty()) out.add(fmt(s.getString("empty", "")));
                for (int i = 0; i < top.size(); i++) {
                    UUID u = top.get(i);
                    String colour = i < rankColours.size() ? rankColours.get(i) : "<gray>";
                    String name = book.name(u) + (u.equals(p.getUniqueId()) ? s.getString("you-mark", "") : "");
                    out.add(fmt(s.getString("entry", ""), "rank", colour, "pos", String.valueOf(i + 1), "player", name,
                            "amount", BountyBook.format(book.get(u))));
                }
            } else {
                out.add(fmt(row, "cash", cash, "mybounty", mine, "player", p.getName()));
            }
        }
        return out;
    }
}
