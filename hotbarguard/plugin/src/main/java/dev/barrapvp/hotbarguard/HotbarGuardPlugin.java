package dev.barrapvp.hotbarguard;

import dev.barrapvp.hotbarguard.core.Rules;
import io.papermc.paper.datacomponent.DataComponentType;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Stops items from creative saved hotbars (C + number) getting into the server.
 * Creative items with data the creative menu never gives (names, enchantments, chest contents,
 * entity data...) are cleaned to a plain item, and banned items (command blocks, barriers...) are removed.
 */
public final class HotbarGuardPlugin extends JavaPlugin implements Listener {
    private static final long HELD_MEMORY_MS = 30_000;

    private Rules rules;
    private Set<String> worlds;
    private boolean notify, log;
    /** Items each player recently had in a slot, so moving their own items around isn't flagged. */
    private final Map<UUID, Deque<Object[]>> recent = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMessage = new ConcurrentHashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    private void load() {
        reloadConfig();
        List<String> allowed = getConfig().isList("allowed-data") ? getConfig().getStringList("allowed-data") : Rules.DEFAULT_ALLOWED;
        List<String> banned = getConfig().isList("banned-items") ? getConfig().getStringList("banned-items") : Rules.DEFAULT_BANNED;
        rules = new Rules(allowed, banned, "remove".equalsIgnoreCase(getConfig().getString("action", "strip")));
        worlds = getConfig().getStringList("worlds").stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        notify = getConfig().getBoolean("tell-player", true);
        log = getConfig().getBoolean("log-to-console", true);
    }

    private boolean applies(Player p) {
        if (p.hasPermission("hotbarguard.bypass")) return false;
        return worlds.isEmpty() || worlds.contains(p.getWorld().getName().toLowerCase(Locale.ROOT));
    }

    // ---------- reading an item ----------
    private static boolean empty(ItemStack i) { return i == null || i.getType().isAir() || i.getAmount() <= 0; }

    private static String itemKey(ItemStack i) { return i.getType().getKey().toString(); }

    /** Every kind of data this stack changes compared to a normal one of its type. */
    private static List<String> overridden(ItemStack i) {
        List<String> o = new ArrayList<>();
        for (DataComponentType t : Registry.DATA_COMPONENT_TYPE) {
            try { if (i.isDataOverridden(t)) o.add(t.getKey().toString()); } catch (Throwable ignored) { }
        }
        return o;
    }

    /** An enchanted book holding an enchantment above its normal max (e.g. Sharpness 255). */
    private static boolean overLevel(ItemStack i) {
        ItemMeta m = i.getItemMeta();
        if (!(m instanceof EnchantmentStorageMeta es)) return false;
        for (Map.Entry<Enchantment, Integer> e : es.getStoredEnchants().entrySet())
            if (e.getValue() > e.getKey().getMaxLevel()) return true;
        return false;
    }

    // ---------- "already had it" memory ----------
    private void remember(Player p, ItemStack i) {
        if (empty(i)) return;
        Deque<Object[]> d = recent.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        synchronized (d) {
            d.addLast(new Object[]{i.clone(), System.currentTimeMillis() + HELD_MEMORY_MS});
            while (d.size() > 64) d.removeFirst();
        }
    }

    private boolean alreadyHeld(Player p, ItemStack i) {
        for (ItemStack own : p.getInventory().getContents()) if (!empty(own) && own.isSimilar(i)) return true;
        if (!empty(p.getItemOnCursor()) && p.getItemOnCursor().isSimilar(i)) return true;
        Deque<Object[]> d = recent.get(p.getUniqueId());
        if (d == null) return false;
        long now = System.currentTimeMillis();
        synchronized (d) {
            d.removeIf(e -> (long) e[1] < now);
            for (Object[] e : d) if (((ItemStack) e[0]).isSimilar(i)) return true;
        }
        return false;
    }

    // ---------- events ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreative(InventoryCreativeEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !applies(p)) return;
        remember(p, e.getCurrentItem());   // what was in the slot before, so moving it elsewhere is allowed
        ItemStack item = e.getCursor();
        if (empty(item)) return;
        List<String> data = overridden(item);
        boolean over = overLevel(item);
        Rules.Verdict v = rules.decide(itemKey(item), data, over, alreadyHeld(p, item));
        if (v == Rules.Verdict.ALLOW) return;
        String what = item.getAmount() + "x " + itemKey(item);
        String why = rules.isBanned(itemKey(item)) ? "banned item" : over ? "enchantment above max level" : "data " + rules.foreignData(data);
        if (v == Rules.Verdict.REMOVE) {
            e.setCancelled(true);
            tell(p, "That item isn't allowed here, so it was removed.");
        } else {
            e.setCursor(new ItemStack(item.getType(), item.getAmount()));
            tell(p, "That item had saved-hotbar data, so you got a plain one instead.");
        }
        if (log) getLogger().info(p.getName() + " in " + p.getWorld().getName() + ": " + (v == Rules.Verdict.REMOVE ? "removed " : "cleaned ") + what + " (" + why + ")");
        getServer().getScheduler().runTask(this, p::updateInventory);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (!applies(p)) return;
        ItemStack item = e.getItemInHand();
        if (empty(item)) return;
        boolean banned = rules.isBanned(itemKey(item));
        boolean unsafe = p.getGameMode() == GameMode.CREATIVE && rules.unsafeToPlace(itemKey(item), overridden(item), overLevel(item));
        if (!banned && !unsafe) return;
        e.setCancelled(true);
        tell(p, banned ? "You can't place that block." : "You can't place blocks that came from a saved hotbar.");
        if (log) getLogger().info(p.getName() + " tried to place " + itemKey(item) + " in " + p.getWorld().getName() + " (blocked)");
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { recent.remove(e.getPlayer().getUniqueId()); lastMessage.remove(e.getPlayer().getUniqueId()); }

    private void tell(Player p, String msg) {
        if (!notify) return;
        long now = System.currentTimeMillis();
        Long last = lastMessage.get(p.getUniqueId());
        if (last != null && now - last < 1500) return;
        lastMessage.put(p.getUniqueId(), now);
        p.sendMessage(ChatColor.RED + msg);
    }

    @Override public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) { load(); s.sendMessage(ChatColor.GREEN + "HotbarGuard reloaded."); return true; }
        s.sendMessage(ChatColor.GOLD + "HotbarGuard " + ChatColor.GRAY + "- checking " + (worlds.isEmpty() ? "all worlds" : String.join(", ", worlds))
            + ". Use /hotbarguard reload after editing config.yml.");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        return args.length == 1 && "reload".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("reload") : List.of();
    }
}
