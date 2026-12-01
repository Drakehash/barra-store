package org.bukkit.plugin.java;
import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.*;
public abstract class JavaPlugin implements Plugin {
    public static final Map<String, Object> CONFIG = new HashMap<>();
    public static final Map<String, Object> COMMANDS = new HashMap<>();
    public void onEnable() {}
    public void saveDefaultConfig() {}
    public FileConfiguration getConfig() { return new FileConfiguration(CONFIG); }
    public PluginCommand getCommand(String n) { return new PluginCommand(n); }
    public Server getServer() { return () -> (l, p) -> {}; }
}
