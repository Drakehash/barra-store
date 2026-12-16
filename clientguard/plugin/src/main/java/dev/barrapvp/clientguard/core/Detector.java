package dev.barrapvp.clientguard.core;

import java.util.*;

/** Matches a client's brand and mod channels against blocked names. Pure Java so it can be tested without a server. */
public final class Detector {
    private final List<String> brands = new ArrayList<>();
    private final List<String> channels = new ArrayList<>();

    public Detector(Collection<String> blockedBrands, Collection<String> blockedChannels) {
        for (String b : blockedBrands) if (b != null && !b.isBlank()) brands.add(norm(b));
        for (String c : blockedChannels) if (c != null && !c.isBlank()) channels.add(norm(c));
    }

    private static String norm(String s) { return s.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", ""); }

    /** The blocked name the brand matches ("Meteor-Client" matches "meteor"), or null. */
    public String badBrand(String brand) { return match(brand, brands); }

    /** The blocked name a registered plugin channel matches ("wurst:main" matches "wurst"), or null. */
    public String badChannel(String channel) { return match(channel, channels); }

    private static String match(String value, List<String> list) {
        if (value == null || value.isBlank()) return null;
        String v = norm(value);
        for (String b : list) if (v.contains(b)) return b;
        return null;
    }
}
