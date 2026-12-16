package dev.barrapvp.origintweaks;

import dev.barrapvp.origintweaks.core.Multipliers;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Method;
import java.util.*;

/** Extra per-origin tweaks for Origins-Reborn (and its addons): fall damage multipliers. */
public final class OriginTweaksPlugin extends JavaPlugin implements Listener {
    private Multipliers fall = new Multipliers(Map.of());
    private Set<String> worlds = Set.of();
    private Method getOrigins, getName, getDisplay;

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        try {
            getOrigins = Class.forName("com.starshootercity.OriginSwapper").getMethod("getOrigins", Player.class);
            Class<?> origin = Class.forName("com.starshootercity.Origin");
            getName = origin.getMethod("getName");
            getDisplay = origin.getMethod("getNameForDisplay");
        } catch (ReflectiveOperationException | LinkageError e) {
            getLogger().severe("Origins-Reborn not found - OriginTweaks does nothing until it's installed.");
        }
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        ConfigurationSection s = getConfig().getConfigurationSection("fall-damage-multiplier");
        fall = new Multipliers(s == null ? Map.of() : s.getValues(false));
        Set<String> w = new HashSet<>();
        for (String x : getConfig().getStringList("worlds")) w.add(x.toLowerCase(Locale.ROOT));
        worlds = w;
    }

    /** The player's origin names (file name and display name for each layer). */
    private List<String> origins(Player p) {
        List<String> out = new ArrayList<>();
        if (getOrigins == null) return out;
        try {
            for (Object o : (List<?>) getOrigins.invoke(null, p)) {
                if (o == null) continue;
                out.add(String.valueOf(getName.invoke(o)));
                out.add(String.valueOf(getDisplay.invoke(o)));
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) { }
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL || !(e.getEntity() instanceof Player p)) return;
        if (!worlds.isEmpty() && !worlds.contains(p.getWorld().getName().toLowerCase(Locale.ROOT))) return;
        double m = fall.forOrigins(origins(p));
        if (m != 1.0) e.setDamage(e.getDamage() * m);
    }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) { load(); s.sendMessage(ChatColor.GREEN + "OriginTweaks reloaded."); return true; }
        if (a.length > 1 && a[0].equalsIgnoreCase("check")) {
            Player p = getServer().getPlayerExact(a[1]);
            if (p == null) { s.sendMessage(ChatColor.RED + "Not online."); return true; }
            List<String> o = origins(p);
            s.sendMessage(ChatColor.GOLD + p.getName() + ChatColor.GRAY + " origins: " + ChatColor.WHITE + o
                + ChatColor.GRAY + " - fall damage x" + ChatColor.WHITE + fall.forOrigins(o));
            return true;
        }
        s.sendMessage(ChatColor.YELLOW + "/origintweaks check <player> | reload");
        return true;
    }
}
