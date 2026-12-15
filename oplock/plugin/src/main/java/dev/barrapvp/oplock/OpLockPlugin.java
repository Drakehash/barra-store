package dev.barrapvp.oplock;

import dev.barrapvp.oplock.core.Guard;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.cacheddata.CachedPermissionData;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.query.QueryOptions;
import net.luckperms.api.util.Tristate;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class OpLockPlugin extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private LuckPerms lp;
    private List<String> smpWorlds = List.of();
    private List<String> allowedOnSmp = List.of();
    private String defaultGroup = "default";
    /** Transient LuckPerms nodes this plugin added, per player. */
    private final Map<UUID, Set<Node>> added = new HashMap<>();
    /** Players who were op before entering the SMP and get op back when they leave. */
    private final Set<UUID> reop = new HashSet<>();
    private File dataFile;

    @Override
    public void onEnable() {
        lp = LuckPermsProvider.get();
        saveDefaultConfig();
        dataFile = new File(getDataFolder(), "data.yml");
        for (String s : YamlConfiguration.loadConfiguration(dataFile).getStringList("reop")) {
            try { reop.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
        }
        load();
        getServer().getPluginManager().registerEvents(this, this);
        // Re-check every 2 seconds: catches /op, /lp changes and world changes we missed.
        Bukkit.getScheduler().runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(this::apply), 40L, 40L);
        Bukkit.getOnlinePlayers().forEach(this::apply);
    }

    @Override
    public void onDisable() {
        // Lift the lock for everyone online; anyone still in the SMP stays deopped (op comes back when they leave).
        for (Player p : Bukkit.getOnlinePlayers()) clearNodes(p);
        save();
    }

    private void load() {
        reloadConfig();
        smpWorlds = getConfig().getStringList("smp-worlds");
        allowedOnSmp = getConfig().getStringList("allowed-commands-on-smp-players");
        defaultGroup = getConfig().getString("default-group", "default");
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        List<String> l = new ArrayList<>();
        for (UUID u : reop) l.add(u.toString());
        y.set("reop", l);
        try { y.save(dataFile); } catch (IOException e) { getLogger().warning("Could not save data.yml: " + e.getMessage()); }
    }

    private boolean inSmp(Player p) { return Guard.isSmp(p.getWorld().getName(), smpWorlds); }
    /**
     * Bypass only counts when oplock.bypass is set by name in LuckPerms (on the player or one of their groups).
     * A * wildcard or being op does NOT give it, so admins with * are still locked.
     */
    private boolean isExempt(Player p) {
        User user = lp.getUserManager().getUser(p.getUniqueId());
        if (user == null) return false;
        Boolean v = user.getCachedData().getPermissionData(lp.getContextManager().getQueryOptions(p))
                .getPermissionMap().get("oplock.bypass");
        return Boolean.TRUE.equals(v);
    }

    // ---------- core: lock or unlock one player ----------

    private void apply(Player p) {
        if (inSmp(p) && !isExempt(p)) lock(p); else unlock(p);
    }

    private void lock(Player p) {
        boolean changed = false;
        if (p.isOp()) {
            p.setOp(false);
            reop.add(p.getUniqueId());
            save();
            changed = true;
        }
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) { p.setGameMode(GameMode.SURVIVAL); changed = true; }
        if (p.getAllowFlight() && p.getGameMode() == GameMode.SURVIVAL) { p.setFlying(false); p.setAllowFlight(false); }
        if (p.isInvulnerable()) p.setInvulnerable(false);

        User user = lp.getUserManager().getUser(p.getUniqueId());
        Group group = lp.getGroupManager().getGroup(defaultGroup);
        if (user == null || group == null) return;
        QueryOptions qo = lp.getContextManager().getQueryOptions(p);
        CachedPermissionData def = group.getCachedData().getPermissionData(qo);
        Set<Node> mine = added.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>());

        // 1) Turn off every permission they have that the default group doesn't.
        Map<String, Boolean> have = user.getCachedData().getPermissionData(qo).getPermissionMap();
        Set<String> ours = new HashSet<>();
        for (Node n : mine) ours.add(n.getKey());
        for (String key : Guard.toRevoke(have, k -> ours.contains(k) || def.checkPermission(k) == Tristate.TRUE)) {
            Node n = Node.builder(key).value(false).build();
            if (mine.add(n)) { user.transientData().add(n); changed = true; }
        }
        // 2) Turning off a wildcard like * would also hide perms every normal player gets
        //    from plugin defaults, so give those back (unless the default group turns them off).
        for (Permission perm : Bukkit.getPluginManager().getPermissions()) {
            PermissionDefault d = perm.getDefault();
            if (d != PermissionDefault.TRUE && d != PermissionDefault.NOT_OP) continue;
            String key = perm.getName().toLowerCase(Locale.ROOT);
            if (def.checkPermission(key) == Tristate.FALSE) continue;
            Node n = Node.builder(key).value(true).build();
            if (mine.add(n)) user.transientData().add(n);
        }
        if (changed) msg(p, "locked");
    }

    private void unlock(Player p) {
        boolean had = clearNodes(p);
        if (reop.remove(p.getUniqueId())) {
            p.setOp(true);
            save();
            had = true;
        }
        if (had) msg(p, "unlocked");
    }

    private boolean clearNodes(Player p) {
        Set<Node> mine = added.remove(p.getUniqueId());
        if (mine == null || mine.isEmpty()) return false;
        User user = lp.getUserManager().getUser(p.getUniqueId());
        if (user != null) for (Node n : mine) user.transientData().remove(n);
        return true;
    }

    // ---------- events ----------

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWorld(PlayerChangedWorldEvent e) { apply(e.getPlayer()); }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        apply(e.getPlayer());
        // LuckPerms may still be loading the user on the first tick, so check again shortly after.
        Bukkit.getScheduler().runTaskLater(this, () -> { if (e.getPlayer().isOnline()) apply(e.getPlayer()); }, 10L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { added.remove(e.getPlayer().getUniqueId()); }

    /** Lock first, so a command typed the moment they arrive is already checked with default perms. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (isExempt(p)) return;
        if (inSmp(p)) { lock(p); return; }
        // Staff outside the SMP can't use admin commands on players inside it.
        if (!getConfig().getBoolean("block-commands-on-smp-players", true) || !isStaff(p)) return;
        Set<String> names = new HashSet<>();
        for (Player o : Bukkit.getOnlinePlayers()) if (o != p && inSmp(o)) names.add(o.getName().toLowerCase(Locale.ROOT));
        if (Guard.reachesSmp(e.getMessage(), names, allowedOnSmp)) {
            e.setCancelled(true);
            msg(p, "blocked-target");
        }
    }

    /** Op, or has any permission the default group doesn't. */
    private boolean isStaff(Player p) {
        if (p.isOp()) return true;
        User user = lp.getUserManager().getUser(p.getUniqueId());
        Group group = lp.getGroupManager().getGroup(defaultGroup);
        if (user == null || group == null) return false;
        QueryOptions qo = lp.getContextManager().getQueryOptions(p);
        CachedPermissionData def = group.getCachedData().getPermissionData(qo);
        return !Guard.toRevoke(user.getCachedData().getPermissionData(qo).getPermissionMap(),
                k -> def.checkPermission(k) == Tristate.TRUE).isEmpty();
    }

    // ---------- misc ----------

    private void msg(Player p, String k) {
        String s = getConfig().getString("messages." + k, "");
        if (s != null && !s.isEmpty()) p.sendMessage(MM.deserialize(s));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("reload")) {
            if (s instanceof Player pl && inSmp(pl)) { s.sendMessage(MM.deserialize("<red>Not from inside the SMP.")); return true; }
            load();
            for (Player p : Bukkit.getOnlinePlayers()) { clearNodes(p); apply(p); }
            s.sendMessage(MM.deserialize("<green>OpLock reloaded."));
            return true;
        }
        s.sendMessage(MM.deserialize("<yellow>/oplock reload"));
        return true;
    }
}
