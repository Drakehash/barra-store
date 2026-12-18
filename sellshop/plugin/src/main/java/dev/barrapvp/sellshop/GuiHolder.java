package dev.barrapvp.sellshop;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Marks an inventory as one of this plugin's windows, so its clicks are recognised without looking at titles. */
abstract class GuiHolder implements InventoryHolder {
    Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
