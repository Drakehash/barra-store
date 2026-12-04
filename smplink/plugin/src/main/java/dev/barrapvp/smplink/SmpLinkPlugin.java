package dev.barrapvp.smplink;

import dev.barrapvp.smplink.core.Links;
import dev.barrapvp.smplink.core.Links.Action;
import dev.barrapvp.smplink.core.Links.Dim;
import dev.barrapvp.smplink.core.Links.Portal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Makes the nether and end belong to the SMP world (smp2): portals from smp2 go to the nether/end,
 * portals back always land in smp2, and /smplink setup puts them in one Multiverse-Inventories group
 * so the inventory is shared.
 */
public final class SmpLinkPlugin extends JavaPlugin implements Listener, TabExecutor {
    private Links links;
    private String group;
    private boolean moveRespawns;
    /** Where each player died: world name and dimension, read on respawn. */
    private final Map<UUID, Object[]> lastDeath = new ConcurrentHashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("smplink")).setExecutor(this);
        getServer().getScheduler().runTask(this, this::warnAboutWorlds);   // after Multiverse has loaded its worlds
    }

    private void load() {
        reloadConfig();
        links = new Links(getConfig().getString("smp-world", "smp2"), getConfig().getString("nether-world", "world_nether"),
            getConfig().getString("end-world", "world_the_end"), getConfig().getBoolean("all-nether-and-end-worlds", true));
        group = getConfig().getString("inventory-group", "smp2group");
        if (!Links.isValidGroupName(group)) { getLogger().warning("inventory-group '" + group + "' isn't a valid name, using smp2group"); group = "smp2group"; }
        moveRespawns = getConfig().getBoolean("respawn-in-smp", true);
    }

    private void warnAboutWorlds() {
        for (String w : List.of(links.smpWorld(), links.netherWorld(), links.endWorld()))
            if (Bukkit.getWorld(w) == null) getLogger().warning("World '" + w + "' isn't loaded. Check config.yml (run /mv list for the names).");
    }

    private static Dim dim(World w) {
        if (w == null) return Dim.NORMAL;
        return switch (w.getEnvironment()) { case NETHER -> Dim.NETHER; case THE_END -> Dim.THE_END; default -> Dim.NORMAL; };
    }

    private boolean inGroup(World w) { return w != null && links.inGroup(w.getName(), dim(w)); }

    // ---------- portals ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlayerPortal(PlayerPortalEvent e) {
        Portal portal = e.getCause() == TeleportCause.NETHER_PORTAL ? Portal.NETHER : e.getCause() == TeleportCause.END_PORTAL ? Portal.END : null;
        Location to = destination(e.getPlayer(), e.getFrom(), portal);
        if (to == null) return;
        e.setTo(to);
        if (portal == Portal.NETHER) { e.setCanCreatePortal(true); e.setSearchRadius(128); e.setCreationRadius(16); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent e) {
        if (e.getEntity() instanceof Player) return;
        Material here = e.getFrom().getBlock().getType();
        Portal portal = here == Material.NETHER_PORTAL ? Portal.NETHER : here == Material.END_PORTAL ? Portal.END : null;
        Location to = destination(e.getEntity(), e.getFrom(), portal);
        if (to == null) return;
        e.setTo(to);
        if (portal == Portal.NETHER) { e.setCanCreatePortal(true); e.setSearchRadius(128); e.setCreationRadius(16); }
    }

    /** The new destination, or null to leave the trip to the server. */
    private Location destination(Entity who, Location from, Portal portal) {
        if (from == null || from.getWorld() == null || portal == null) return null;
        Action a = links.route(from.getWorld().getName(), dim(from.getWorld()), portal);
        World target = switch (a) {
            case TO_NETHER -> Bukkit.getWorld(links.netherWorld());
            case TO_END -> Bukkit.getWorld(links.endWorld());
            case TO_SMP_SCALED, TO_SMP_SPAWN -> Bukkit.getWorld(links.smpWorld());
            case NONE -> null;
        };
        if (target == null) {
            if (a != Action.NONE) getLogger().warning("Can't send " + who.getName() + " through the portal: target world for " + a + " isn't loaded.");
            return null;
        }
        return switch (a) {
            case TO_NETHER, TO_SMP_SCALED -> {
                WorldBorder b = target.getWorldBorder();
                double r = b.getSize() / 2.0;
                double x = Links.scale(from.getX(), a, b.getCenter().getX(), r);
                double z = Links.scale(from.getZ(), a, b.getCenter().getZ(), r);
                int y = Links.clampY(from.getY(), target.getMinHeight(), a == Action.TO_NETHER ? Math.min(target.getMaxHeight(), 125) : target.getMaxHeight());
                yield new Location(target, x, y, z, from.getYaw(), from.getPitch());
            }
            case TO_END -> new Location(target, Links.END_X, Links.END_Y, Links.END_Z, Links.END_YAW, 0f);
            case TO_SMP_SPAWN -> smpRespawn(who instanceof Player p ? p : null, target);
            case NONE -> null;
        };
    }

    /** The player's bed/anchor if it's in the SMP world, otherwise the SMP world spawn. */
    private Location smpRespawn(Player p, World smp) {
        if (p != null) {
            try {
                Location bed = p.getRespawnLocation();
                if (bed != null && bed.getWorld() != null && bed.getWorld().equals(smp)) return bed;
            } catch (Throwable ignored) { }
        }
        return smp.getSpawnLocation().add(0.5, 0, 0.5);
    }

    // ---------- respawns ----------
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent e) {
        World w = e.getEntity().getWorld();
        lastDeath.put(e.getEntity().getUniqueId(), new Object[]{w.getName(), dim(w)});
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        if (!moveRespawns) return;
        Player p = e.getPlayer();
        String fromWorld; Dim fromDim;
        if (e.getRespawnReason() == PlayerRespawnEvent.RespawnReason.END_PORTAL) {
            fromWorld = p.getWorld().getName(); fromDim = dim(p.getWorld());
        } else if (e.getRespawnReason() == PlayerRespawnEvent.RespawnReason.DEATH) {
            Object[] d = lastDeath.remove(p.getUniqueId());
            if (d == null) return;
            fromWorld = (String) d[0]; fromDim = (Dim) d[1];
        } else return;
        Location r = e.getRespawnLocation();
        World rw = r == null ? null : r.getWorld();
        if (!links.moveRespawn(fromWorld, fromDim, rw == null ? null : rw.getName(), dim(rw))) return;
        World smp = Bukkit.getWorld(links.smpWorld());
        if (smp == null) return;
        e.setRespawnLocation(smpRespawn(p, smp));
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { lastDeath.remove(e.getPlayer().getUniqueId()); }

    // ---------- commands ----------
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> status(s);
            case "setup" -> setup(s);
            case "reload" -> { load(); warnAboutWorlds(); s.sendMessage(ChatColor.GREEN + "SmpLink config reloaded."); status(s); }
            default -> s.sendMessage(ChatColor.YELLOW + "Use: /smplink [status|setup|reload]");
        }
        return true;
    }

    private List<String> otherNetherEndWorlds() {
        return Bukkit.getWorlds().stream().filter(w -> dim(w) != Dim.NORMAL).map(World::getName)
            .filter(n -> !n.equalsIgnoreCase(links.netherWorld()) && !n.equalsIgnoreCase(links.endWorld())).collect(Collectors.toList());
    }

    private void status(CommandSender s) {
        s.sendMessage(ChatColor.GOLD + "SmpLink " + ChatColor.GRAY + "- the nether and end belong to " + ChatColor.WHITE + links.smpWorld());
        for (String w : List.of(links.smpWorld(), links.netherWorld(), links.endWorld()))
            s.sendMessage(ChatColor.GRAY + "  " + w + ": " + (Bukkit.getWorld(w) != null ? ChatColor.GREEN + "loaded" : ChatColor.RED + "NOT LOADED (check config.yml)"));
        List<String> grouped = Bukkit.getWorlds().stream().filter(this::inGroup).map(World::getName).collect(Collectors.toList());
        s.sendMessage(ChatColor.GRAY + "  SMP worlds: " + ChatColor.WHITE + String.join(", ", grouped));
        s.sendMessage(ChatColor.GRAY + "  Respawn in " + links.smpWorld() + " after dying in the nether/end: " + (moveRespawns ? "on" : "off"));
        boolean mvinv = Bukkit.getPluginManager().isPluginEnabled("Multiverse-Inventories");
        s.sendMessage(ChatColor.GRAY + "  Multiverse-Inventories: " + (mvinv ? "installed. Run " + ChatColor.WHITE + "/smplink setup" + ChatColor.GRAY + " once to share inventories." : "not installed (inventories are already shared everywhere)."));
    }

    /** Runs the Multiverse-Inventories commands as the person who typed /smplink setup, so they see the replies. */
    private void setup(CommandSender s) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Multiverse-Inventories")) {
            s.sendMessage(ChatColor.YELLOW + "Multiverse-Inventories isn't installed, so there's nothing to set up - inventories are already shared."); return;
        }
        for (String w : List.of(links.smpWorld(), links.netherWorld(), links.endWorld()))
            if (Bukkit.getWorld(w) == null) { s.sendMessage(ChatColor.RED + "World '" + w + "' isn't loaded. Fix config.yml and /smplink reload first."); return; }
        s.sendMessage(ChatColor.GOLD + "Putting " + links.smpWorld() + ", its nether and its end in the inventory group '" + group + "'...");
        s.sendMessage(ChatColor.GRAY + "(An error on one of these, like 'group already exists' or 'not in group', is fine - the next one covers it.)");
        for (String c : links.inventoryCommands(group, otherNetherEndWorlds())) {
            s.sendMessage(ChatColor.DARK_GRAY + "> /" + c);
            try { Bukkit.dispatchCommand(s, c); } catch (Exception ex) { s.sendMessage(ChatColor.RED + "  failed: " + ex.getMessage()); }
        }
        s.sendMessage(ChatColor.GREEN + "Done. Check it with " + ChatColor.WHITE + "/mvinv info " + group);
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (args.length == 1) return List.of("status", "setup", "reload").stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        return List.of();
    }
}
