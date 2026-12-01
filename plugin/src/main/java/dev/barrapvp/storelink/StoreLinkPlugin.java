package dev.barrapvp.storelink;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/**
 * Polls the web store for paid orders and runs their commands as the console.
 *
 * Protocol (plain text, no JSON library needed):
 *   GET  {site}/api/plugin/pending   ->  ORDER\t<id>\t<player>\nCMD\t<command>\n ... END\n   (or "NONE\n")
 *   POST {site}/api/plugin/ack       <-  id=<id>&ok=1            (or ok=0&error=<why>)
 */
public final class StoreLinkPlugin extends JavaPlugin {

    private static final Pattern NAME = Pattern.compile("^\\.?[A-Za-z0-9_]{3,16}$");

    private HttpClient http;
    private String siteUrl;
    private String key;
    private List<String> allowed;
    private boolean requireJoined;
    private BukkitTask task;
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private long lastWarn = 0;

    /** One order as sent by the website. */
    static final class Order {
        final String id;
        final String player;
        final List<String> commands = new ArrayList<>();
        Order(String id, String player) { this.id = id; this.player = player; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadConfig();

        siteUrl = getConfig().getString("site-url", "").trim().replaceAll("/+$", "");
        key = getConfig().getString("key", "").trim();
        requireJoined = getConfig().getBoolean("require-player-joined", true);
        allowed = new ArrayList<>();
        for (String p : getConfig().getStringList("allowed-commands")) if (!p.isBlank()) allowed.add(p.toLowerCase(Locale.ROOT));
        int seconds = Math.max(5, Math.min(300, getConfig().getInt("poll-seconds", 10)));

        String problem = validateSettings(siteUrl, key, allowed);
        if (problem != null) {
            getLogger().severe(problem + " Fix config.yml and restart the server. BarraStoreLink is disabled.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        task = Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::poll, 100L, seconds * 20L);
        getLogger().info("Checking " + siteUrl + " for orders every " + seconds + "s. Allowed commands: " + allowed);
    }

    @Override
    public void onDisable() {
        if (task != null) task.cancel();
    }

    /** Returns an error message, or null if the settings are usable. */
    static String validateSettings(String siteUrl, String key, List<String> allowed) {
        if (!(siteUrl.startsWith("https://") || siteUrl.startsWith("http://")) || siteUrl.contains("your-store.example.com"))
            return "site-url is not set.";
        boolean local = siteUrl.startsWith("http://localhost") || siteUrl.startsWith("http://127.0.0.1");
        if (siteUrl.startsWith("http://") && !local)
            return "site-url must use https:// (your key and orders would be readable by anyone on the network).";
        if (key.length() < 24 || key.startsWith("paste-your"))
            return "key must be your PLUGIN_KEY (at least 24 characters).";
        if (allowed.isEmpty()) return "allowed-commands is empty, so nothing could ever be delivered.";
        return null;
    }

    /* ------------------------------------------------------------------ polling (async thread) */

    private void poll() {
        if (!busy.compareAndSet(false, true)) return;     // previous poll still running
        try {
            HttpResponse<String> res = http.send(
                    request("/api/plugin/pending").GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() == 401) { warnOnce("The website rejected the key. Check that key matches PLUGIN_KEY."); return; }
            if (res.statusCode() != 200) { warnOnce("Website answered HTTP " + res.statusCode() + "."); return; }

            for (Order order : parseOrders(res.body())) deliver(order);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            warnOnce("Could not reach the website: " + e.getMessage());
        } finally {
            busy.set(false);
        }
    }

    private void deliver(Order order) throws Exception {
        String error;
        try {
            Future<String> result = Bukkit.getScheduler().callSyncMethod(this, () -> runOnMainThread(order));
            error = result.get(30, TimeUnit.SECONDS);
        } catch (Exception e) {
            error = "error while running commands: " + e.getMessage();
        }
        ack(order.id, error);
    }

    private void ack(String id, String error) throws Exception {
        String body = "id=" + enc(id) + (error == null ? "&ok=1" : "&ok=0&error=" + enc(error));
        HttpResponse<String> res = http.send(
                request("/api/plugin/ack").header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (res.statusCode() != 200) getLogger().warning("Could not confirm order " + id + " (HTTP " + res.statusCode() + ").");
    }

    /* ------------------------------------------------------------------ main thread */

    /** Runs one order's commands. Returns null on success or a short reason on failure. */
    private String runOnMainThread(Order order) {
        if (!NAME.matcher(order.player).matches()) return "invalid player name";
        if (order.commands.isEmpty()) return "order has no commands";

        // Check everything first so a bad order never runs half its commands.
        for (String cmd : order.commands) {
            if (!isAllowed(cmd, allowed)) return "command not allowed by config: " + abbreviate(cmd);
        }
        if (requireJoined && !order.player.startsWith(".")) {          // Bedrock (Floodgate) names can't be checked this way
            @SuppressWarnings("deprecation")
            OfflinePlayer p = Bukkit.getOfflinePlayer(order.player);
            if (!p.isOnline() && !p.hasPlayedBefore()) return "player has not joined the server yet";
        }
        for (String cmd : order.commands) {
            boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
            if (!ok) return "server did not recognise: " + abbreviate(cmd);
        }
        getLogger().info("Delivered order " + order.id + " to " + order.player + " (" + order.commands.size() + " commands)");
        return null;
    }

    /* ------------------------------------------------------------------ helpers */

    static boolean isAllowed(String cmd, List<String> allowedPrefixes) {
        if (cmd == null || cmd.isEmpty() || cmd.length() > 200) return false;
        for (char c : cmd.toCharArray()) if (c < 0x20 || c == 0x7f) return false;   // no newlines / control characters
        String lower = cmd.toLowerCase(Locale.ROOT);
        for (String p : allowedPrefixes) if (lower.startsWith(p)) return true;
        return false;
    }

    static List<Order> parseOrders(String body) {
        List<Order> out = new ArrayList<>();
        Order cur = null;
        for (String line : body.split("\n")) {
            if (line.startsWith("ORDER\t")) {
                String[] parts = line.split("\t", 3);
                cur = parts.length == 3 ? new Order(parts[1], parts[2]) : null;
                if (cur != null) out.add(cur);
            } else if (line.startsWith("CMD\t") && cur != null) {
                cur.commands.add(line.substring(4));
            }
        }
        return out;
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(siteUrl + path))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + key)
                .header("User-Agent", "BarraStoreLink/1.0");
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String abbreviate(String s) { return s.length() > 60 ? s.substring(0, 60) + "..." : s; }

    /** Logs a warning at most once every 5 minutes so an outage doesn't flood the console. */
    private void warnOnce(String message) {
        long now = System.currentTimeMillis();
        if (now - lastWarn > 300_000) { lastWarn = now; getLogger().warning(message); }
    }
}
