package org.bukkit.inventory;
import org.bukkit.Material;
import org.bukkit.inventory.meta.ItemMeta;
public class ItemStack {
    private final Material type; private ItemMeta meta = new ItemMeta();
    public ItemStack(Material t) { type = t; }
    public Material getType() { return type; }
    public ItemMeta getItemMeta() { return meta; }
    public boolean setItemMeta(ItemMeta m) { meta = m; return true; }
}
