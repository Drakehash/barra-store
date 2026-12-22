package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Impair;
import dev.barrapvp.gamble.core.Money;
import dev.barrapvp.gamble.core.Stake;
import dev.barrapvp.gamble.core.Text;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Gamble: two players who stand near each other can play blackjack, poker, a coin flip or Russian roulette for server money. {@code /gamble request
 * <game> <player> [amount]} asks, {@code /gamble accept} says yes. The stakes are held from the moment the game starts and the winner is paid through
 * Vault. Drink and drugs from The Depths make a player clumsier, blurrier and slower at the table.
 */
public final class GamblePlugin extends JavaPlugin implements TabExecutor {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private Settings settings;
    private Bank bank;
    private Gfx gfx;
    private Depths depths;
    private VaultEco eco;
    /** Where the dice come from. A field so a test can make them known. */
    RandomGenerator rng = new java.security.SecureRandom();

    /** Every player who is at a table, by id (both seats of a game point at the same game). */
    private final Map<UUID, Session> sessions = new HashMap<>();
    final List<Request> requests = new ArrayList<>();
    final Map<UUID, BetPicker> pickers = new HashMap<>();
    /** The players a revolver killed this tick: the death message says why. */
    final Set<UUID> shot = new HashSet<>();
    private int second;
    private int taskId = -1;

    /** A question one player has asked another: "play this game for this much?". */
    record Request(String id, Settings.Game game, UUID from, UUID to, String fromName, String toName, long cents, int expiresAt) {}

    // ------------------------------------------------------------------------------------------------ start and stop

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();
        loadSettings();
        gfx = new Gfx(this);
        depths = new Depths(this);
        bank = new Bank(this, getDataFolder().toPath().resolve("ledger.txt"));
        getServer().getPluginManager().registerEvents(new GuiListener(this), this);
        PluginCommand cmd = getCommand("gamble");
        if (cmd != null) { cmd.setExecutor(this); cmd.setTabCompleter(this); }
        Bukkit.getScheduler().runTaskTimer(this, this::everySecond, 20L, 20L);
        // Vault's economy may register after this plugin: look for it once the server has finished starting, then pay whatever is still owed
        Bukkit.getScheduler().runTask(this, () -> {
            if (economy() == null) getLogger().severe("No Vault economy found. Install Vault and an economy plugin (EssentialsX works); until then nobody can start a game.");
            else {
                getLogger().info("Paying through Vault.");
                if (bank.owes()) bank.payAll();
            }
        });
        getLogger().info("Games on: " + enabledGames());
    }

    @Override
    public void onDisable() {
        // handlers and timers have stopped: give every open game's money back ourselves
        for (Session s : new ArrayList<>(new HashSet<>(sessions.values()))) {
            try { s.cancel(); } catch (RuntimeException e) { getLogger().severe("Could not cancel " + s.id + ": " + e); }
        }
        sessions.clear();
        for (BetPicker p : new ArrayList<>(pickers.values())) p.owner.closeInventory();
        pickers.clear();
        requests.clear();
        if (bank != null) bank.payAll();
    }

    private String enabledGames() {
        List<String> on = new ArrayList<>();
        for (Settings.Game g : Settings.Game.values()) if (settings.rules(g).enabled()) on.add(g.name().toLowerCase(Locale.ROOT));
        return on.isEmpty() ? "none" : String.join(", ", on);
    }

    void loadSettings() {
        settings = Settings.read(getConfig());
        for (String p : settings.problems) getLogger().warning("config.yml: " + p);
    }

    // ------------------------------------------------------------------------------------------------ pieces

    Settings settings() { return settings; }
    Bank bank() { return bank; }
    Gfx gfx() { return gfx; }
    RandomGenerator rng() { return rng; }
    Map<UUID, Session> sessions() { return sessions; }

    /** The economy right now (looked up every time: an economy plugin that was reloaded or replaced is found again, one that went away is not used any more). */
    VaultEco economy() {
        eco = VaultEco.find(eco);
        return eco;
    }

    String symbol() { return settings.symbol; }

    String text(String path) { return getConfig().getString(path, ""); }

    List<String> texts(String path) { return getConfig().getStringList(path); }

    /** MiniMessage text for names, lore and chat: not italic unless the text says so. */
    Component comp(String template, String... kv) { return MM.deserialize("<!i>" + Text.fill(template, kv)); }

    Component comp(String template) { return MM.deserialize("<!i>" + template); }

    List<Component> lines(String path, String... kv) {
        List<Component> out = new ArrayList<>();
        for (String l : texts(path)) out.add(comp(l, kv));
        return out;
    }

    /** A message from config.yml with the prefix in front. */
    void msg(CommandSender to, String key, String... kv) {
        String t = text("messages." + key);
        if (t.isEmpty()) return;
        to.sendMessage(comp(text("messages.prefix") + t, kv));
    }

    String money(long cents) { return Money.format(cents, settings.symbol); }

    void later(int ticks, Runnable r) { Bukkit.getScheduler().runTaskLater(this, r, Math.max(1, ticks)); }

    void logGame(Session s, String what) {
        if (settings.logGames) getLogger().info("[" + s.id + "] " + s.names[0] + " vs " + s.names[1] + " for " + money(s.stake) + " each: " + what);
    }

    /** What drink and drugs are doing to this player (nothing when the server turned that off). */
    Impair.Profile profileOf(Player p) {
        if (!settings.impairmentOn) return Impair.Profile.SOBER;
        try { return Impair.of(depths.levels(p)); } catch (RuntimeException e) { return Impair.Profile.SOBER; }
    }

    boolean worldAllowed(Player p) {
        if (settings.worlds.isEmpty()) return true;
        String w = p.getWorld().getName();
        for (String allowed : settings.worlds) if (allowed.equalsIgnoreCase(w)) return true;
        return false;
    }

    Session sessionOf(UUID id) { return sessions.get(id); }

    boolean busy(UUID id) { return sessions.containsKey(id); }

    // ------------------------------------------------------------------------------------------------ every second

    private void everySecond() {
        second++;
        for (Session s : new ArrayList<>(new HashSet<>(sessions.values()))) {
            try { s.tick(); } catch (RuntimeException e) { getLogger().log(java.util.logging.Level.SEVERE, "A " + s.game + " table failed (" + s.id + "): the game is cancelled and the stakes are paid back.", e); s.cancel(); }
        }
        for (Request r : new ArrayList<>(requests)) {
            if (second < r.expiresAt()) continue;
            requests.remove(r);
            Player from = Bukkit.getPlayer(r.from()), to = Bukkit.getPlayer(r.to());
            if (from != null) msg(from, "request-expired-from", "player", r.toName());
            if (to != null) msg(to, "request-expired-to", "player", r.fromName());
        }
        if (second % 30 == 0 && bank.owes()) bank.payAll();
    }

    int clock() { return second; }

    /** A game is over: its players are free again. */
    void ended(Session s) {
        sessions.remove(s.ids[0], s);
        sessions.remove(s.ids[1], s);
    }

    // ------------------------------------------------------------------------------------------------ commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) { help(sender); return true; }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "request", "challenge", "play" -> request(sender, args);
            case "accept", "yes" -> accept(sender, args);
            case "decline", "deny", "no" -> decline(sender, args);
            case "cancel" -> cancelRequest(sender);
            case "leave", "quit", "forfeit" -> leave(sender);
            case "resume", "table" -> resume(sender);
            case "models" -> models(sender, args);
            case "reload" -> reload(sender);
            default -> help(sender);
        }
        return true;
    }

    private void help(CommandSender to) {
        for (String line : texts("messages.help")) to.sendMessage(comp(line));
    }

    static Settings.Game parseGame(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "blackjack", "bj", "21" -> Settings.Game.BLACKJACK;
            case "coinflip", "coin", "flip", "cf" -> Settings.Game.COINFLIP;
            case "poker", "holdem", "texas" -> Settings.Game.POKER;
            case "roulette", "russianroulette", "russian", "rr" -> Settings.Game.ROULETTE;
            default -> null;
        };
    }

    /** The name a game goes by in messages. */
    String gameName(Settings.Game g) { return text("games." + g.name().toLowerCase(Locale.ROOT) + ".name").isEmpty() ? g.name().toLowerCase(Locale.ROOT) : text("games." + g.name().toLowerCase(Locale.ROOT) + ".name"); }

    Player findPlayer(String name) {
        for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().equalsIgnoreCase(name)) return p;
        return null;
    }

    /** Why two players cannot play: a message key (with {@code -you} or {@code -them} added), who it is about, and the placeholders. null subject: about both. */
    record Problem(String key, Player subject, String[] kv) {}

    private static Problem problem(String key, Player subject, String... kv) { return new Problem(key, subject, kv); }

    void report(Player viewer, Problem p) {
        if (p.subject() == null) msg(viewer, p.key(), p.kv());
        else {
            List<String> kv = new ArrayList<>(List.of("player", p.subject().getName()));
            kv.addAll(List.of(p.kv()));
            msg(viewer, p.key() + (p.subject().getUniqueId().equals(viewer.getUniqueId()) ? "-you" : "-them"), kv.toArray(new String[0]));
        }
    }

    /** Everything that has to be true for these two to play this game for this much (cents 0: the amount is not known yet). */
    Problem check(Player from, Player to, Settings.Game game, long cents) {
        Settings.GameRules rules = settings.rules(game);
        if (!rules.enabled()) return problem("game-disabled", null, "game", gameName(game));
        if (from.getUniqueId().equals(to.getUniqueId())) return problem("self", null);
        for (Player p : List.of(from, to)) {
            if (!p.hasPermission("gamble.play")) return problem("no-permission", p);
            if (!worldAllowed(p)) return problem("world-not-allowed", p);
            if (busy(p.getUniqueId())) return problem("busy", p);
            if (p.isDead()) return problem("dead", p);
            if (settings.impairmentOn && settings.refuseScore > 0 && profileOf(p).score() >= settings.refuseScore) return problem("too-impaired", p);
        }
        if (!from.getWorld().equals(to.getWorld())) return problem("too-far", null, "distance", String.valueOf((int) settings.requestDistance));
        if (from.getLocation().distanceSquared(to.getLocation()) > settings.requestDistance * settings.requestDistance) return problem("too-far", null, "distance", String.valueOf((int) settings.requestDistance));
        if (cents > 0) {
            if (cents < rules.minStake()) return problem("stake-low", null, "min", money(rules.minStake()));
            if (cents > rules.maxStake()) return problem("stake-high", null, "max", money(rules.maxStake()));
            VaultEco e = economy();
            if (e == null) return problem("no-economy", null);
            for (Player p : List.of(from, to)) {
                try {
                    if (Money.cents(e.balance(p)) < cents) return problem("poor", p, "amount", money(cents));
                } catch (RuntimeException ex) {
                    getLogger().log(java.util.logging.Level.SEVERE, "Reading the balance of " + p.getName() + " failed.", ex);
                    return problem("economy-error", null);
                }
            }
        }
        return null;
    }

    private void request(CommandSender sender, String[] args) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        if (!me.hasPermission("gamble.play")) { msg(me, "no-permission-you"); return; }
        if (args.length < 3) { msg(me, "usage-request"); return; }
        Settings.Game game = parseGame(args[1]);
        if (game == null) { msg(me, "game-unknown", "games", "blackjack, coinflip, poker, roulette"); return; }
        Player target = findPlayer(args[2]);
        if (target == null) { msg(me, "player-not-found", "player", args[2]); return; }
        long cents = 0;
        if (args.length >= 4) {
            cents = Stake.parse(args[3]);
            if (cents <= 0) { msg(me, "bad-amount", "amount", args[3]); return; }
        }
        if (requests.stream().anyMatch(r -> r.from().equals(me.getUniqueId()))) { msg(me, "pending-self"); return; }
        Problem p = check(me, target, game, cents);
        if (p != null) { report(me, p); return; }
        if (cents == 0) { new BetPicker(this, me, target, game).open(); return; }
        sendRequest(me, target, game, cents);
    }

    /** Called when the chip picker is confirmed (the amount is known): the same checks again, then the question is asked. */
    void sendRequest(Player me, Player target, Settings.Game game, long cents) {
        if (requests.stream().anyMatch(r -> r.from().equals(me.getUniqueId()))) { msg(me, "pending-self"); return; }
        Problem p = check(me, target, game, cents);
        if (p != null) { report(me, p); return; }
        Request r = new Request(Long.toHexString(rng.nextLong() & 0xFFFFFFL), game, me.getUniqueId(), target.getUniqueId(), me.getName(), target.getName(), cents, second + settings.requestSeconds);
        requests.add(r);
        String[] kv = {"player", target.getName(), "from", me.getName(), "game", gameName(game), "amount", money(cents), "seconds", String.valueOf(settings.requestSeconds)};
        msg(me, "request-sent", kv);
        msg(target, "request-received", kv);
        Fx.sound(target, org.bukkit.Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
        Fx.title(target, comp(text("messages.title-request"), kv), comp(text("messages.subtitle-request"), kv), 5, 50, 10);
    }

    private List<Request> requestsTo(Player me) {
        List<Request> out = new ArrayList<>();
        for (Request r : requests) if (r.to().equals(me.getUniqueId())) out.add(r);
        return out;
    }

    /** The request the player means: the only one, or the one from the named player. null (with a message) when there is not exactly one. */
    private Request pick(Player me, String[] args) {
        List<Request> mine = requestsTo(me);
        if (mine.isEmpty()) { msg(me, "no-requests"); return null; }
        if (args.length >= 2) {
            for (Request r : mine) if (r.fromName().equalsIgnoreCase(args[1])) return r;
            msg(me, "no-request-from", "player", args[1]);
            return null;
        }
        if (mine.size() > 1) {
            List<String> names = new ArrayList<>();
            for (Request r : mine) names.add(r.fromName());
            msg(me, "many-requests", "players", String.join(", ", names));
            return null;
        }
        return mine.get(0);
    }

    private void accept(CommandSender sender, String[] args) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        Request r = pick(me, args);
        if (r == null) return;
        requests.remove(r);
        Player from = Bukkit.getPlayer(r.from());
        if (from == null || !from.isOnline()) { msg(me, "request-gone", "player", r.fromName()); return; }
        Problem p = check(from, me, r.game(), r.cents());
        if (p != null) {
            msg(me, "could-not-start");
            msg(from, "could-not-start");
            report(me, p);
            report(from, p);
            return;
        }
        start(from, me, r.game(), r.cents());
    }

    /** Takes both stakes and sits both players down. */
    void start(Player from, Player to, Settings.Game game, long cents) {
        Session s = switch (game) {
            case BLACKJACK -> new BlackjackSession(this, from, to, cents);
            case COINFLIP -> new CoinSession(this, from, to, cents);
            case POKER -> new PokerSession(this, from, to, cents);
            case ROULETTE -> new RouletteSession(this, from, to, cents);
        };
        Bank.Held h = bank.holdBoth(s.id, from, to, cents);
        if (!h.ok()) {
            Player who = h.seat() == 0 ? from : to;
            for (Player v : List.of(from, to)) {
                msg(v, "could-not-start");
                switch (h.fail()) {
                    case NO_ECONOMY -> msg(v, "no-economy");
                    case POOR -> report(v, problem("poor", who, "amount", money(cents)));
                    default -> msg(v, "economy-error");
                }
            }
            return;
        }
        closePicker(from);
        closePicker(to);
        sessions.put(from.getUniqueId(), s);
        sessions.put(to.getUniqueId(), s);
        requests.removeIf(q -> q.from().equals(from.getUniqueId()) || q.from().equals(to.getUniqueId()) || q.to().equals(from.getUniqueId()) || q.to().equals(to.getUniqueId()));
        logGame(s, "started");
        try {
            s.build();
            s.started = true;
            s.begin();
        } catch (RuntimeException e) {
            getLogger().log(java.util.logging.Level.SEVERE, "Starting a " + game + " table failed: the stakes are paid back.", e);
            s.cancel();
        }
    }

    private void decline(CommandSender sender, String[] args) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        Request r = pick(me, args);
        if (r == null) return;
        requests.remove(r);
        msg(me, "request-declined-you", "player", r.fromName());
        Player from = Bukkit.getPlayer(r.from());
        if (from != null) msg(from, "request-declined-them", "player", me.getName());
    }

    private void cancelRequest(CommandSender sender) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        boolean any = false;
        for (Request r : new ArrayList<>(requests)) {
            if (!r.from().equals(me.getUniqueId())) continue;
            any = true;
            requests.remove(r);
            Player to = Bukkit.getPlayer(r.to());
            if (to != null) msg(to, "request-cancelled-to", "player", me.getName());
        }
        BetPicker bp = pickers.get(me.getUniqueId());
        if (bp != null) { any = true; closePicker(me); }
        msg(me, any ? "request-cancelled-you" : "no-outgoing");
    }

    private void leave(CommandSender sender) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        Session s = sessions.get(me.getUniqueId());
        if (s == null) { msg(me, "not-in-game"); return; }
        s.leave(s.seatOf(me.getUniqueId()), false);
    }

    private void resume(CommandSender sender) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        Session s = sessions.get(me.getUniqueId());
        if (s == null) {
            BetPicker bp = pickers.get(me.getUniqueId());
            if (bp != null) { bp.open(); return; }
            msg(me, "not-in-game");
            return;
        }
        int seat = s.seatOf(me.getUniqueId());
        s.render(seat);
        s.open(seat);
    }

    private void models(CommandSender sender, String[] args) {
        if (!(sender instanceof Player me)) { msg(sender, "only-players"); return; }
        if (args.length >= 2) {
            switch (args[1].toLowerCase(Locale.ROOT)) {
                case "on", "true" -> gfx.override(me.getUniqueId(), true);
                case "off", "false" -> gfx.override(me.getUniqueId(), false);
                case "auto" -> gfx.override(me.getUniqueId(), null);
                default -> { msg(me, "usage-models"); return; }
            }
        }
        Boolean o = gfx.overrideOf(me.getUniqueId());
        msg(me, "models-state", "state", o == null ? "auto" : o ? "on" : "off", "showing", gfx.custom(me) ? "the resource pack pictures" : "plain items");
    }

    private void reload(CommandSender sender) {
        if (!sender.hasPermission("gamble.admin")) { msg(sender, "no-permission-you"); return; }
        reloadConfig();
        loadSettings();
        msg(sender, "reloaded", "games", enabledGames(), "problems", String.valueOf(settings.problems.size()));
    }

    void closePicker(Player p) {
        BetPicker bp = pickers.remove(p.getUniqueId());
        if (bp != null && p.getOpenInventory() != null && p.getOpenInventory().getTopInventory().getHolder() instanceof GambleHolder h && h.picker == bp) p.closeInventory();
    }

    // ------------------------------------------------------------------------------------------------ players leaving and joining

    /** A player logged off: their requests end, and so does any game they are in (the usual rule for walking away from the table). */
    void quit(Player p) {
        UUID id = p.getUniqueId();
        for (Request r : new ArrayList<>(requests)) {
            if (r.from().equals(id)) { requests.remove(r); Player to = Bukkit.getPlayer(r.to()); if (to != null) msg(to, "request-cancelled-to", "player", p.getName()); }
            else if (r.to().equals(id)) { requests.remove(r); Player from = Bukkit.getPlayer(r.from()); if (from != null) msg(from, "request-declined-them", "player", p.getName()); }
        }
        pickers.remove(id);
        Session s = sessions.get(id);
        if (s != null) s.leave(s.seatOf(id), true);
        gfx.forget(id);
    }

    /** Pays what a failed payment left owed to this player. */
    void joined(Player p) {
        UUID id = p.getUniqueId();
        long due = bank.ledger().owedTo(id);
        if (due <= 0) return;
        boolean toldBefore = bank.wasTold(id);                       // then the bank announces the payment itself
        if (bank.pay(id) && !toldBefore) msg(p, "paid-owed", "amount", money(due));
    }

    // ------------------------------------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            out.addAll(List.of("request", "accept", "decline", "cancel", "leave", "resume", "models"));
            if (sender.hasPermission("gamble.admin")) out.add("reload");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("request")) {
            for (Settings.Game g : Settings.Game.values()) if (settings.rules(g).enabled()) out.add(g.name().toLowerCase(Locale.ROOT));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("request")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (!(sender instanceof Player me && me.getUniqueId().equals(p.getUniqueId()))) out.add(p.getName());
        } else if (args.length == 4 && args[0].equalsIgnoreCase("request")) {
            for (long c : settings.chips) out.add(String.valueOf(c / 100));
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("accept") || args[0].equalsIgnoreCase("decline")) && sender instanceof Player me) {
            for (Request r : requestsTo(me)) out.add(r.fromName());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("models")) {
            out.addAll(List.of("on", "off", "auto"));
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }
}
