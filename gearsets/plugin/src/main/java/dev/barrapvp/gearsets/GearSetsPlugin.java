package dev.barrapvp.gearsets;

import dev.barrapvp.gearsets.core.Rules;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

/**
 * /gear save <name> saves your whole inventory (armour and offhand included) as a gear set.
 * /gear <name> loads it, replacing your inventory, but only in the worlds in config.yml (ffa by default).
 * Items are stored with all their data, so custom weapons and skins come back exactly as saved.
 */
public final class GearSetsPlugin extends JavaPlugin implements Listener {
    private Rules rules;
    private File setsFile;
    private YamlConfiguration sets;
    private final Map<UUID, Long> lastLoad = new ConcurrentHashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        setsFile = new File(getDataFolder(), "gearsets.yml");
        sets = YamlConfiguration.loadConfiguration(setsFile);
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        rules = new Rules(getConfig().getStringList("load-worlds"), getConfig().getLong("cooldown-seconds", 3) * 1000L);
    }

    private String msg(String key, String def) {
        return ChatColor.translateAlternateColorCodes('&', getConfig().getString("messages." + key, def));
    }

    private List<String> names() {
        ConfigurationSection s = sets.getConfigurationSection("sets");
        return s == null ? List.of() : s.getKeys(false).stream().sorted().collect(Collectors.toList());
    }

    private void saveSets() {
        try { sets.save(setsFile); } catch (IOException e) { getLogger().warning("Couldn't save gearsets.yml: " + e.getMessage()); }
    }

    @org.bukkit.event.EventHandler public void onQuit(PlayerQuitEvent e) { lastLoad.remove(e.getPlayer().getUniqueId()); }

    // ---------- commands ----------
    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) { help(s, label); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> list(s, label);
            case "save" -> { if (admin(s)) save(s, args); }
            case "delete" -> { if (admin(s)) delete(s, args); }
            case "reload" -> { if (admin(s)) { load(); sets = YamlConfiguration.loadConfiguration(setsFile); s.sendMessage(ChatColor.GREEN + "GearSets reloaded."); } }
            default -> loadSet(s, args[0]);
        }
        return true;
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("gearsets.admin")) return true;
        s.sendMessage(msg("no-permission", "&cYou don't have permission to do that."));
        return false;
    }

    private void help(CommandSender s, String label) {
        s.sendMessage(ChatColor.GOLD + "Gear sets " + ChatColor.GRAY + "- load one with " + ChatColor.WHITE + "/" + label + " <name>");
        list(s, label);
        if (s.hasPermission("gearsets.admin"))
            s.sendMessage(ChatColor.GRAY + "Admin: /" + label + " save <name> | delete <name> | reload");
    }

    private void list(CommandSender s, String label) {
        List<String> n = names();
        s.sendMessage(n.isEmpty() ? msg("none", "&7No gear sets yet.")
            : ChatColor.GRAY + "Gear sets: " + ChatColor.AQUA + String.join(ChatColor.GRAY + ", " + ChatColor.AQUA, n));
    }

    private void save(CommandSender s, String[] args) {
        if (!(s instanceof Player p)) { s.sendMessage("Run this in game - it saves your own inventory."); return; }
        String name = args.length < 2 ? null : Rules.cleanName(args[1]);
        if (name == null || Rules.reserved(name)) { p.sendMessage(msg("bad-name", "&cUse a name with only letters, numbers, _ or - (max 32).")); return; }
        ItemStack[] contents = p.getInventory().getContents();
        String data = Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(Arrays.asList(contents)));
        boolean existed = sets.contains("sets." + name);
        sets.set("sets." + name + ".items", data);
        sets.set("sets." + name + ".saved-by", p.getName());
        sets.set("sets." + name + ".saved-at", System.currentTimeMillis());
        saveSets();
        p.sendMessage(msg(existed ? "updated" : "saved", existed ? "&aUpdated gear set &f{name}&a." : "&aSaved gear set &f{name}&a.").replace("{name}", name));
    }

    private void delete(CommandSender s, String[] args) {
        String name = args.length < 2 ? null : Rules.cleanName(args[1]);
        if (name == null || !sets.contains("sets." + name)) { s.sendMessage(msg("unknown", "&cThere's no gear set called &f{name}&c.").replace("{name}", args.length < 2 ? "?" : args[1])); return; }
        sets.set("sets." + name, null);
        saveSets();
        s.sendMessage(msg("deleted", "&aDeleted gear set &f{name}&a.").replace("{name}", name));
    }

    private void loadSet(CommandSender s, String raw) {
        if (!(s instanceof Player p)) { s.sendMessage("Players only."); return; }
        if (!p.hasPermission("gearsets.use")) { p.sendMessage(msg("no-permission", "&cYou don't have permission to do that.")); return; }
        String name = Rules.cleanName(raw);
        String data = name == null ? null : sets.getString("sets." + name + ".items");
        if (data == null) { p.sendMessage(msg("unknown", "&cThere's no gear set called &f{name}&c.").replace("{name}", raw)); return; }
        boolean bypass = p.hasPermission("gearsets.bypass");
        if (!bypass && !rules.canLoadIn(p.getWorld().getName())) { p.sendMessage(msg("wrong-world", "&cGear sets only work in FFA.")); return; }
        if (getConfig().getBoolean("per-set-permission", false) && !bypass && !p.hasPermission("gearsets.set." + name)) {
            p.sendMessage(msg("no-permission", "&cYou don't have permission to do that.")); return;
        }
        long left = rules.cooldownLeft(lastLoad.getOrDefault(p.getUniqueId(), 0L), System.currentTimeMillis());
        if (left > 0 && !bypass) {
            p.sendMessage(msg("cooldown", "&cWait &e{s}s &cbefore loading another gear set.").replace("{s}", String.valueOf(Rules.secondsUp(left))));
            return;
        }
        ItemStack[] items;
        try {
            items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(data));
        } catch (Exception ex) {
            p.sendMessage(ChatColor.RED + "That gear set couldn't be read. Ask staff to save it again.");
            getLogger().warning("Gear set '" + name + "' couldn't be read: " + ex.getMessage());
            return;
        }
        ItemStack[] fit = new ItemStack[p.getInventory().getContents().length];
        for (int i = 0; i < fit.length && i < items.length; i++) fit[i] = (items[i] == null || items[i].isEmpty()) ? null : items[i];
        p.setItemOnCursor(null);
        p.getInventory().setContents(fit);
        if (getConfig().getBoolean("clear-effects-on-load", true))
            for (PotionEffect e : p.getActivePotionEffects()) p.removePotionEffect(e.getType());
        if (getConfig().getBoolean("heal-on-load", true)) {
            var max = p.getAttribute(Attribute.MAX_HEALTH);
            p.setHealth(max == null ? 20.0 : max.getValue());
            p.setFoodLevel(20); p.setSaturation(20f); p.setFireTicks(0);
        }
        p.updateInventory();
        lastLoad.put(p.getUniqueId(), System.currentTimeMillis());
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1f, 1f);
        p.sendMessage(msg("loaded", "&aLoaded gear set &f{name}&a.").replace("{name}", name));
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (args.length == 1) {
            List<String> o = new ArrayList<>(names());
            o.add("list");
            if (s.hasPermission("gearsets.admin")) o.addAll(List.of("save", "delete", "reload"));
            return o.stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("delete") && s.hasPermission("gearsets.admin"))
            return names().stream().filter(x -> x.startsWith(args[1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        return List.of();
    }
}
