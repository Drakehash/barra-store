package dev.barrapvp.gamble;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Marks one of this plugin's windows (a table seat, or the chip picker) so the listener knows what it is looking at. */
final class GambleHolder implements InventoryHolder {
    final Session session;     // null for the chip picker
    final int seat;
    final BetPicker picker;    // null for a table
    private Inventory inventory;

    GambleHolder(Session session, int seat) { this.session = session; this.seat = seat; this.picker = null; }

    GambleHolder(BetPicker picker) { this.session = null; this.seat = -1; this.picker = picker; }

    void set(Inventory inventory) { this.inventory = inventory; }

    @Override public Inventory getInventory() { return inventory; }
}
