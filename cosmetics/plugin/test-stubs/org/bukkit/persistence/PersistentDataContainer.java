package org.bukkit.persistence;
import org.bukkit.NamespacedKey;
public interface PersistentDataContainer {
    <T> void set(NamespacedKey k, PersistentDataType<T> t, T v);
    <T> boolean has(NamespacedKey k, PersistentDataType<T> t);
    <T> T get(NamespacedKey k, PersistentDataType<T> t);
    void remove(NamespacedKey k);
}
