package org.bukkit.plugin.java;
import java.util.*;
import java.util.logging.Logger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
public abstract class JavaPlugin implements Plugin {
    public static final Map<String, Object> CONFIG = new HashMap<>();
    private static final Logger LOG = Logger.getLogger("BarraStoreLink");
    public void onEnable() {}
    public void onDisable() {}
    public void saveDefaultConfig() {}
    public void reloadConfig() {}
    public FileConfiguration getConfig() { return new FileConfiguration(CONFIG); }
    public Logger getLogger() { return LOG; }
}
