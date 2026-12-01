package org.bukkit;
public final class NamespacedKey {
    private final String ns, key;
    private NamespacedKey(String ns, String key) { this.ns = ns; this.key = key; }
    public static NamespacedKey fromString(String s) { String[] a = s.split(":", 2); return new NamespacedKey(a[0], a[1]); }
    @Override public String toString() { return ns + ":" + key; }
    @Override public boolean equals(Object o) { return o instanceof NamespacedKey k && k.toString().equals(toString()); }
    @Override public int hashCode() { return toString().hashCode(); }
}
