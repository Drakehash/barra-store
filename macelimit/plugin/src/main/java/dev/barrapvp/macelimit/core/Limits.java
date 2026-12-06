package dev.barrapvp.macelimit.core;

import java.util.*;

/** Which enchantments a mace may get. Pure Java so it can be tested without a server. */
public final class Limits {
    public static final List<String> DEFAULT_ALLOWED = List.of("minecraft:wind_burst", "minecraft:mending", "minecraft:unbreaking");
    public static final String WIND_BURST = "minecraft:wind_burst";

    private final Set<String> allowed = new HashSet<>();

    public Limits(Collection<String> allowedOnMace) {
        for (String s : allowedOnMace) if (s != null && !s.isBlank()) allowed.add(key(s));
    }

    public static String key(String k) {
        String s = k.trim().toLowerCase(Locale.ROOT);
        return s.contains(":") ? s : "minecraft:" + s;
    }

    public boolean allowedOnMace(String enchant) { return allowed.contains(key(enchant)); }

    /**
     * Enchantments an anvil/table result would newly put on an item that aren't allowed.
     * Enchantments the item already had at that level or higher are fine, so plugin weapons
     * (e.g. a Density 7 mace) can still be repaired or get Mending added.
     */
    public List<String> newlyAddedNotAllowed(boolean isMace, Map<String, Integer> result, Map<String, Integer> before) {
        List<String> bad = new ArrayList<>();
        Map<String, Integer> had = new HashMap<>();
        for (Map.Entry<String, Integer> e : before.entrySet()) had.put(key(e.getKey()), e.getValue());
        for (Map.Entry<String, Integer> e : result.entrySet()) {
            String k = key(e.getKey());
            int lvl = e.getValue() == null ? 0 : e.getValue();
            boolean ok = isMace ? allowed.contains(k) : !k.equals(WIND_BURST);
            if (!ok && had.getOrDefault(k, 0) < lvl) bad.add(k);
        }
        Collections.sort(bad);
        return bad;
    }

    /** Remove disallowed enchantments from an enchanting-table roll for a mace. */
    public Map<String, Integer> filterTableRoll(Map<String, Integer> roll) {
        Map<String, Integer> o = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : roll.entrySet()) if (allowed.contains(key(e.getKey()))) o.put(key(e.getKey()), e.getValue());
        return o;
    }
}
