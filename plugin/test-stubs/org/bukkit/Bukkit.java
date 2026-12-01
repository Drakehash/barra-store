package org.bukkit;
import java.util.*;
import java.util.concurrent.*;
import org.bukkit.command.*;
import org.bukkit.plugin.*;
import org.bukkit.scheduler.*;
/** Test double for the real Bukkit class: records what the plugin does. */
public final class Bukkit {
    public static final List<String> RAN = new ArrayList<>();
    public static boolean hasPlayed = true;
    public static boolean rejectCommands = false;
    public static boolean disabled = false;
    public static Runnable scheduled;

    public static BukkitScheduler getScheduler() {
        return new BukkitScheduler() {
            public BukkitTask runTaskTimerAsynchronously(Plugin p, Runnable r, long d, long per) { scheduled = r; return () -> {}; }
            public <T> Future<T> callSyncMethod(Plugin p, Callable<T> c) {
                CompletableFuture<T> f = new CompletableFuture<>();
                try { f.complete(c.call()); } catch (Exception e) { f.completeExceptionally(e); }
                return f;
            }
        };
    }
    public static boolean dispatchCommand(CommandSender s, String cmd) { RAN.add(cmd); return !rejectCommands; }
    public static ConsoleCommandSender getConsoleSender() { return new ConsoleCommandSender() {}; }
    public static OfflinePlayer getOfflinePlayer(String name) {
        return new OfflinePlayer() { public boolean hasPlayedBefore() { return hasPlayed; } public boolean isOnline() { return false; } };
    }
    public static PluginManager getPluginManager() { return p -> disabled = true; }
}
