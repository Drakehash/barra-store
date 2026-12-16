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
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Players join at the lobby. /smp takes them back to the exact spot they left the SMP,
 * /lobby takes them to the lobby, and nothing else can teleport them out of the SMP worlds.
 * Inventories are left to Multiverse-Inventories (put the lobby and the SMP in different groups).
 */
public final class SmpGatePlugin extends JavaPlugin implements Listener {
    private Gate gate;
    /** realm name -> its worlds in order (the first one is where /smp, /vanilla... send new players) */
    private final Map<String, List<String>> realms = new LinkedHashMap<>();
    private final Map<String, String> realmNames = new HashMap<>();
    private Location lobby;
    private boolean joinToLobby, blockLeaving;
    private File dataFile;
    private YamlConfiguration data;
    /** Players SmpGate itself is teleporting right now (their teleport is always allowed). */
    private final Set<UUID> moving = ConcurrentHashMap.newKeySet();
    /** Where each player would have respawned before other plugins (Origins) changed it. */
    private final Map<UUID, Location> plainRespawn = new ConcurrentHashMap<>();
    /** Realm a player died in without a bed/anchor, checked again just after they respawn. */
    private final Map<UUID, String> checkAfterRespawn = new ConcurrentHashMap<>();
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
        for (Player p : getServer().getOnlinePlayers()) saveSpot(p, p.getLocation());
        saveData();
    }

    private void load() {
        reloadConfig();
        realms.clear(); realmNames.clear();
        List<String> worlds = new ArrayList<>();
        worlds.add(getConfig().getString("smp-world", "smp3"));
        worlds.addAll(getConfig().getStringList("linked-worlds"));
        realms.put("smp", worlds);
        realmNames.put("smp", "the SMP");
        var sec = getConfig().getConfigurationSection("realms");
        if (sec != null) for (String key : sec.getKeys(false)) {
            String k = key.toLowerCase(Locale.ROOT);
            List<String> w = sec.getStringList(key + ".worlds");
            if (k.equals("smp") || w.isEmpty()) continue;
            realms.put(k, w);
            realmNames.put(k, sec.getString(key + ".name", key));
        }
        gate = new Gate(realms, getConfig().getLong("combat-seconds", 15) * 1000L);
        lobby = getConfig().getLocation("lobby");
        joinToLobby = getConfig().getBoolean("join-at-lobby", true);
        blockLeaving = getConfig().getBoolean("block-leaving-smp", true);
    }

    private String msg(String key, String def) {
        return ChatColor.translateAlternateColorCodes('&', getConfig().getString("messages." + key, def));
    }

    /** The realm a location is in (smp, vanilla...), or null for the lobby and other worlds. */
    private String realm(Location l) { return l == null || l.getWorld() == null ? null : gate.realm(l.getWorld().getName()); }

    private String realmName(String realm) { return realmNames.getOrDefault(realm, realm); }

    private String fill(String text, String realm) { return text.replace("{realm}", realmName(realm)); }

    // ---------- saved spots (one per realm) ----------
    /** The SMP keeps the old spots.yml layout so existing saved spots still work. */
    private static String spotKey(String realm, Player p) {
        return "smp".equals(realm) ? p.getUniqueId().toString() : "spots." + realm + "." + p.getUniqueId();
    }

    /** Remembers where the player is, in whichever realm they're in. */
    private void saveSpot(Player p, Location l) {
        String r = realm(l);
        if (r != null) data.set(spotKey(r, p), l.clone());
    }

    private Location spot(Player p, String realm) {
        Location l = data.getLocation(spotKey(realm, p));
        return (l != null && l.getWorld() != null && realm.equals(realm(l))) ? l : null;
    }

    private void saveData() {
        try { data.save(dataFile); } catch (IOException e) { getLogger().warning("Couldn't save spots.yml: " + e.getMessage()); }
    }

    private void move(Player p, Location to) {
        moving.add(p.getUniqueId());
        p.teleportAsync(to).whenComplete((ok, err) -> moving.remove(p.getUniqueId()));
    }

    private Location realmSpawn(String realm) {
        List<String> w = realms.get(realm);
        World world = w == null || w.isEmpty() ? null : Bukkit.getWorld(w.get(0));
        return world == null ? null : world.getSpawnLocation().add(0.5, 0, 0.5);
    }

    // ---------- events ----------
    /** The realm the player logged out in, or null if they logged out in the lobby or elsewhere. */
    private String leftIn(Player p) {
        String r = data.getString("left-in." + p.getUniqueId());
        if (r != null) return r;
        return data.getBoolean("left-in-smp." + p.getUniqueId(), false) ? "smp" : null;   // older SmpGate
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        String r = realm(p.getLocation());
        saveSpot(p, p.getLocation());
        data.set("left-in." + p.getUniqueId(), r);
        data.set("left-in-smp." + p.getUniqueId(), null);
        saveData();
        lastPvp.remove(p.getUniqueId());
        moving.remove(p.getUniqueId());
        plainRespawn.remove(p.getUniqueId());
        checkAfterRespawn.remove(p.getUniqueId());
    }

    /**
     * Joining: players who logged out inside the SMP (or another realm) go back to the exact spot they left.
     * Everyone else (and first-time players) goes to the lobby.
     * It runs a little after joining so other join plugins (EssentialsSpawn, Multiverse) can't override it.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String backTo = leftIn(p);
        Location spot = backTo != null ? spot(p, backTo) : null;
        if (backTo == null) saveSpot(p, p.getLocation());   // server stopped before they quit
        if (!joinToLobby) return;
        long delay = Math.max(1, getConfig().getLong("join-delay-ticks", 10));
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (spot != null) {
                if (!sameBlock(p.getLocation(), spot)) move(p, spot);
                return;
            }
            if (lobby == null || lobby.getWorld() == null) return;
            saveSpot(p, p.getLocation());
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
        // leaving a realm some allowed way: remember where they were
        String fromRealm = realm(from);
        if (fromRealm != null && !fromRealm.equals(realm(to))) saveSpot(p, from);
    }

    /** Dying in a realm forgets the old spot there, so /smp (/vanilla) uses their bed or the spawn like a normal respawn. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        String r = realm(e.getEntity().getLocation());
        if (r != null) { data.set(spotKey(r, e.getEntity()), null); saveData(); }
    }

    // ---------- respawns ----------
    @EventHandler(priority = EventPriority.LOWEST)
    public void onRespawnFirst(PlayerRespawnEvent e) {
        plainRespawn.put(e.getPlayer().getUniqueId(), e.getRespawnLocation().clone());
    }

    /**
     * Origins (and similar plugins) send players without a bed to the Nether or another world's spawn.
     * Dying in a realm without a bed or anchor: always back to that realm's overworld spawn (smp3, vanilla).
     * Dying anywhere else: undo any change that would drop them into a realm.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawnLast(PlayerRespawnEvent e) {
        Location plain = plainRespawn.remove(e.getPlayer().getUniqueId());
        checkAfterRespawn.remove(e.getPlayer().getUniqueId());
        if (!getConfig().getBoolean("fix-respawns", true) || e.isBedSpawn() || e.isAnchorSpawn()) return;
        Location death = e.getPlayer().getLastDeathLocation();
        String deathRealm = realm(death);
        Location now = e.getRespawnLocation();
        if (deathRealm != null) {
            Location spawn = realmSpawn(deathRealm);
            if (spawn != null && (now.getWorld() == null || !now.getWorld().equals(spawn.getWorld()))) {
                getLogger().info("Respawn fix: " + e.getPlayer().getName() + " died in " + death.getWorld().getName()
                    + " with no bed; was going to " + (now.getWorld() == null ? "?" : now.getWorld().getName()) + ", sending to " + spawn.getWorld().getName());
                e.setRespawnLocation(spawn);
            }
            checkAfterRespawn.put(e.getPlayer().getUniqueId(), deathRealm);
        } else if (plain != null && realm(now) != null && realm(plain) == null) {
            e.setRespawnLocation(plain);
        }
    }

    // ---------- armor in combat ----------
    /**
     * Some plugins (combat tags) stop players taking armor off or putting it on during combat.
     * This runs last and lets armor moves in the player's own inventory go through anyway.
     * Curse of Binding is still respected, and nothing else (chests, GUIs, creative) is touched.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onArmorClick(InventoryClickEvent e) {
        if (!e.isCancelled() || !getConfig().getBoolean("allow-armor-in-combat", true)) return;
        if (e instanceof InventoryCreativeEvent || !(e.getWhoClicked() instanceof Player p)) return;
        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING) return;   // only their own inventory screen
        if (!(e.getClickedInventory() instanceof PlayerInventory)) return;
        ItemStack current = e.getCurrentItem();
        boolean armorSlot = e.getSlotType() == InventoryType.SlotType.ARMOR;
        boolean shiftArmorOn = e.isShiftClick() && isArmor(current);
        if (!armorSlot && !shiftArmorOn) return;
        if (cursed(current) || cursed(e.getCursor())) return;
        e.setCancelled(false);
    }

    private static boolean isArmor(ItemStack i) {
        if (i == null) return false;
        String n = i.getType().name();
        return n.endsWith("_HELMET") || n.endsWith("_CHESTPLATE") || n.endsWith("_LEGGINGS") || n.endsWith("_BOOTS")
            || n.equals("ELYTRA") || n.equals("TURTLE_HELMET") || n.equals("CARVED_PUMPKIN");
    }

    private static boolean cursed(ItemStack i) { return i != null && i.containsEnchantment(Enchantment.BINDING_CURSE); }

    /** Backup: if anything moved them after the respawn (another plugin, a late teleport), put them right. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onPostRespawn(com.destroystokyo.paper.event.player.PlayerPostRespawnEvent e) {
        Player p = e.getPlayer();
        String r = checkAfterRespawn.remove(p.getUniqueId());
        if (r == null) return;
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            Location spawn = realmSpawn(r);
            if (spawn == null || p.getWorld().equals(spawn.getWorld())) return;
            getLogger().info("Respawn fix (late): " + p.getName() + " was moved to " + p.getWorld().getName() + " after respawning, sending to " + spawn.getWorld().getName());
            move(p, spawn);
        }, 5L);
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
            case "smpgate" -> adminCommand(s, args);
            default -> realmCommand(s, cmd.getName().toLowerCase(Locale.ROOT));   // /smp, /vanilla...
        }
        return true;
    }

    private void lobbyCommand(CommandSender s) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        if (lobby == null || lobby.getWorld() == null) { p.sendMessage(msg("no-lobby", "&cThe lobby hasn't been set yet.")); return; }
        if (inCombat(p)) return;
        saveSpot(p, p.getLocation()); saveData();
        move(p, lobby);
        p.sendMessage(msg("to-lobby", "&aSent to the lobby."));
    }

    /** True (and tells them) if they were in PvP too recently to leave. */
    private boolean inCombat(Player p) {
        long left = gate.combatLeft(lastPvp.getOrDefault(p.getUniqueId(), 0L), System.currentTimeMillis());
        if (left <= 0 || p.hasPermission("smpgate.bypass")) return false;
        p.sendMessage(msg("in-combat", "&cYou're in combat! Wait &e{s}s&c.").replace("{s}", String.valueOf(Gate.secondsUp(left))));
        return true;
    }

    /** /smp, /vanilla...: back to the exact spot they left that realm, or their bed / the realm spawn the first time. */
    private void realmCommand(CommandSender s, String realm) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        if (!realms.containsKey(realm)) { s.sendMessage(ChatColor.RED + "Add a '" + realm + "' realm to SmpGate's config.yml first."); return; }
        String here = realm(p.getLocation());
        if (realm.equals(here)) { p.sendMessage(fill(msg("already-in-realm", "&eYou're already in {realm}."), realm)); return; }
        if (here != null && inCombat(p)) return;          // switching straight from another realm counts as leaving it
        Location to = spot(p, realm);
        boolean first = to == null;
        if (first) {
            Location bed = null;
            try { bed = p.getRespawnLocation(); } catch (Throwable ignored) { }
            to = realm.equals(realm(bed)) ? bed : realmSpawn(realm);
        }
        if (to == null) { p.sendMessage(fill(msg("no-realm-world", "&c{realm} isn't loaded."), realm)); return; }
        saveSpot(p, p.getLocation()); saveData();
        move(p, to);
        p.sendMessage(fill(first ? msg("first-realm", "&aWelcome to {realm}!") : msg("back-to-realm", "&aBack where you left off in {realm}."), realm));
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
                for (Map.Entry<String, List<String>> r : realms.entrySet())
                    if (!r.getKey().equals("smp")) s.sendMessage(ChatColor.GRAY + "  /" + r.getKey() + ": " + ChatColor.WHITE + r.getValue());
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
