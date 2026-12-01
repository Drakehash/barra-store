package dev.barrapvp.cosmetics.core;

import java.util.*;
import java.util.function.Predicate;

/**
 * What each player has equipped: at most one cosmetic per type. Ownership is checked by the caller-supplied predicate.
 * Chat is handled off the main thread, so every method is synchronized.
 */
public final class Selections {
    public enum Result { EQUIPPED, UNKNOWN, NOT_OWNED }
    private final Map<UUID, EnumMap<Type, String>> map = new HashMap<>();

    public synchronized Result equip(UUID who, String id, Predicate<Catalog.Cosmetic> owns) {
        Catalog.Cosmetic c = Catalog.ALL.get(id == null ? "" : id.toLowerCase());
        if (c == null) return Result.UNKNOWN;
        if (!owns.test(c)) return Result.NOT_OWNED;
        map.computeIfAbsent(who, k -> new EnumMap<>(Type.class)).put(c.type(), c.id());
        return Result.EQUIPPED;
    }
    /** Returns true if something was removed. */
    public synchronized boolean unequip(UUID who, Type t) { EnumMap<Type, String> m = map.get(who); return m != null && m.remove(t) != null; }
    public synchronized boolean clear(UUID who) { return map.remove(who) != null; }
    public synchronized Catalog.Cosmetic get(UUID who, Type t) { EnumMap<Type, String> m = map.get(who); String id = m == null ? null : m.get(t); return id == null ? null : Catalog.ALL.get(id); }
    public synchronized Map<Type, String> all(UUID who) { EnumMap<Type, String> m = map.get(who); return m == null ? Map.of() : new EnumMap<>(m); }
    public synchronized Set<UUID> players() { return new HashSet<>(map.keySet()); }
    /** Drops anything the player no longer owns (e.g. permission was removed). Returns how many were dropped. */
    public synchronized int prune(UUID who, Predicate<Catalog.Cosmetic> owns) {
        EnumMap<Type, String> m = map.get(who); if (m == null) return 0;
        int n = 0;
        for (Iterator<String> it = m.values().iterator(); it.hasNext();) {
            Catalog.Cosmetic c = Catalog.ALL.get(it.next());
            if (c == null || !owns.test(c)) { it.remove(); n++; }
        }
        if (m.isEmpty()) map.remove(who);
        return n;
    }
}
