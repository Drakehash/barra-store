package dev.barrapvp.sellshop;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.PluginCommand;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerLoadEvent;

import java.util.Locale;
import java.util.Set;

/**
 * Keeps /sell and /shop pointing at SellShop, whatever else is installed.
 *
 * 1. When the server has fully started (after every plugin and the commands.yml aliases), SellShop claims /sell and /shop again,
 *    so a plugin that loaded later (or an alias like "sell: essentials:sell") can't steal them.
 * 2. Safety net: if something still grabs /sell or /shop afterwards, a typed /sell or /shop is sent to /sellshop:sell or
 *    /sellshop:shop instead, so players always get SellShop.
 */
final class CommandGuard implements Listener {
    private static final Set<String> MINE = Set.of("sell", "shop", "sellshop");
    private final SellShopPlugin plugin;

    CommandGuard(SellShopPlugin plugin) { this.plugin = plugin; }

    @EventHandler
    public void onServerLoad(ServerLoadEvent e) {
        plugin.claimCommands();
        // Some plugins register commands a moment after start-up; claim once more shortly after.
        Bukkit.getScheduler().runTaskLater(plugin, plugin::claimCommands, 200L);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.getConfig().getBoolean("settings.takeover-command", true)) return;
        String msg = e.getMessage();
        if (!msg.startsWith("/")) return;
        String rest = msg.substring(1);
        int sp = rest.indexOf(' ');
        String label = (sp < 0 ? rest : rest.substring(0, sp)).toLowerCase(Locale.ROOT);
        if (label.contains(":") || !MINE.contains(label)) return;
        Command owner = Bukkit.getCommandMap().getCommand(label);
        if (owner instanceof PluginCommand pc && pc.getPlugin() == plugin) return;    // already ours: nothing to do
        String target = label.equals("shop") ? "shop" : "sell";
        e.setMessage("/sellshop:" + target + (sp < 0 ? "" : rest.substring(sp)));
    }
}
