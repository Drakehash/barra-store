package dev.barrapvp.cosmetics;

import dev.barrapvp.cosmetics.core.*;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

public final class CosmeticsPlugin extends JavaPlugin implements TabExecutor, Listener {
    private static final String DEFAULT_PACK_URL = "https://raw.githubusercontent.com/Drakehash/barra-store/main/skins/BarraSkins-pack.zip";
    private final Selections selections = new Selections();
    private final SkinManager skins = new SkinManager();
    private volatile byte[] packHash = new byte[0];
    private final Map<UUID, Location> lastPos = new HashMap<>();
    private final List<AbstractArrow> comets = new ArrayList<>();
    private File dataFile;
    private NamespacedKey fireworkMarker;
    private NamespacedKey boardMarker;
    private BukkitTask broadcastTask;
    private int tick = 0;

    // Chat settings are read on the main thread and used by the chat thread, hence volatile.
    private volatile ChatMode chatMode = ChatMode.REPLACE;
    private volatile String chatFormatRaw = ChatFormat.DEFAULT;
    private volatile List<ChatFormat.Token> chatFormat = ChatFormat.parse(ChatFormat.DEFAULT);
    // What the chat hook last saw, so /cosmetics debug can say whether another plugin is swallowing chat.
    private volatile long lastChatAt = 0;
    private volatile String lastChatBy = "";
    private volatile String lastChatResult = "";
    private final Set<UUID> tabNameSet = ConcurrentHashMap.newKeySet();   // players whose tab name we changed

    @Override public void onEnable() {
        saveDefaultConfig();
        fireworkMarker = new NamespacedKey(this, "harmless");
        boardMarker = new NamespacedKey(this, "board");
        dataFile = new File(getDataFolder(), "players.yml");
        load();
        loadChatConfig();
        scheduleBroadcast();
        getCommand("cosmetics").setExecutor(this);
        getCommand("skin").setExecutor(this);
        getCommand("givecosmetic").setExecutor(this);
        getCommand("takecosmetic").setExecutor(this);
        refreshPackHash();
        getServer().getPluginManager().registerEvents(this, this);
        int every = Math.max(1, getConfig().getInt("effects.trail-interval-ticks", 3));
        getServer().getScheduler().runTaskTimer(this, this::trailTick, every, every);
        for (Player p : getServer().getOnlinePlayers()) { selections.prune(p.getUniqueId(), c -> owns(p, c)); refreshTabName(p); }
    }

    @Override public void onDisable() {
        save();
        for (Player p : getServer().getOnlinePlayers()) clearTabName(p);
    }

    private void loadChatConfig() {
        String m = getConfig().getString("chat.mode", "replace");
        ChatMode mode = ChatMode.parse(m);
        if (mode == null) { getLogger().warning("chat.mode must be replace, wrap or off (got \"" + m + "\"); using replace."); mode = ChatMode.REPLACE; }
        chatMode = mode;
        String f = getConfig().getString("chat.format", ChatFormat.DEFAULT);
        if (!ChatFormat.isValid(f)) { getLogger().warning("chat.format must contain {message}; using " + ChatFormat.DEFAULT); f = ChatFormat.DEFAULT; }
        chatFormatRaw = f;
        chatFormat = ChatFormat.parse(f);
    }

    // ---------- ownership ----------
    private boolean owns(Player p, Catalog.Cosmetic c) { return p.hasPermission(c.permission()) || p.hasPermission("barracosmetics.admin"); }

    // ---------- persistence ----------
    private void load() {
        if (!dataFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) return;
        for (String uid : sec.getKeys(false)) {
            UUID u;
            try { u = UUID.fromString(uid); } catch (IllegalArgumentException e) { continue; }
            ConfigurationSection p = sec.getConfigurationSection(uid);
            if (p == null) continue;
            for (String id : p.getKeys(false)) {
                String v = p.getString(id);
                if (v != null) selections.equip(u, v, c -> true);   // ownership re-checked on join
            }
        }
    }
    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (UUID u : selections.players())
            for (Map.Entry<Type, String> e : selections.all(u).entrySet())
                y.set("players." + u + "." + e.getKey().name().toLowerCase(), e.getValue());
        try { getDataFolder().mkdirs(); y.save(dataFile); } catch (IOException e) { getLogger().warning("Could not save players.yml: " + e.getMessage()); }
    }

    // ---------- join / quit ----------
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        selections.prune(p.getUniqueId(), c -> owns(p, c));
        refreshTabName(p);
        sendPack(p);
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) {
        lastPos.remove(e.getPlayer().getUniqueId());
        tabNameSet.remove(e.getPlayer().getUniqueId());
    }

    // ---------- chat tag + name style ----------
    private static Component toComponent(List<NameFormat.Segment> segments) {
        Component out = Component.empty();
        for (NameFormat.Segment s : segments)
            out = out.append(s.coloured() ? Component.text(s.text(), TextColor.color(s.rgb())) : Component.text(s.text()));
        return out;
    }

    /**
     * The name shown in chat: the tag, then the gradient name if there is a name style, otherwise the name exactly as
     * the server already shows it (so a colour from a rank or team survives when only a tag is equipped).
     */
    private static Component decoratedName(Player source, Component displayName, Catalog.Cosmetic tag, Catalog.Cosmetic style) {
        Component out = toComponent(NameFormat.tag(tag));
        List<NameFormat.Segment> styled = NameFormat.styledName(source.getName(), style);
        return styled.isEmpty() ? out.append(displayName) : out.append(toComponent(styled));
    }

    /**
     * Rewrites how the chat line is drawn for players who have a tag or name style equipped. This runs last (MONITOR)
     * so that no other plugin can overwrite it; it only changes the look of the line, never the text, who receives
     * it, or whether it is sent. Other plugins that cancel chat and send their own line are not something it can
     * change; /cosmetics debug shows when that is happening.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        lastChatAt = System.currentTimeMillis();
        lastChatBy = p.getName();
        if (e.isCancelled()) { lastChatResult = "cancelled by another plugin before it reached this plugin"; return; }
        ChatMode mode = chatMode;
        if (mode == ChatMode.OFF) { lastChatResult = "chat mode is off, left alone"; return; }
        Catalog.Cosmetic tag = selections.get(p.getUniqueId(), Type.TAG);
        Catalog.Cosmetic style = selections.get(p.getUniqueId(), Type.NAME);
        if (tag == null && style == null) { lastChatResult = "nothing equipped, left alone"; return; }
        ChatRenderer previous = e.renderer();
        if (mode == ChatMode.WRAP) {
            e.renderer((source, displayName, message, viewer) -> previous.render(source, decoratedName(source, displayName, tag, style), message, viewer));
        } else {
            List<ChatFormat.Token> format = chatFormat;
            e.renderer((source, displayName, message, viewer) -> {
                Component name = decoratedName(source, displayName, tag, style)
                    .hoverEvent(source)
                    .clickEvent(ClickEvent.suggestCommand("/tell " + source.getName() + " "));
                Component line = Component.empty();
                for (ChatFormat.Token t : format) {
                    Component part = switch (t.kind()) {
                        case TEXT -> Component.text(t.text());
                        case NAME -> name;
                        case MESSAGE -> message;
                    };
                    line = line.append(part);
                }
                return line;
            });
        }
        lastChatResult = "rewrote the chat line (" + mode.name().toLowerCase(Locale.ROOT) + " mode)";
    }

    // ---------- tab list name (TAB draws its own tab list, so we stay out of its way when it is installed) ----------
    private void refreshTabName(Player p) {
        Catalog.Cosmetic tag = selections.get(p.getUniqueId(), Type.TAG);
        Catalog.Cosmetic style = selections.get(p.getUniqueId(), Type.NAME);
        if (tag == null && style == null) { clearTabName(p); return; }
        if (getServer().getPluginManager().isPluginEnabled("TAB")) return;
        p.playerListName(toComponent(NameFormat.full(p.getName(), tag, style)));
        tabNameSet.add(p.getUniqueId());
    }
    private void clearTabName(Player p) {
        if (tabNameSet.remove(p.getUniqueId())) p.playerListName(null);
    }

    // ---------- kill effects ----------
    @EventHandler public void onDeath(EntityDeathEvent e) {
        LivingEntity dead = e.getEntity();
        Player killer = dead.getKiller();
        if (killer == null || killer.equals(dead)) return;
        if (!(dead instanceof Player) && !getConfig().getBoolean("effects.kill-effects-on-mobs", false)) return;
        Catalog.Cosmetic fx = selections.get(killer.getUniqueId(), Type.KILL);
        if (fx == null || !owns(killer, fx)) return;
        killEffect(fx.id(), dead.getLocation().add(0, 1, 0));
    }

    private void killEffect(String id, Location at) {
        World w = at.getWorld();
        switch (id) {
            case "lightning_strike" -> w.strikeLightningEffect(at);    // visual + sound only, no damage or fire
            case "crimson_burst" -> {
                w.spawnParticle(Particle.DUST, at, 80, 0.4, 0.5, 0.4, 0.05, new Particle.DustOptions(Color.fromRGB(200, 15, 25), 1.6f));
                w.spawnParticle(Particle.DUST, at, 30, 0.6, 0.6, 0.6, 0.1, new Particle.DustOptions(Color.fromRGB(110, 0, 10), 1.2f));
                w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
            }
            case "firework_finale" -> {
                Firework fw = w.spawn(at, Firework.class, f -> f.getPersistentDataContainer().set(fireworkMarker, PersistentDataType.BYTE, (byte) 1));
                FireworkMeta m = fw.getFireworkMeta();
                m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(Color.ORANGE, Color.AQUA, Color.LIME).withFade(Color.WHITE).flicker(true).trail(true).build());
                m.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR).withColor(Color.FUCHSIA, Color.YELLOW).build());
                fw.setFireworkMeta(m);
                fw.detonate();
            }
            case "soul_harvest" -> {
                for (int i = 0; i < 6; i++) w.spawnParticle(Particle.SOUL, at.clone().add(0, i * 0.35, 0), 4, 0.25, 0.1, 0.25, 0.02);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, at, 25, 0.3, 0.4, 0.3, 0.03);
                w.playSound(at, Sound.PARTICLE_SOUL_ESCAPE, 1f, 1f);
            }
            case "void_implosion" -> {
                w.spawnParticle(Particle.REVERSE_PORTAL, at, 120, 0.8, 0.8, 0.8, 0.5);
                w.spawnParticle(Particle.DUST, at, 40, 0.3, 0.3, 0.3, 0.0, new Particle.DustOptions(Color.fromRGB(110, 40, 190), 1.5f));
                w.playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.6f);
            }
            default -> { }
        }
    }

    /** Fireworks from Firework Finale must not hurt anyone standing nearby. */
    @EventHandler public void onFireworkDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework f && f.getPersistentDataContainer().has(fireworkMarker, PersistentDataType.BYTE)) e.setCancelled(true);
    }

    // ---------- trails ----------
    @EventHandler public void onLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof AbstractArrow a) || !(a.getShooter() instanceof Player p)) return;
        Catalog.Cosmetic c = selections.get(p.getUniqueId(), Type.TRAIL);
        if (c != null && c.id().equals("arrow_comet") && owns(p, c)) comets.add(a);
    }

    private void trailTick() {
        tick++;
        for (Player p : getServer().getOnlinePlayers()) {
            Catalog.Cosmetic c = selections.get(p.getUniqueId(), Type.TRAIL);
            Location now = p.getLocation();
            Location before = lastPos.put(p.getUniqueId(), now);
            if (c == null || c.id().equals("arrow_comet") || p.getGameMode() == GameMode.SPECTATOR || !owns(p, c)) continue;
            if (before == null || !before.getWorld().equals(now.getWorld()) || before.distanceSquared(now) < 0.01) continue;   // only while moving
            footTrail(c.id(), now);
        }
        for (Iterator<AbstractArrow> it = comets.iterator(); it.hasNext();) {
            AbstractArrow a = it.next();
            if (!a.isValid() || a.isInBlock() || a.isOnGround()) { it.remove(); continue; }
            Location l = a.getLocation();
            l.getWorld().spawnParticle(Particle.END_ROD, l, 2, 0.03, 0.03, 0.03, 0.0);
            l.getWorld().spawnParticle(Particle.DUST, l, 3, 0.06, 0.06, 0.06, 0.0, new Particle.DustOptions(Color.fromRGB(80, 220, 255), 1.1f));
        }
    }

    private void footTrail(String id, Location at) {
        World w = at.getWorld();
        Location feet = at.clone().add(0, 0.1, 0);
        switch (id) {
            case "flame_trail" -> w.spawnParticle(Particle.FLAME, feet, 3, 0.15, 0.02, 0.15, 0.01);
            case "heart_trail" -> w.spawnParticle(Particle.HEART, feet.clone().add(0, 0.7, 0), 1, 0.25, 0.2, 0.25, 0.0);
            case "enchant_glyphs" -> w.spawnParticle(Particle.ENCHANT, feet.clone().add(0, 1.0, 0), 8, 0.4, 0.5, 0.4, 0.4);
            case "ender_warp" -> w.spawnParticle(Particle.PORTAL, feet.clone().add(0, 0.6, 0), 8, 0.25, 0.4, 0.25, 0.3);
            case "rainbow_dust" -> {
                int rgb = java.awt.Color.HSBtoRGB((tick * 0.04f) % 1f, 0.85f, 1f) & 0xFFFFFF;
                w.spawnParticle(Particle.DUST, feet, 4, 0.15, 0.05, 0.15, 0.0, new Particle.DustOptions(Color.fromRGB(rgb), 1.3f));
            }
            default -> { }
        }
    }

    // ---------- resource pack ----------
    private void sendPack(Player p) {
        if (!getConfig().getBoolean("resource-pack.enabled", true)) return;
        String url = getConfig().getString("resource-pack.url", DEFAULT_PACK_URL).trim();
        if (url.isEmpty()) return;
        p.setResourcePack(url, packHash, getConfig().getBoolean("resource-pack.force", false));
    }

    /** Works out the SHA-1 the client needs: either the one in the config, or by downloading the pack ourselves. */
    private void refreshPackHash() {
        String cfg = getConfig().getString("resource-pack.sha1", "auto");
        if (!PackHash.isAuto(cfg)) {
            if (PackHash.isSha1Hex(cfg)) packHash = PackHash.fromHex(cfg);
            else { packHash = new byte[0]; getLogger().warning("resource-pack.sha1 must be \"auto\" or a 40-character hex hash; sending the pack without a hash."); }
            return;
        }
        if (!getConfig().getBoolean("resource-pack.enabled", true)) return;
        String url = getConfig().getString("resource-pack.url", DEFAULT_PACK_URL).trim();
        if (url.isEmpty()) return;
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(8)).build();
                HttpResponse<byte[]> r = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
                if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode() + " - is the GitHub repo public and the link right?");
                packHash = PackHash.sha1(r.body());
                getLogger().info("Skins resource pack ready, hash " + PackHash.toHex(packHash));
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            } catch (Exception ex) {
                getLogger().warning("Could not download the skins resource pack to work out its hash: " + ex.getMessage() + " (players will still be sent it, without a hash)");
            }
        });
    }

    // ---------- commands ----------
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase("cosmetics") && args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!s.hasPermission("barracosmetics.admin")) { s.sendMessage("You don't have permission to do that."); return true; }
            reloadConfig(); loadChatConfig(); scheduleBroadcast(); refreshPackHash(); s.sendMessage("BarraCosmetics config reloaded.");
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("cosmetics") && args.length > 0 && args[0].equalsIgnoreCase("broadcast")) {
            if (!s.hasPermission("barracosmetics.admin")) { s.sendMessage("You don't have permission to do that."); return true; }
            broadcastCommand(s, args);
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("cosmetics") && args.length > 0 && args[0].equalsIgnoreCase("debug")) {
            if (!s.hasPermission("barracosmetics.admin")) { s.sendMessage("You don't have permission to do that."); return true; }
            debug(s, args);
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("givecosmetic") || cmd.getName().equalsIgnoreCase("takecosmetic")) {
            if (!s.hasPermission("barracosmetics.admin")) { s.sendMessage("You don't have permission to do that."); return true; }
            boolean give = cmd.getName().equalsIgnoreCase("givecosmetic");
            String[] full = new String[args.length + 1]; full[0] = give ? "give" : "take"; System.arraycopy(args, 0, full, 1, args.length);
            giveCommand(s, full, give);
            return true;
        }
        if (cmd.getName().equalsIgnoreCase("cosmetics") && args.length > 0 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) {
            if (!s.hasPermission("barracosmetics.admin")) { s.sendMessage("You don't have permission to do that."); return true; }
            giveCommand(s, args, args[0].equalsIgnoreCase("give"));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return true; }
        if (cmd.getName().equalsIgnoreCase("skin")) { skins.handle(p, args); return true; }
        UUID u = p.getUniqueId();
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) { list(p); return true; }
        if (args[0].equalsIgnoreCase("board")) { board(p, args); return true; }
        if (args[0].equalsIgnoreCase("reset") || SkinManager.isSkinId(args[0])) { skins.handle(p, args); return true; }   // /cosmetics sword_void works too
        if (args[0].equalsIgnoreCase("off") || args[0].equalsIgnoreCase("unequip")) {
            if (args.length == 1) { boolean had = selections.clear(u); refreshTabName(p); save(); p.sendMessage(had ? "All cosmetics unequipped." : "You had nothing equipped."); return true; }
            Type t = Type.parse(args[1]);
            if (t == null) { p.sendMessage("Use: /cosmetics off [kill|trail|tag|name]"); return true; }
            boolean had = selections.unequip(u, t); refreshTabName(p); save();
            p.sendMessage(had ? "Unequipped your " + t.label + "." : "You had no " + t.label + " equipped.");
            return true;
        }
        Selections.Result r = selections.equip(u, args[0], c -> owns(p, c));
        switch (r) {
            case UNKNOWN -> p.sendMessage("Unknown cosmetic. Try /cosmetics list.");
            case NOT_OWNED -> p.sendMessage("You don't own that yet - get it on the store.");
            case EQUIPPED -> {
                Catalog.Cosmetic c = Catalog.ALL.get(args[0].toLowerCase());
                refreshTabName(p); save();
                p.sendMessage("Equipped " + c.name() + " (" + c.type().label + ")."
                    + (c.type() == Type.TAG || c.type() == Type.NAME ? " Say something in chat to see it." : ""));
            }
        }
        return true;
    }

    // ---------- shop broadcast: a repeating chat message with a clickable link to the shop ----------
    private String shopUrl() {
        String u = Broadcast.normaliseUrl(getConfig().getString("broadcast.url", ""));
        return u != null && Broadcast.isValidUrl(u) ? u : null;
    }

    private Component shopMessage(String url) {
        LegacyComponentSerializer amp = LegacyComponentSerializer.legacyAmpersand();
        List<String> lines = getConfig().getStringList("broadcast.lines");
        if (lines.isEmpty()) lines = Broadcast.DEFAULT_LINES;
        Component out = Component.empty();
        for (String line : lines) out = out.append(amp.deserialize(line)).append(Component.newline());
        Component hover = amp.deserialize(getConfig().getString("broadcast.hover", Broadcast.DEFAULT_HOVER));
        Component link = amp.deserialize(getConfig().getString("broadcast.link-text", Broadcast.DEFAULT_LINK_TEXT))
            .clickEvent(ClickEvent.openUrl(url))
            .hoverEvent(HoverEvent.showText(hover));
        return out.append(link).append(Component.newline());
    }

    private void scheduleBroadcast() {
        if (broadcastTask != null) { broadcastTask.cancel(); broadcastTask = null; }
        if (!getConfig().getBoolean("broadcast.enabled", true)) return;
        String url = shopUrl();
        if (url == null) { getLogger().info("Shop broadcast is waiting for a link: run /cosmetics broadcast url <your shop address>"); return; }
        long ticks = Broadcast.intervalTicks(getConfig().getInt("broadcast.interval-minutes", Broadcast.DEFAULT_MINUTES));
        broadcastTask = getServer().getScheduler().runTaskTimer(this, () -> {
            if (!getServer().getOnlinePlayers().isEmpty()) getServer().broadcast(shopMessage(url));
        }, ticks, ticks);
    }

    private String broadcastStatus() {
        if (!getConfig().getBoolean("broadcast.enabled", true)) return "The shop broadcast is off.";
        if (shopUrl() == null) return "The shop broadcast is waiting for a link.";
        return "The shop broadcast runs every " + Math.max(1, Math.min(1440, getConfig().getInt("broadcast.interval-minutes", Broadcast.DEFAULT_MINUTES))) + " minutes.";
    }

    private void broadcastCommand(CommandSender s, String[] args) {
        String sub = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "url" -> {
                String url = args.length > 2 ? Broadcast.normaliseUrl(args[2]) : null;
                if (url == null || !Broadcast.isValidUrl(url)) { s.sendMessage("Use: /cosmetics broadcast url https://your-shop-address"); return; }
                getConfig().set("broadcast.url", url);
                saveConfig();
                scheduleBroadcast();
                s.sendMessage("Shop link set to " + url + ". " + broadcastStatus());
            }
            case "on", "off" -> {
                getConfig().set("broadcast.enabled", sub.equals("on"));
                saveConfig();
                scheduleBroadcast();
                s.sendMessage(broadcastStatus());
            }
            case "", "preview" -> {
                String url = shopUrl();
                if (url == null) { s.sendMessage("Set the shop link first: /cosmetics broadcast url https://your-shop-address"); return; }
                s.sendMessage(shopMessage(url));
                s.sendMessage("(Preview, only you saw that.) " + broadcastStatus());
            }
            default -> s.sendMessage("Use: /cosmetics broadcast [preview | url <link> | on | off]");
        }
    }

    // ---------- /cosmetics board (admins): the cosmetics poster as a big picture standing in the world ----------
    private void board(Player p, String[] args) {
        if (!p.hasPermission("barracosmetics.admin")) { p.sendMessage("You don't have permission to do that."); return; }
        if (args.length > 1 && args[1].equalsIgnoreCase("remove")) {
            ItemDisplay nearest = null;
            double best = Double.MAX_VALUE;
            for (Entity en : p.getNearbyEntities(60, 60, 60)) {
                if (en instanceof ItemDisplay d && d.getPersistentDataContainer().has(boardMarker, PersistentDataType.BYTE)) {
                    double dist = d.getLocation().distanceSquared(p.getLocation());
                    if (dist < best) { best = dist; nearest = d; }
                }
            }
            if (nearest == null) { p.sendMessage("No board within 60 blocks of you."); return; }
            nearest.remove();
            p.sendMessage("Removed the nearest board.");
            return;
        }
        Double size = Board.parseScale(args.length > 1 ? args[1] : null);
        if (size == null) { p.sendMessage("Use: /cosmetics board [size " + (int) Board.MIN_SCALE + "-" + (int) Board.MAX_SCALE + "]  or  /cosmetics board remove"); return; }
        final float sc = size.floatValue();
        Location l = p.getLocation();
        double[] f = Board.forward(l.getYaw());
        double dist = Board.distance(size);
        Location at = new Location(l.getWorld(), l.getX() + f[0] * dist, l.getY() + Board.centreAbove(size) + 0.05, l.getZ() + f[1] * dist, l.getYaw(), 0f);
        ItemStack stack = new ItemStack(Material.PAPER);
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(Board.MODEL));
        stack.setItemMeta(meta);
        l.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(stack);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setBillboard(Display.Billboard.FIXED);
            e.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(sc, sc, sc), new AxisAngle4f()));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setViewRange(3f);
            e.setDisplayWidth(sc * 2.5f);
            e.setDisplayHeight(sc * 2.5f);
            e.getPersistentDataContainer().set(boardMarker, PersistentDataType.BYTE, (byte) 1);
        });
        p.sendMessage("Board placed in front of you (" + trim(size) + " x " + trim(Board.height(size)) + " blocks). It needs the skins resource pack to show. Remove it with /cosmetics board remove.");
    }
    private static String trim(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v); }

    // ---------- /cosmetics debug (admins): who else is handling chat, and what this plugin saw ----------
    private void debug(CommandSender s, String[] args) {
        s.sendMessage("== BarraCosmetics debug ==");
        s.sendMessage("Chat mode: " + chatMode.name().toLowerCase(Locale.ROOT) + (chatMode == ChatMode.REPLACE ? "  (format " + chatFormatRaw + ")" : ""));
        if (lastChatAt == 0) s.sendMessage("Last chat message seen by this plugin: none yet - say something in chat, then run this again.");
        else s.sendMessage("Last chat message seen by this plugin: " + lastChatBy + ", " + (System.currentTimeMillis() - lastChatAt) / 1000 + "s ago - " + lastChatResult);
        s.sendMessage("Plugins listening to chat, in the order they run:");
        listChatListeners(s, AsyncChatEvent.getHandlerList());
        HandlerList old = oldChatHandlers();
        if (old != null && old.getRegisteredListeners().length > 0) { s.sendMessage("Plugins listening to old-style chat:"); listChatListeners(s, old); }
        s.sendMessage("Other plugins: " + pluginStates("TAB", "PlaceholderAPI", "LuckPerms", "Vault", "Essentials", "EssentialsChat", "Geyser-Spigot"));
        Player target = args.length > 1 ? getServer().getPlayerExact(args[1]) : (s instanceof Player self ? self : null);
        if (target == null) { if (args.length > 1) s.sendMessage("Player " + args[1] + " is not online."); return; }
        Catalog.Cosmetic tag = selections.get(target.getUniqueId(), Type.TAG);
        Catalog.Cosmetic style = selections.get(target.getUniqueId(), Type.NAME);
        Team team = target.getScoreboard().getEntryTeam(target.getName());
        s.sendMessage(target.getName() + ": tag " + (tag == null ? "none" : tag.id()) + ", name style " + (style == null ? "none" : style.id())
            + ", display name \"" + PlainTextComponentSerializer.plainText().serialize(target.displayName()) + "\""
            + ", scoreboard team " + (team == null ? "none" : team.getName()));
    }

    private void listChatListeners(CommandSender s, HandlerList handlers) {
        RegisteredListener[] all = handlers.getRegisteredListeners();
        if (all.length == 0) { s.sendMessage("  (none)"); return; }
        for (int i = 0; i < all.length && i < 20; i++) {
            RegisteredListener rl = all[i];
            s.sendMessage("  " + rl.getPriority() + "  " + rl.getPlugin().getName()
                + (rl.getPlugin() == this ? " (this plugin)" : "") + (rl.isIgnoringCancelled() ? "" : " (also sees cancelled chat)"));
        }
        if (all.length > 20) s.sendMessage("  ... and " + (all.length - 20) + " more");
    }

    /** Looked up by name because Paper marks the old chat event as deprecated; plugins that still use it matter for this report. */
    private static HandlerList oldChatHandlers() {
        try { return (HandlerList) Class.forName("org.bukkit.event.player.AsyncPlayerChatEvent").getMethod("getHandlerList").invoke(null); }
        catch (ReflectiveOperationException | ClassCastException ex) { return null; }
    }

    private String pluginStates(String... names) {
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            var pl = getServer().getPluginManager().getPlugin(n);
            if (sb.length() > 0) sb.append(", ");
            sb.append(n).append(pl == null ? " not installed" : pl.isEnabled() ? " on" : " DISABLED");
        }
        return sb.toString();
    }

    private void list(Player p) {
        Map<Type, String> eq = selections.all(p.getUniqueId());
        p.sendMessage("Your cosmetics - equip with /cosmetics <id>, remove with /cosmetics off [type]:");
        for (Type t : Type.values()) {
            p.sendMessage("-- " + t.label + "s --");
            for (Catalog.Cosmetic c : Catalog.ofType(t)) {
                String state = c.id().equals(eq.get(t)) ? "[equipped] " : owns(p, c) ? "[owned] " : "[locked] ";
                p.sendMessage(state + c.id() + " - " + c.name());
            }
        }
        skins.list(p);
    }

    // ---------- give / take ----------
    private void giveCommand(CommandSender s, String[] args, boolean give) {
        String verb = give ? "give" : "take";
        if (args.length < 3) { s.sendMessage("Use: /" + verb + "cosmetic <player> <cosmetic|skin|bundle|all>"); return; }
        if (getServer().getPluginManager().getPlugin("LuckPerms") == null) { s.sendMessage("LuckPerms isn't installed, so cosmetics can't be given."); return; }
        String name = args[1];
        if (!Grants.isValidName(name)) { s.sendMessage("That isn't a valid player name."); return; }
        List<String> ids = Grants.resolve(args[2]);
        if (ids == null) { s.sendMessage("Unknown cosmetic. Try one of: " + String.join(", ", Grants.choices())); return; }
        Player online = getServer().getPlayerExact(name);
        if (online != null) name = online.getName();
        int ran = 0;
        for (String c : Grants.commands(name, ids, give)) if (getServer().dispatchCommand(getServer().getConsoleSender(), c)) ran++;
        if (ran == 0) { s.sendMessage("LuckPerms didn't run the command. Check the console."); return; }
        String what = ids.size() == 1 ? Grants.nameOf(ids.get(0)) : args[2].toLowerCase() + " (" + ids.size() + " cosmetics)";
        s.sendMessage((give ? "Gave " : "Took ") + what + (give ? " to " : " from ") + name + "."
            + (online == null ? " They'll have it next time they join (they must have joined the server before)." : ""));
        if (online != null && !online.equals(s)) {
            if (give) online.sendMessage("You've been given " + what + "! Use /cosmetics list to equip it.");
            else online.sendMessage(what + " was removed from your cosmetics.");
        }
        if (online != null && !give) {
            // LuckPerms applies the change a moment later; then unequip anything they no longer own.
            getServer().getScheduler().runTaskLater(this, () -> {
                if (!online.isOnline()) return;
                selections.prune(online.getUniqueId(), c -> owns(online, c)); refreshTabName(online); save();
            }, 20L);
        }
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (c.getName().equalsIgnoreCase("skin")) return skins.complete(args);
        if ((c.getName().equalsIgnoreCase("givecosmetic") || c.getName().equalsIgnoreCase("takecosmetic")) && s.hasPermission("barracosmetics.admin")) {
            if (args.length == 1) return getServer().getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(args[0].toLowerCase())).collect(Collectors.toList());
            if (args.length == 2) return Grants.choices().stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
            return List.of();
        }
        if (args.length == 1) {
            List<String> o = new ArrayList<>(Catalog.ALL.keySet()); o.addAll(Skins.ALL.keySet()); o.add("list"); o.add("off"); o.add("reset");
            if (s.hasPermission("barracosmetics.admin")) { o.add("reload"); o.add("debug"); o.add("board"); o.add("broadcast"); o.add("give"); o.add("take"); }
            return o.stream().filter(x -> x.startsWith(args[0].toLowerCase())).collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("broadcast") && s.hasPermission("barracosmetics.admin"))
            return List.of("preview", "url", "on", "off").stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && args[0].equalsIgnoreCase("board") && s.hasPermission("barracosmetics.admin"))
            return List.of("remove", "3", "4", "6", "8").stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        boolean giveTake = args.length >= 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take")) && s.hasPermission("barracosmetics.admin");
        if (giveTake && args.length == 2)
            return getServer().getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (giveTake && args.length == 3)
            return Grants.choices().stream().filter(x -> x.startsWith(args[2].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && args[0].equalsIgnoreCase("debug") && s.hasPermission("barracosmetics.admin"))
            return getServer().getOnlinePlayers().stream().map(Player::getName).filter(x -> x.toLowerCase().startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && args[0].equalsIgnoreCase("off"))
            return List.of("kill", "trail", "tag", "name").stream().filter(x -> x.startsWith(args[1].toLowerCase())).collect(Collectors.toList());
        if (args.length == 2 && SkinManager.isSkinId(args[0]) && "worn".startsWith(args[1].toLowerCase())) return List.of("worn");
        return List.of();
    }
}
