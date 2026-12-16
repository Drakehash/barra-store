package dev.barrapvp.macelimit;

import dev.barrapvp.macelimit.core.Limits;
import java.util.*;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Maces can only get the enchantments in config.yml (default: Wind Burst, Mending, Unbreaking),
 * and Wind Burst can only go on maces. Works on anvils and enchanting tables.
 * Enchantments a mace already has are left alone, so plugin weapons keep working.
 */
public final class MaceLimitPlugin extends JavaPlugin implements Listener {
    private Limits limits;

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        List<String> a = getConfig().isList("allowed-on-mace") ? getConfig().getStringList("allowed-on-mace") : Limits.DEFAULT_ALLOWED;
        limits = new Limits(a);
    }

    private static Map<String, Integer> names(Map<Enchantment, Integer> m) {
        Map<String, Integer> o = new LinkedHashMap<>();
        if (m != null) for (Map.Entry<Enchantment, Integer> e : m.entrySet()) o.put(e.getKey().getKey().toString(), e.getValue());
        return o;
    }

    /** Vanilla worlds listed in ignored-worlds keep normal Minecraft mace enchanting. */
    private boolean ignored(org.bukkit.World w) {
        return w != null && getConfig().getStringList("ignored-worlds").stream().anyMatch(w.getName()::equalsIgnoreCase);
    }

    private static boolean isMace(ItemStack i) { return i != null && i.getType() == Material.MACE; }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent e) {
        if (ignored(e.getView().getPlayer().getWorld())) return;
        ItemStack result = e.getResult();
        if (result == null || result.getType().isAir() || result.getType() == Material.ENCHANTED_BOOK) return;
        ItemStack left = e.getInventory().getFirstItem();
        Map<String, Integer> before = left == null ? Map.of() : names(left.getEnchantments());
        List<String> bad = limits.newlyAddedNotAllowed(isMace(result), names(result.getEnchantments()), before);
        if (!bad.isEmpty()) e.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTablePreview(PrepareItemEnchantEvent e) {
        if (!isMace(e.getItem()) || ignored(e.getEnchanter().getWorld())) return;
        EnchantmentOffer[] offers = e.getOffers();
        for (EnchantmentOffer o : offers) {
            if (o == null || limits.allowedOnMace(o.getEnchantment().getKey().toString())) continue;
            o.setEnchantment(Enchantment.UNBREAKING);
            o.setEnchantmentLevel(Math.max(1, Math.min(3, o.getEnchantmentLevel())));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTable(EnchantItemEvent e) {
        if (!isMace(e.getItem()) || ignored(e.getEnchanter().getWorld())) return;
        Map<Enchantment, Integer> add = e.getEnchantsToAdd();
        add.keySet().removeIf(en -> !limits.allowedOnMace(en.getKey().toString()));
        if (add.isEmpty()) add.put(Enchantment.UNBREAKING, Math.max(1, Math.min(3, e.getLevelHint())));
    }

    @Override public boolean onCommand(CommandSender s, Command c, String l, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) { load(); s.sendMessage(ChatColor.GREEN + "MaceLimit reloaded."); return true; }
        s.sendMessage(ChatColor.GOLD + "MaceLimit " + ChatColor.GRAY + "- maces can only get: " + String.join(", ", getConfig().getStringList("allowed-on-mace")));
        return true;
    }
}
