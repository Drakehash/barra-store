package org.bukkit;
import org.bukkit.plugin.Plugin;
public final class NamespacedKey {
    private final String ns, key;
    public NamespacedKey(String ns, String key) { this.ns = ns; this.key = key; }
    public NamespacedKey(Plugin p, String key) { this("barraskins", key); }
    public static NamespacedKey fromString(String s) { String[] a = s.split(":", 2); return new NamespacedKey(a[0], a[1]); }
    @Override public String toString() { return ns + ":" + key; }
    @Override public boolean equals(Object o) { return o instanceof NamespacedKey k && k.toString().equals(toString()); }
    @Override public int hashCode() { return toString().hashCode(); }
}
