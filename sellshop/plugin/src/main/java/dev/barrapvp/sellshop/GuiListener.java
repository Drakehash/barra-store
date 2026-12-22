package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.ClickRules;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Every click, drag and close in the plugin's three windows. What may happen in the sell chest is decided by
 * {@link ClickRules} (which is tested); this class only turns an event into the facts that decision needs.
 */
final class GuiListener implements Listener {
    private final SellShopPlugin plugin;

    GuiListener(SellShopPlugin plugin) {
        this.plugin = plugin;
    }

    /** Our window, or null. getHolder(false) so that looking at a chest never makes the server copy the chest. */
    private static GuiHolder holderOf(Inventory top) {
        InventoryHolder holder = top.getHolder(false);
        return holder instanceof GuiHolder gui ? gui : null;
    }

    // ------------------------------------------------------------------------------------------------ clicks

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        GuiHolder holder = holderOf(top);
        if (holder == null) return;
        if (!(e.getWhoClicked() instanceof Player p)) {
            e.setCancelled(true);
            return;
        }
        if (holder instanceof CatalogHolder catalog) {
            e.setCancelled(true); // nothing can be taken out, put in or moved in the price list
            if (e.getClickedInventory() == top && isPress(e.getClick())) plugin.catalogGui().click(p, catalog, e.getRawSlot());
        } else if (holder instanceof ShopHolder shop) {
            e.setCancelled(true); // the shop only sells by pressing: nothing can be taken out, put in or moved
            if (e.getClickedInventory() == top && isPress(e.getClick())) plugin.shopGui().click(p, shop, e.getRawSlot(), e.getClick());
        } else if (holder instanceof SellHolder sell) {
            sellClick(p, sell, e, top);
        }
    }

    private void sellClick(Player p, SellHolder holder, InventoryClickEvent e, Inventory top) {
        if (holder.settled) { // it is being closed: nothing moves any more
            e.setCancelled(true);
            return;
        }
        Inventory clicked = e.getClickedInventory();
        if (clicked == null) return; // outside the window: dropping the item on the cursor is fine
        boolean topClicked = clicked == top;
        int raw = e.getRawSlot();

        if (topClicked && raw >= SellGui.AREA) { // a button
            e.setCancelled(true);
            if (!isPress(e.getClick())) return;
            switch (raw) {
                case SellGui.SLOT_SELL -> plugin.sellGui().pressSell(p, holder);
                case SellGui.SLOT_LIST -> plugin.sellGui().pressList(p, holder);
                case SellGui.SLOT_CLOSE -> plugin.sellGui().pressClose(p);
                default -> { }
            }
            return;
        }

        ClickRules.Verdict verdict = ClickRules.click(e.getAction().name(), topClicked, raw, SellGui.AREA,
            sellableOrEmpty(e.getCursor()), swapOk(e, p), sellableOrEmpty(e.getCurrentItem()));
        switch (verdict) {
            case ALLOW -> {
                if (topClicked || e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) plugin.sellGui().queueRefresh(holder);
            }
            case REJECT -> {
                e.setCancelled(true);
                plugin.msg(p, "rejected");
            }
            case DENY -> e.setCancelled(true);
        }
    }

    /** A real press on a button: left or right click, shifted or not. Not a double-click, not a number key, not a drop. */
    private static boolean isPress(ClickType type) {
        return type == ClickType.LEFT || type == ClickType.RIGHT || type == ClickType.SHIFT_LEFT || type == ClickType.SHIFT_RIGHT;
    }

    private boolean sellableOrEmpty(ItemStack s) {
        return s == null || s.getType().isAir() || plugin.prices().keyOf(s) != null;
    }

    /** The item a number key or the swap-hands key would bring into the clicked slot is empty or sellable. Anything unclear says no. */
    private boolean swapOk(InventoryClickEvent e, Player p) {
        ClickType type = e.getClick();
        if (type == ClickType.NUMBER_KEY) {
            int button = e.getHotbarButton();
            return button >= 0 && button <= 8 && sellableOrEmpty(p.getInventory().getItem(button));
        }
        if (type == ClickType.SWAP_OFFHAND) return sellableOrEmpty(p.getInventory().getItemInOffHand());
        return false;
    }

    // ------------------------------------------------------------------------------------------------ drags

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent e) {
        Inventory top = e.getView().getTopInventory();
        GuiHolder holder = holderOf(top);
        if (holder == null) return;
        if (!(holder instanceof SellHolder sell) || sell.settled) {
            e.setCancelled(true);
            return;
        }
        switch (ClickRules.drag(e.getRawSlots(), top.getSize(), SellGui.AREA, sellableOrEmpty(e.getOldCursor()))) {
            case ALLOW -> plugin.sellGui().queueRefresh(sell);
            case REJECT -> {
                e.setCancelled(true);
                if (e.getWhoClicked() instanceof Player p) plugin.msg(p, "rejected");
            }
            case DENY -> e.setCancelled(true);
        }
    }

    /** A creative player can't pick items out of either window. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onCreative(InventoryCreativeEvent e) {
        if (holderOf(e.getView().getTopInventory()) != null) e.setCancelled(true);
    }

    // ------------------------------------------------------------------------------------------------ closing

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (holderOf(e.getInventory()) instanceof SellHolder sell) {
            if (e.getPlayer() instanceof Player p) plugin.sellGui().settleClose(p, sell);
            plugin.sessions().remove(sell.owner, sell);
        }
    }

    /** Leaving closes the window too, but make sure nothing is left behind whatever order the server does things in. */
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        SellHolder sell = plugin.sessions().remove(e.getPlayer().getUniqueId());
        if (sell != null) plugin.sellGui().settleClose(e.getPlayer(), sell);
    }
}
