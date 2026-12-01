import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
/** Usage: Harness <siteUrl> <key> <hasPlayedBefore:true|false> [rejectCommands:true|false] */
public class Harness {
    public static void main(String[] a) throws Exception {
        Bukkit.hasPlayed = Boolean.parseBoolean(a[2]);
        Bukkit.rejectCommands = a.length > 3 && Boolean.parseBoolean(a[3]);
        JavaPlugin.CONFIG.put("site-url", a[0]);
        JavaPlugin.CONFIG.put("key", a[1]);
        JavaPlugin.CONFIG.put("poll-seconds", 10);
        JavaPlugin.CONFIG.put("allowed-commands", new ArrayList<>(List.of("lp user ")));
        JavaPlugin.CONFIG.put("require-player-joined", true);
        JavaPlugin plugin = new dev.barrapvp.storelink.StoreLinkPlugin();
        plugin.onEnable();
        if (Bukkit.disabled) { System.out.println("DISABLED"); return; }
        Bukkit.scheduled.run();                      // one poll cycle
        for (String c : Bukkit.RAN) System.out.println("RAN: " + c);
        System.out.println("DONE");
    }
}
