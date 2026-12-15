package dev.barrapvp.gearsets.core;

import java.util.*;

/** Gear set names, where they can be loaded, and the load cooldown. Pure Java so it can be tested without a server. */
public final class Rules {
    private final Set<String> worlds = new HashSet<>();
    private final long cooldownMillis;

    public Rules(Collection<String> loadWorlds, long cooldownMillis) {
        for (String w : loadWorlds) if (w != null && !w.isBlank()) worlds.add(w.toLowerCase(Locale.ROOT));
        this.cooldownMillis = Math.max(0, cooldownMillis);
    }

    /** Names are stored lower case: letters, numbers, _ and -, up to 32 long. */
    public static String cleanName(String raw) {
        if (raw == null) return null;
        String n = raw.trim().toLowerCase(Locale.ROOT);
        return n.matches("[a-z0-9_-]{1,32}") ? n : null;
    }

    /** Words that are commands, so they can't be gear set names. */
    public static boolean reserved(String name) {
        return Set.of("save", "delete", "list", "reload", "help").contains(name);
    }

    public boolean canLoadIn(String world) { return world != null && worlds.contains(world.toLowerCase(Locale.ROOT)); }

    /** Milliseconds left before this player can load another gear set. */
    public long cooldownLeft(long lastLoad, long now) {
        if (lastLoad <= 0) return 0;
        return Math.max(0, lastLoad + cooldownMillis - now);
    }

    public static long secondsUp(long millis) { return (millis + 999) / 1000; }
}
