package dev.barrapvp.sellshop.core;

import java.util.HashMap;
import java.util.Map;

/**
 * What one player has sold lately, per kind of item, so that selling in small bits does not dodge the bulk price. Every kind
 * "recovers" a fixed number of items per minute. Plain Java: the time is always passed in.
 */
public final class Pressure {
    /** One kind: how many were sold as of a moment. */
    public record Entry(double amount, long atMillis) {}

    private final Map<String, Entry> entries = new HashMap<>();

    /** Items of this kind sold lately, after recovering {@code perMinute} items per minute since the last sale. Never below 0. */
    public double current(String key, long nowMillis, double perMinute) {
        Entry e = entries.get(key);
        if (e == null) return 0;
        return decayed(e, nowMillis, perMinute);
    }

    private static double decayed(Entry e, long nowMillis, double perMinute) {
        long elapsed = Math.max(0, nowMillis - e.atMillis);
        double rate = Double.isNaN(perMinute) || perMinute < 0 ? 0 : perMinute;
        return Math.max(0, e.amount - rate * elapsed / 60_000.0);
    }

    /** Records that {@code amount} more items of this kind were sold at this moment. */
    public void add(String key, int amount, long nowMillis, double perMinute) {
        if (amount <= 0) return;
        double now = current(key, nowMillis, perMinute) + amount;
        entries.put(key, new Entry(Math.min(now, 1e12), nowMillis));
    }

    /** Forgets every kind that has fully recovered. @return true when anything was forgotten */
    public boolean prune(long nowMillis, double perMinute) {
        return entries.entrySet().removeIf(e -> decayed(e.getValue(), nowMillis, perMinute) <= 0.0001);
    }

    public boolean isEmpty() { return entries.isEmpty(); }

    /** For saving. */
    public Map<String, Entry> entries() { return java.util.Collections.unmodifiableMap(entries); }

    /** For loading: ignores nonsense (no key, negative or not-a-number amounts). */
    public void put(String key, double amount, long atMillis) {
        if (key == null || key.isEmpty() || Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) return;
        entries.put(key, new Entry(Math.min(amount, 1e12), atMillis));
    }
}
