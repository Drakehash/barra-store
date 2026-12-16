package dev.barrapvp.dragonegg;

import dev.barrapvp.dragonegg.core.EggRules;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class DragonEggPlugin extends JavaPlugin implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private NamespacedKey key;
    private BukkitTask task;
    private double amount;
    private final Set<UUID> boosted = new HashSet<>();

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "egg_health");
        saveDefaultConfig();
        load();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        for (Player p : Bukkit.getOnlinePlayers()) setBoost(p, false);
    }

    private void load() {
        reloadConfig();
        amount = EggRules.modifierAmount(getConfig().getDouble("health-multiplier", 2.0));
        if (task != null) task.cancel();
        long every = Math.max(1, getConfig().getLong("check-interval-ticks", 10));
        task = Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) setBoost(p, !ignored(p.getWorld()) && hasEgg(p));
        }, 1L, every);
    }

    // ---------- health ----------

    private static boolean isEgg(ItemStack i) { return i != null && i.getType() == Material.DRAGON_EGG; }
    private static boolean isBundle(ItemStack i) { return i != null && i.getType().name().endsWith("BUNDLE"); }

    private boolean hasEgg(Player p) {
        PlayerInventory inv = p.getInventory();
        for (ItemStack i : inv.getContents()) if (isEgg(i)) return true; // storage, armour, offhand
        return isEgg(p.getItemOnCursor());
    }

    private void setBoost(Player p, boolean on) {
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH);
        if (hp == null) return;
        AttributeModifier cur = hp.getModifier(key);
        boolean want = on && amount > 0;
        if (want) {
            if (cur != null && cur.getAmount() == amount) return;
            if (cur != null) hp.removeModifier(key);
            hp.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
            if (boosted.add(p.getUniqueId())) msg(p, "gained");
        } else if (cur != null) {
            hp.removeModifier(key);
            double max = hp.getValue();
            if (p.getHealth() > max) p.setHealth(max);
            if (boosted.remove(p.getUniqueId())) msg(p, "lost");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { boosted.remove(e.getPlayer().getUniqueId()); }

    // ---------- containers ----------

    /** Bypass permission, or the player is in a vanilla world listed in ignored-worlds. */
    private boolean bypass(Player p) { return p.hasPermission("dragonegg.bypass") || ignored(p.getWorld()); }

    private boolean ignored(org.bukkit.World w) {
        return w != null && getConfig().getStringList("ignored-worlds").stream().anyMatch(w.getName()::equalsIgnoreCase);
    }

    private static boolean ownTop(InventoryView v) {
        InventoryType t = v.getTopInventory().getType();
        return t == InventoryType.CRAFTING || t == InventoryType.CREATIVE;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || bypass(p)) return;
        InventoryView v = e.getView();
        boolean clickedTop = e.getClickedInventory() != null && e.getClickedInventory().equals(v.getTopInventory());
        ItemStack swap = null;
        if (e.getClick() == ClickType.NUMBER_KEY && e.getHotbarButton() >= 0) swap = p.getInventory().getItem(e.getHotbarButton());
        else if (e.getClick() == ClickType.SWAP_OFFHAND) swap = p.getInventory().getItemInOffHand();
        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();
        if (EggRules.blocksClick(e.getAction().name(), clickedTop, ownTop(v),
                isEgg(cursor), isEgg(current), isEgg(swap), isBundle(cursor), isBundle(current))) {
            e.setCancelled(true);
            msg(p, "no-containers");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || bypass(p)) return;
        InventoryView v = e.getView();
        if (EggRules.blocksDrag(isEgg(e.getOldCursor()), ownTop(v), v.getTopInventory().getSize(), e.getRawSlots())) {
            e.setCancelled(true);
            msg(p, "no-containers");
        }
    }

    /** Hoppers, droppers and hopper minecarts moving an egg. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent e) {
        if (isEgg(e.getItem()) && !(e.getSource().getLocation() != null && ignored(e.getSource().getLocation().getWorld()))) e.setCancelled(true);
    }

    /** Hoppers and hopper minecarts sucking up a dropped egg. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperPickup(InventoryPickupItemEvent e) {
        if (isEgg(e.getItem().getItemStack()) && !ignored(e.getItem().getWorld())) e.setCancelled(true);
    }

    /** Allays and other mobs picking up a dropped egg. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMobPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player) && isEgg(e.getItem().getItemStack()) && !ignored(e.getEntity().getWorld())) e.setCancelled(true);
    }

    /** Decorated pots and shelves take items with a right-click. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || !isEgg(e.getItem()) || bypass(e.getPlayer())) return;
        Block b = e.getClickedBlock();
        if (b == null) return;
        String n = b.getType().name();
        if (n.equals("DECORATED_POT") || n.endsWith("_SHELF")) {
            e.setCancelled(true);
            msg(e.getPlayer(), "no-containers");
        }
    }

    /** Handing the egg to an allay. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Allay) || bypass(e.getPlayer())) return;
        if (isEgg(e.getPlayer().getInventory().getItem(e.getHand()))) {
            e.setCancelled(true);
            msg(e.getPlayer(), "no-containers");
        }
    }

    // ---------- misc ----------

    private void msg(Player p, String k) {
        String s = getConfig().getString("messages." + k, "");
        if (s != null && !s.isEmpty()) p.sendActionBar(MM.deserialize(s));
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1 && a[0].equalsIgnoreCase("reload")) {
            load();
            s.sendMessage(MM.deserialize("<green>DragonEgg reloaded."));
            return true;
        }
        s.sendMessage(MM.deserialize("<yellow>/dragonegg reload"));
        return true;
    }
}
