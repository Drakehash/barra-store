package dev.barrapvp.gamble;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.Inventory;

/** Nothing can be taken out of, or put into, any of the windows; a press on a button is passed to the game. */
final class GuiListener implements Listener {
    private final GamblePlugin plugin;

    GuiListener(GamblePlugin plugin) { this.plugin = plugin; }

    private static boolean isPress(ClickType t) { return t == ClickType.LEFT || t == ClickType.RIGHT || t == ClickType.SHIFT_LEFT || t == ClickType.SHIFT_RIGHT; }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof GambleHolder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != top || !isPress(e.getClick())) return;
        int slot = e.getRawSlot();
        if (h.picker != null) {
            if (h.picker.owner.getUniqueId().equals(p.getUniqueId())) h.picker.click(slot, e.getClick());
        } else if (h.session != null && h.seat >= 0 && p.getUniqueId().equals(h.session.ids[h.seat])) {
            h.session.click(h.seat, slot, e.getClick());
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof GambleHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onCreative(InventoryCreativeEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof GambleHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof GambleHolder h && h.picker != null && e.getPlayer() instanceof Player p) {
            // closing the chip picker with Escape is the same as cancelling it
            if (plugin.pickers.get(p.getUniqueId()) == h.picker) plugin.pickers.remove(p.getUniqueId());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { plugin.quit(e.getPlayer()); }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { plugin.joined(e.getPlayer()); }

    @EventHandler
    public void onPack(PlayerResourcePackStatusEvent e) {
        switch (e.getStatus().name()) {
            case "SUCCESSFULLY_LOADED" -> plugin.gfx().packStatus(e.getPlayer().getUniqueId(), true);
            case "DECLINED", "FAILED_DOWNLOAD", "INVALID_URL", "FAILED_RELOAD", "DISCARDED" -> plugin.gfx().packStatus(e.getPlayer().getUniqueId(), false);
            default -> { }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (plugin.shot.remove(e.getEntity().getUniqueId())) e.deathMessage(plugin.comp(plugin.text("messages.death-roulette"), "player", e.getEntity().getName()));
    }
}
