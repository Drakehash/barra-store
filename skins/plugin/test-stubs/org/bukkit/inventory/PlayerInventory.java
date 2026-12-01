package org.bukkit.inventory;
public class PlayerInventory {
    public ItemStack hand = new ItemStack(org.bukkit.Material.AIR); public ItemStack[] armor = new ItemStack[4];
    public ItemStack getItemInMainHand() { return hand; }
    public ItemStack[] getArmorContents() { return armor.clone(); }
    public void setArmorContents(ItemStack[] a) { armor = a; }
}
