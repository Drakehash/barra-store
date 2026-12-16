package dev.barrapvp.clientguard;

import dev.barrapvp.clientguard.core.Detector;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

/**
 * Kicks players whose client says it's a cheat client (its "brand"), or who have a cheat mod that
 * registers a known mod channel. Cheaters can hide both, so use this together with an anticheat like Grim.
 */
public final class ClientGuardPlugin extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private Detector detector;

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        detector = new Detector(getConfig().getStringList("blocked-brands"), getConfig().getStringList("blocked-channels"));
    }

    private boolean exempt(Player p) { return p.hasPermission("clientguard.bypass"); }

    /** The client sends its brand right after joining, so check a moment later. */
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline() || exempt(p)) return;
            String brand = p.getClientBrandName();
            String hit = detector.badBrand(brand);
            if (hit != null) punish(p, "client brand '" + brand + "'");
            else if (getConfig().getBoolean("log-brands", true)) getLogger().info(p.getName() + " joined with client: " + brand);
        }, 40L);
    }

    /** Mods announce themselves by registering plugin channels. */
    @EventHandler
    public void onChannel(PlayerRegisterChannelEvent e) {
        Player p = e.getPlayer();
        if (exempt(p) || detector.badChannel(e.getChannel()) == null) return;
        String ch = e.getChannel();
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline()) punish(p, "mod channel '" + ch + "'"); });
    }

    private void punish(Player p, String reason) {
        getLogger().warning("Kicked " + p.getName() + " for " + reason);
        String alert = getConfig().getString("staff-alert", "");
        if (alert != null && !alert.isEmpty())
            for (Player o : Bukkit.getOnlinePlayers())
                if (o.hasPermission("clientguard.alerts")) o.sendMessage(MM.deserialize(alert.replace("<player>", p.getName()).replace("<reason>", reason)));
        p.kick(MM.deserialize(getConfig().getString("kick-message", "<red>Cheat clients and cheat mods aren't allowed.")));
        for (String cmd : getConfig().getStringList("extra-commands"))
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("<player>", p.getName()));
    }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("reload")) { load(); s.sendMessage(MM.deserialize("<green>ClientGuard reloaded.")); return true; }
        if (a.length > 1 && a[0].equalsIgnoreCase("check")) {
            Player p = Bukkit.getPlayerExact(a[1]);
            if (p == null) { s.sendMessage(MM.deserialize("<red>That player isn't online.")); return true; }
            s.sendMessage(MM.deserialize("<gold>" + p.getName() + "</gold> <gray>client:</gray> <white>" + p.getClientBrandName()));
            s.sendMessage(MM.deserialize("<gray>Mod channels:</gray> <white>" + String.join(", ", p.getListeningPluginChannels())));
            return true;
        }
        s.sendMessage(MM.deserialize("<yellow>/clientguard check <player> | reload"));
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return List.of("check", "reload");
        if (a.length == 2) return null;
        return List.of();
    }
}
