package org.bukkit.inventory.meta.components;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
public class EquippableComponent {
    public EquipmentSlot slot = EquipmentSlot.HEAD; public NamespacedKey model;
    public EquippableComponent(NamespacedKey m) { model = m; }
    public NamespacedKey getModel() { return model; }
    public void setModel(NamespacedKey k) { model = k; }
    public void setSlot(EquipmentSlot s) { slot = s; }
    public EquipmentSlot getSlot() { return slot; }
}
