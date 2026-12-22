package dev.barrapvp.cmdlock;

import dev.barrapvp.cmdlock.core.Lock;
import java.util.*;
import java.util.stream.Collectors;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Non-ops can only run the commands in allowed-commands (add them with /cmdlock add <command>).
 * Commands in always-blocked (sell, esell...) are blocked for everyone, ops included.
 */
public final class CmdLockPlugin extends JavaPlugin implements Listener {
    private Lock lock;

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        lock = new Lock(getConfig().getStringList("allowed-commands"), getConfig().getStringList("always-blocked"),
                getConfig().getStringList("vanilla-allowed-commands"));
    }

    private boolean vanilla(Player p) {
        String w = p.getWorld().getName();
        return getConfig().getStringList("vanilla-worlds").stream().anyMatch(w::equalsIgnoreCase);
    }

    private boolean free(Player p) { return p.hasPermission("cmdlock.bypass"); }

    private String msg(String key, String def) {
        return ChatColor.translateAlternateColorCodes('&', getConfig().getString("messages." + key, def));
    }

    /** The plugin that owns a bare command on this server ("sell" -> "sellshop"), or null. */
    private String owner(String typed) {
        String f = Lock.full(typed);
        if (f.contains(":")) return null;
        Command c = getServer().getCommandMap().getCommand(f);
        return c instanceof org.bukkit.command.PluginCommand pc ? pc.getPlugin().getName().toLowerCase(Locale.ROOT) : null;
    }

    private void refreshAll() { getServer().getOnlinePlayers().forEach(Player::updateCommands); }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        boolean vanilla = vanilla(p);
        if (lock.canRun(e.getMessage(), free(p), vanilla, owner(e.getMessage()))) return;
        e.setCancelled(true);
        String label = Lock.label(e.getMessage());
        boolean always = !lock.canRun(e.getMessage(), true, false, owner(e.getMessage()));
        p.sendMessage(always ? msg("always-blocked", "&cThat command is disabled. Use &e/sell &cor &e/ah &cto sell items.")
                    : vanilla ? msg("vanilla-blocked", "&cCommands are off in the vanilla world. Use &e/lobby &cto leave.")
                             : msg("blocked", "&cUnknown or blocked command."));
    }

    /** Players only see the commands they can actually use in tab-complete. */
    @EventHandler
    public void onCommandList(PlayerCommandSendEvent e) {
        boolean free = free(e.getPlayer());
        boolean vanilla = vanilla(e.getPlayer());
        e.getCommands().removeIf(c -> !lock.canRun(c, free, vanilla, owner(c)));
    }

    /** Re-send the tab-complete list when someone enters or leaves a vanilla world. */
    @EventHandler
    public void onWorld(PlayerChangedWorldEvent e) { e.getPlayer().updateCommands(); }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        List<String> allowed = new ArrayList<>(getConfig().getStringList("allowed-commands"));
        switch (sub) {
            case "add", "remove" -> {
                if (args.length < 2) { s.sendMessage(ChatColor.RED + "Use /cmdlock " + sub + " <command> [more commands...]"); return true; }
                List<String> changed = new ArrayList<>();
                for (int i = 1; i < args.length; i++) {
                    String name = Lock.clean(args[i]);
                    if (name.isEmpty()) continue;
                    boolean has = allowed.stream().map(Lock::clean).anyMatch(name::equals);
                    if (sub.equals("add") && !has) { allowed.add(name); changed.add(name); }
                    if (sub.equals("remove") && has) { allowed.removeIf(x -> Lock.clean(x).equals(name)); changed.add(name); }
                }
                getConfig().set("allowed-commands", allowed); saveConfig(); load(); refreshAll();
                s.sendMessage(changed.isEmpty() ? ChatColor.YELLOW + "Nothing changed."
                    : ChatColor.GREEN + (sub.equals("add") ? "Players can now use: " : "Players can no longer use: ") + ChatColor.WHITE + "/" + String.join(", /", changed));
            }
            case "reload" -> { load(); refreshAll(); s.sendMessage(ChatColor.GREEN + "CmdLock reloaded."); }
            default -> {
                s.sendMessage(ChatColor.GOLD + "Commands players can use (" + allowed.size() + "): " + ChatColor.WHITE
                    + (allowed.isEmpty() ? "none yet - add some with /cmdlock add <command>" : "/" + String.join(", /", allowed)));
                s.sendMessage(ChatColor.GOLD + "Blocked for everyone: " + ChatColor.WHITE + "/" + String.join(", /", getConfig().getStringList("always-blocked")));
                s.sendMessage(ChatColor.GRAY + "/cmdlock add <command...> | remove <command...> | reload");
            }
        }
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (args.length == 1) return List.of("add", "remove", "list", "reload").stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        if (args.length >= 2 && args[0].equalsIgnoreCase("remove"))
            return getConfig().getStringList("allowed-commands").stream().filter(x -> x.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        if (args.length >= 2 && args[0].equalsIgnoreCase("add"))
            return getServer().getCommandMap().getKnownCommands().keySet().stream().filter(k -> !k.contains(":"))
                .filter(k -> k.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).sorted().limit(50).collect(Collectors.toList());
        return List.of();
    }
}
