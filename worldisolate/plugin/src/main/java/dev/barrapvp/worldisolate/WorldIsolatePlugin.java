package dev.barrapvp.worldisolate;

import dev.barrapvp.worldisolate.core.Isolation;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.Event;
import org.bukkit.event.EventException;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.hanging.HangingEvent;
import org.bukkit.event.inventory.InventoryEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.vehicle.VehicleEvent;
import org.bukkit.event.weather.WeatherEvent;
import org.bukkit.event.world.WorldEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

/**
 * Makes the plugins in config.yml act as if the isolated worlds (the vanilla world) don't exist:
 * their event listeners never hear about anything that happens there, and their commands can't be used there.
 */
public final class WorldIsolatePlugin extends JavaPlugin implements Listener {
    private Isolation iso = new Isolation(List.of(), List.of());

    /** A listener of another plugin, wrapped so it skips events in isolated worlds. */
    private final class Wrapped extends RegisteredListener {
        final RegisteredListener original;
        Wrapped(RegisteredListener o) {
            super(o.getListener(), (l, e) -> { }, o.getPriority(), o.getPlugin(), o.isIgnoringCancelled());
            this.original = o;
        }
        @Override public void callEvent(Event event) throws EventException {
            if (iso.skip(getPlugin().getName(), worldOf(event))) return;
            original.callEvent(event);
        }
    }

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
        // Wait until every plugin has enabled, then wrap; re-check every 10s for listeners registered later.
        Bukkit.getScheduler().runTask(this, this::wrapAll);
        Bukkit.getScheduler().runTaskTimer(this, this::wrapAll, 200L, 200L);
    }

    @Override public void onDisable() { unwrapAll(); }

    private void load() {
        reloadConfig();
        iso = new Isolation(getConfig().getStringList("worlds"), getConfig().getStringList("plugins"));
    }

    // ---------- wrapping ----------

    /** Wraps every listener of the listed plugins. Returns how many were newly wrapped. */
    private int wrapAll() {
        int n = 0;
        for (HandlerList hl : HandlerList.getHandlerLists()) {
            for (RegisteredListener rl : hl.getRegisteredListeners().clone()) {
                if (rl instanceof Wrapped || rl.getPlugin() == this || !iso.targets(rl.getPlugin().getName())) continue;
                hl.unregister(rl);
                hl.register(new Wrapped(rl));
                n++;
            }
        }
        if (n > 0) getLogger().info("Isolated " + n + " listener(s) from " + iso.plugins() + " in " + iso.worlds());
        return n;
    }

    /** Puts every wrapped listener back to normal (on disable, and before a reload). */
    private void unwrapAll() {
        for (HandlerList hl : HandlerList.getHandlerLists()) {
            for (RegisteredListener rl : hl.getRegisteredListeners().clone()) {
                if (rl instanceof Wrapped w) { hl.unregister(w); hl.register(w.original); }
            }
        }
    }

    /** The world an event happened in, or null if it can't tell (those events are never skipped). */
    static String worldOf(Event e) {
        try {
            World w = null;
            if (e instanceof PlayerEvent pe) w = pe.getPlayer().getWorld();
            else if (e instanceof EntityEvent ee) w = ee.getEntity().getWorld();
            else if (e instanceof BlockEvent be) w = be.getBlock().getWorld();
            else if (e instanceof InventoryEvent ie) {
                HumanEntity h = ie.getView().getPlayer();
                w = h.getWorld();
            }
            else if (e instanceof InventoryMoveItemEvent me) { Location l = me.getSource().getLocation(); w = l == null ? null : l.getWorld(); }
            else if (e instanceof InventoryPickupItemEvent pe) w = pe.getItem().getWorld();
            else if (e instanceof VehicleEvent ve) w = ve.getVehicle().getWorld();
            else if (e instanceof HangingEvent he) w = he.getEntity().getWorld();
            else if (e instanceof WeatherEvent we) w = we.getWorld();
            else if (e instanceof WorldEvent we) w = we.getWorld();
            return w == null ? null : w.getName();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ---------- commands of isolated plugins ----------

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!getConfig().getBoolean("block-commands", true)) return;
        if (!iso.isolatedWorld(e.getPlayer().getWorld().getName()) || e.getPlayer().hasPermission("worldisolate.bypass")) return;
        String label = Isolation.label(e.getMessage());
        if (label.isEmpty()) return;
        Command cmd = getServer().getCommandMap().getCommand(label);
        Plugin owner = cmd instanceof PluginCommand pc ? pc.getPlugin() : null;
        if (owner == null) {
            String typed = e.getMessage().trim().replaceFirst("^/+", "");
            int c = typed.indexOf(':'), sp = typed.indexOf(' ');
            if (c > 0 && (sp < 0 || c < sp)) owner = Bukkit.getPluginManager().getPlugin(typed.substring(0, c));
        }
        if (owner != null && iso.targets(owner.getName())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(ChatColor.translateAlternateColorCodes('&',
                    getConfig().getString("message", "&cThat doesn't work in the vanilla world.")));
        }
    }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) {
            unwrapAll();
            load();
            int n = wrapAll();
            s.sendMessage(ChatColor.GREEN + "WorldIsolate reloaded: " + n + " listener(s) isolated.");
            return true;
        }
        int count = 0;
        Map<String, Integer> per = new TreeMap<>();
        for (HandlerList hl : HandlerList.getHandlerLists())
            for (RegisteredListener rl : hl.getRegisteredListeners())
                if (rl instanceof Wrapped) { count++; per.merge(rl.getPlugin().getName(), 1, Integer::sum); }
        s.sendMessage(ChatColor.GOLD + "WorldIsolate" + ChatColor.GRAY + " - worlds: " + ChatColor.WHITE + getConfig().getStringList("worlds"));
        s.sendMessage(ChatColor.GRAY + "Plugins switched off there: " + ChatColor.WHITE + getConfig().getStringList("plugins"));
        s.sendMessage(ChatColor.GRAY + "Listeners isolated: " + ChatColor.WHITE + count + " " + per);
        for (String p : getConfig().getStringList("plugins"))
            if (Bukkit.getPluginManager().getPlugin(p) == null) s.sendMessage(ChatColor.RED + "  No plugin called '" + p + "' - check the name in /plugins");
        s.sendMessage(ChatColor.GRAY + "/worldisolate reload");
        return true;
    }
}
