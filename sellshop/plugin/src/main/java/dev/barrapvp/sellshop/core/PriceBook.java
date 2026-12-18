package dev.barrapvp.sellshop.core;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What every sellable thing is worth, per item, in cents. A thing is named by a key: the Minecraft name of a plain item
 * ("OAK_LOG"), or "custom:" and the id of one of the server's own resources ("custom:nacre").
 * The multiplier from the config is applied once, here, rounding down.
 */
public final class PriceBook {
    private final Map<String, Long> unit = new LinkedHashMap<>();
    private final double multiplier;

    /** @param baseCents the prices as written in the config, in cents; @param multiplier the config's price-multiplier (above 0) */
    public PriceBook(Map<String, Long> baseCents, double multiplier) {
        if (Double.isNaN(multiplier) || Double.isInfinite(multiplier) || multiplier <= 0) {
            throw new IllegalArgumentException("price multiplier must be above 0: " + multiplier);
        }
        this.multiplier = multiplier;
        for (Map.Entry<String, Long> e : baseCents.entrySet()) {
            long scaled = Money.scale(e.getValue(), multiplier);
            if (scaled > 0) unit.put(e.getKey(), scaled);
        }
    }

    /** The key of one of the server's own resources. */
    public static String customKey(String id) {
        return "custom:" + id.toLowerCase(Locale.ROOT);
    }

    /** Price of one item in cents; 0 when it can't be sold. */
    public long unitCents(String key) {
        Long v = unit.get(key);
        return v == null ? 0 : v;
    }

    public boolean sellable(String key) {
        return unitCents(key) > 0;
    }

    public int size() {
        return unit.size();
    }

    public double multiplier() {
        return multiplier;
    }

    public Set<String> keys() {
        return Collections.unmodifiableSet(unit.keySet());
    }
}
