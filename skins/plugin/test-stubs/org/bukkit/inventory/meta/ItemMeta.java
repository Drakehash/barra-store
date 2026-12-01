package org.bukkit.inventory.meta;
import java.util.*;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.*;
public class ItemMeta implements Cloneable {
    public NamespacedKey itemModel; public EquippableComponent equippable;
    private final Map<String, Object> pdc = new HashMap<>();
    public void setItemModel(NamespacedKey k) { itemModel = k; }
    public NamespacedKey getItemModel() { return itemModel; }
    public boolean hasEquippable() { return equippable != null; }
    public EquippableComponent getEquippable() { return equippable == null ? new EquippableComponent(null) : equippable; }
    public void setEquippable(EquippableComponent e) { equippable = e; }
    public PersistentDataContainer getPersistentDataContainer() {
        return new PersistentDataContainer() {
            public <T> void set(NamespacedKey k, PersistentDataType<T> t, T v) { pdc.put(k.toString(), v); }
            public <T> boolean has(NamespacedKey k, PersistentDataType<T> t) { return pdc.containsKey(k.toString()); }
            @SuppressWarnings("unchecked") public <T> T get(NamespacedKey k, PersistentDataType<T> t) { return (T) pdc.get(k.toString()); }
            public void remove(NamespacedKey k) { pdc.remove(k.toString()); }
        };
    }
}
