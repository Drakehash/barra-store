package dev.barrapvp.origintweaks.core;

import java.util.*;

/** Damage multipliers per origin. Pure Java so it can be tested without a server. */
public final class Multipliers {
    private final Map<String, Double> byOrigin = new HashMap<>();

    public Multipliers(Map<String, ?> config) {
        for (Map.Entry<String, ?> e : config.entrySet()) {
            double v;
            try { v = Double.parseDouble(String.valueOf(e.getValue())); } catch (NumberFormatException ex) { continue; }
            if (v >= 0 && Double.isFinite(v)) byOrigin.put(key(e.getKey()), v);
        }
    }

    private static String key(String s) { return s == null ? "" : s.trim().toLowerCase(Locale.ROOT).replace(' ', '_'); }

    /** Multiplier for a player with these origins (names or display names); the biggest one wins, 1.0 if none listed. */
    public double forOrigins(Collection<String> origins) {
        double m = 1.0;
        boolean found = false;
        for (String o : origins) {
            Double v = byOrigin.get(key(o));
            if (v != null) { m = found ? Math.max(m, v) : v; found = true; }
        }
        return m;
    }
}
