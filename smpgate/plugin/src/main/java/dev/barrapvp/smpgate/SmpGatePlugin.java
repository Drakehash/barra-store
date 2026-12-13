package dev.barrapvp.smpgate;

import dev.barrapvp.smpgate.core.Gate;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Players join at the lobby. /smp takes them back to the exact spot they left the SMP,
 * /lobby takes them to the lobby, and nothing else can teleport them out of the SMP worlds.
 * Inventories are left to Multiverse-Inventories (put the lobby and the SMP in different groups).
 */
public final class SmpGatePlugin extends JavaPlugin implements Listener {
    private Gate gate;
    private Location lobby;
    private boolean joinToLobby, blockLeaving;
    private File dataFile;
    private YamlConfiguration data;
    /** Players SmpGate itself is teleporting right now (their teleport is always allowed). */
    private final Set<UUID> moving = ConcurrentHashMap.newKeySet();
    /** When each player last hit or was hit by another player. */
    private final Map<UUID, Long> lastPvp = new ConcurrentHashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "spots.yml");
        data = YamlConfiguration.loadConfiguration(dataFile);
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) if (inSmp(p.getLocation())) saveSpot(p, p.getLocation());
        saveData();
    }

    private void load() {
        reloadConfig();
        List<String> worlds = new ArrayList<>();
        worlds.add(getConfig().getString("smp-world", "smp3"));
        worlds.addAll(getConfig().getStringList("linked-worlds"));
        gate = new Gate(worlds, getConfig().getLong("combat-seconds", 15) * 1000L);
        lobby = getConfig().getLocation("lobby");
        joinToLobby = getConfig().getBoolean("join-at-lobby", true);
        blockLeaving = getConfig().getBoolean("block-leaving-smp", true);
    }

    private String msg(String key, String def) {
        return ChatColor.translateAlternateColorCodes('&', getConfig().getString("messages." + key, def));
    }

    private boolean inSmp(Location l) { return l != null && l.getWorld() != null && gate.inSmp(l.getWorld().getName()); }

    // ---------- saved spots ----------
    private void saveSpot(Player p, Location l) {
        data.set(p.getUniqueId().toString(), l.clone());
    }

    private Location spot(Player p) {
        Location l = data.getLocation(p.getUniqueId().toString());
        return (l != null && l.getWorld() != null) ? l : null;
    }

    private void saveData() {
        try { data.save(dataFile); } catch (IOException e) { getLogger().warning("Couldn't save spots.yml: " + e.getMessage()); }
    }

    private void move(Player p, Location to) {
        moving.add(p.getUniqueId());
        p.teleportAsync(to).whenComplete((ok, err) -> moving.remove(p.getUniqueId()));
    }

    private Location smpSpawn() {
        World w = Bukkit.getWorld(getConfig().getString("smp-world", "smp3"));
        return w == null ? null : w.getSpawnLocation().add(0.5, 0, 0.5);
    }

    // ---------- events ----------
    /** Where the player logged out: true if it was inside the SMP worlds. */
    private boolean leftInSmp(Player p) { return data.getBoolean("left-in-smp." + p.getUniqueId(), false); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        boolean inside = inSmp(p.getLocation());
        if (inside) saveSpot(p, p.getLocation());
        data.set("left-in-smp." + p.getUniqueId(), inside ? true : null);
        saveData();
        lastPvp.remove(p.getUniqueId());
        moving.remove(p.getUniqueId());
    }

    /**
     * Joining: players who logged out inside the SMP go back to the exact spot they left.
     * Everyone else (and first-time players) goes to the lobby.
     * It runs a little after joining so other join plugins (EssentialsSpawn, Multiverse) can't override it.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        boolean backToSmp = leftInSmp(p);
        Location spot = backToSmp ? spot(p) : null;
        if (!backToSmp && inSmp(p.getLocation())) saveSpot(p, p.getLocation());   // server stopped before they quit
        if (!joinToLobby) return;
        long delay = Math.max(1, getConfig().getLong("join-delay-ticks", 10));
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (backToSmp && spot != null && inSmp(spot)) {
                if (!sameBlock(p.getLocation(), spot)) move(p, spot);
                return;
            }
            if (lobby == null || lobby.getWorld() == null) return;
            if (inSmp(p.getLocation())) saveSpot(p, p.getLocation());
            move(p, lobby);
        }, delay);
    }

    private static boolean sameBlock(Location a, Location b) {
        return a.getWorld() != null && a.getWorld().equals(b.getWorld())
            && a.getBlockX() == b.getBlockX() && a.getBlockY() == b.getBlockY() && a.getBlockZ() == b.getBlockZ();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        Location from = e.getFrom(), to = e.getTo();
        if (to == null || from.getWorld() == null || to.getWorld() == null) return;
        boolean byGate = moving.contains(p.getUniqueId());
        boolean bypass = p.hasPermission("smpgate.bypass");
        if (blockLeaving && gate.blockLeaving(from.getWorld().getName(), to.getWorld().getName(), byGate, bypass)) {
            e.setCancelled(true);
            p.sendMessage(msg("use-lobby", "&cYou can't teleport out of the SMP. Use &e/lobby &cto leave."));
            return;
        }
        // leaving the SMP some allowed way: remember where they were
        if (inSmp(from) && !inSmp(to)) saveSpot(p, from);
    }

    /** Dying in the SMP forgets the old spot, so /smp uses their bed (or the SMP spawn) like a normal respawn. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        if (inSmp(e.getEntity().getLocation())) { data.set(e.getEntity().getUniqueId().toString(), null); saveData(); }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = e.getDamager() instanceof Player d ? d
            : e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player s ? s : null;
        if (attacker == null || attacker.equals(victim)) return;
        long now = System.currentTimeMillis();
        lastPvp.put(victim.getUniqueId(), now);
        lastPvp.put(attacker.getUniqueId(), now);
    }

    // ---------- commands ----------
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "lobby" -> lobbyCommand(s);
            case "smp" -> smpCommand(s);
            default -> adminCommand(s, args);
        }
        return true;
    }

    private void lobbyCommand(CommandSender s) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        if (lobby == null || lobby.getWorld() == null) { p.sendMessage(msg("no-lobby", "&cThe lobby hasn't been set yet.")); return; }
        long left = gate.combatLeft(lastPvp.getOrDefault(p.getUniqueId(), 0L), System.currentTimeMillis());
        if (left > 0 && !p.hasPermission("smpgate.bypass")) {
            p.sendMessage(msg("in-combat", "&cYou're in combat! Wait &e{s}s&c.").replace("{s}", String.valueOf(Gate.secondsUp(left))));
            return;
        }
        if (inSmp(p.getLocation())) { saveSpot(p, p.getLocation()); saveData(); }
        move(p, lobby);
        p.sendMessage(msg("to-lobby", "&aSent to the lobby. Use &e/smp &ato go back."));
    }

    private void smpCommand(CommandSender s) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        if (inSmp(p.getLocation())) { p.sendMessage(msg("already-in-smp", "&eYou're already in the SMP.")); return; }
        Location to = spot(p);
        boolean first = to == null || !inSmp(to);
        if (first) {
            Location bed = null;
            try { bed = p.getRespawnLocation(); } catch (Throwable ignored) { }
            to = inSmp(bed) ? bed : smpSpawn();
        }
        if (to == null) { p.sendMessage(msg("no-smp-world", "&cThe SMP world isn't loaded.")); return; }
        move(p, to);
        p.sendMessage(first ? msg("first-smp", "&aWelcome to the SMP!") : msg("back-to-smp", "&aBack where you left off."));
    }

    private void adminCommand(CommandSender s, String[] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "setlobby" -> {
                if (!(s instanceof Player p)) { s.sendMessage("Stand where the lobby should be and run this in game."); return; }
                getConfig().set("lobby", p.getLocation()); saveConfig(); load();
                s.sendMessage(ChatColor.GREEN + "Lobby set here (" + p.getWorld().getName() + ").");
            }
            case "setworld" -> {
                if (args.length < 2 || Bukkit.getWorld(args[1]) == null) { s.sendMessage(ChatColor.RED + "Use /smpgate setworld <loaded world>"); return; }
                getConfig().set("smp-world", Bukkit.getWorld(args[1]).getName()); saveConfig(); load();
                s.sendMessage(ChatColor.GREEN + "SMP world set to " + args[1] + ".");
            }
            case "addworld", "removeworld" -> {
                if (args.length < 2) { s.sendMessage(ChatColor.RED + "Use /smpgate " + sub + " <world>"); return; }
                List<String> linked = new ArrayList<>(getConfig().getStringList("linked-worlds"));
                linked.removeIf(w -> w.equalsIgnoreCase(args[1]));
                if (sub.equals("addworld")) linked.add(args[1]);
                getConfig().set("linked-worlds", linked); saveConfig(); load();
                s.sendMessage(ChatColor.GREEN + (sub.equals("addworld") ? "Added " : "Removed ") + args[1] + ". Linked worlds: " + linked);
            }
            case "reload" -> { load(); data = YamlConfiguration.loadConfiguration(dataFile); s.sendMessage(ChatColor.GREEN + "SmpGate reloaded."); }
            default -> {
                s.sendMessage(ChatColor.GOLD + "SmpGate");
                s.sendMessage(ChatColor.GRAY + "  SMP world: " + ChatColor.WHITE + getConfig().getString("smp-world")
                    + (Bukkit.getWorld(getConfig().getString("smp-world", "")) == null ? ChatColor.RED + " (not loaded)" : ""));
                s.sendMessage(ChatColor.GRAY + "  Linked worlds: " + ChatColor.WHITE + getConfig().getStringList("linked-worlds"));
                s.sendMessage(ChatColor.GRAY + "  Lobby: " + ChatColor.WHITE + (lobby == null || lobby.getWorld() == null ? "not set (/smpgate setlobby)"
                    : lobby.getWorld().getName() + " " + lobby.getBlockX() + " " + lobby.getBlockY() + " " + lobby.getBlockZ()));
                s.sendMessage(ChatColor.GRAY + "  Join at lobby: " + joinToLobby + ", block leaving SMP: " + blockLeaving);
                s.sendMessage(ChatColor.GRAY + "  /smpgate setlobby | setworld <world> | addworld <world> | removeworld <world> | reload");
            }
        }
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (!c.getName().equalsIgnoreCase("smpgate")) return List.of();
        if (args.length == 1) return List.of("info", "setlobby", "setworld", "addworld", "removeworld", "reload").stream()
            .filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        if (args.length == 2 && List.of("setworld", "addworld", "removeworld").contains(args[0].toLowerCase(Locale.ROOT)))
            return Bukkit.getWorlds().stream().map(World::getName).filter(x -> x.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        return List.of();
    }
}
