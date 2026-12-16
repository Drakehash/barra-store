package dev.barrapvp.bounty.core;

import java.util.*;

/** All bounties, with no Bukkit types so it can be tested without a server. */
public final class BountyBook {
    private final Map<UUID, Double> amounts = new HashMap<>();
    private final Map<UUID, String> names = new HashMap<>();

    /** Adds to a player's bounty and returns the new total. */
    public double add(UUID target, String name, double amount) {
        if (amount <= 0) throw new IllegalArgumentException("amount must be positive");
        if (name != null) names.put(target, name);
        return amounts.merge(target, amount, Double::sum);
    }

    /** Removes and returns the whole bounty (0 if none). */
    public double claim(UUID target) {
        Double d = amounts.remove(target);
        return d == null ? 0 : d;
    }

    public double get(UUID target) { return amounts.getOrDefault(target, 0.0); }
    public String name(UUID target) { return names.getOrDefault(target, "?"); }
    public void rename(UUID target, String name) { if (name != null) names.put(target, name); }
    public Map<UUID, Double> all() { return Collections.unmodifiableMap(amounts); }

    /** Highest bounties first; ties go to the name that sorts first. */
    public List<UUID> top(int n) {
        List<UUID> l = new ArrayList<>(amounts.keySet());
        l.sort((a, b) -> {
            int c = Double.compare(amounts.get(b), amounts.get(a));
            return c != 0 ? c : name(a).compareToIgnoreCase(name(b));
        });
        return l.subList(0, Math.min(n, l.size()));
    }

    /** 950 -> "950", 1500 -> "1.5k", 12000 -> "12k", 2500000 -> "2.5m". */
    public static String format(double v) {
        if (v < 1000) return String.valueOf((long) Math.floor(v));
        String[] units = {"k", "m", "b", "t"};
        double x = v;
        int u = -1;
        while (x >= 1000 && u < units.length - 1) { x /= 1000; u++; }
        double r = Math.floor(x * 10) / 10;
        String s = r == Math.floor(r) ? String.valueOf((long) r) : String.valueOf(r);
        return s + units[u];
    }

    /** "1.5k" / "2m" / "250" / "1,000" -> number, or -1 if it isn't one. */
    public static double parse(String s) {
        if (s == null) return -1;
        String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        if (t.isEmpty()) return -1;
        double mul = 1;
        char last = t.charAt(t.length() - 1);
        if (last == 'k') mul = 1e3; else if (last == 'm') mul = 1e6; else if (last == 'b') mul = 1e9;
        if (mul != 1) t = t.substring(0, t.length() - 1);
        try {
            double d = Double.parseDouble(t) * mul;
            return Double.isFinite(d) && d > 0 ? Math.floor(d * 100) / 100 : -1;
        } catch (NumberFormatException e) { return -1; }
    }
}
