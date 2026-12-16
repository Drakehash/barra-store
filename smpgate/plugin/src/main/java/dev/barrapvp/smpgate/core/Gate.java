package dev.barrapvp.smpgate.core;

import java.util.*;

/**
 * The rules for leaving a realm (the SMP, the vanilla world...) and using /lobby.
 * A realm is a main world plus its linked worlds (nether, end...). Pure Java so it can be tested without a server.
 */
public final class Gate {
    /** world name (lower case) -> realm name */
    private final Map<String, String> realmOf = new HashMap<>();
    private final long combatMillis;

    /** One realm called "smp". @param smpWorlds the SMP world and its linked worlds */
    public Gate(Collection<String> smpWorlds, long combatMillis) {
        this(Map.of("smp", smpWorlds), combatMillis);
    }

    /** @param realms realm name -> its worlds. A world listed in two realms belongs to the first one. */
    public Gate(Map<String, ? extends Collection<String>> realms, long combatMillis) {
        for (Map.Entry<String, ? extends Collection<String>> r : new TreeMap<>(realms).entrySet())
            for (String w : r.getValue())
                if (w != null && !w.isBlank()) realmOf.putIfAbsent(w.toLowerCase(Locale.ROOT), r.getKey());
        this.combatMillis = Math.max(0, combatMillis);
    }

    /** The realm a world belongs to, or null (lobby, ffa, duels...). */
    public String realm(String world) { return world == null ? null : realmOf.get(world.toLowerCase(Locale.ROOT)); }

    /** Inside any realm. */
    public boolean inRealm(String world) { return realm(world) != null; }

    /** Inside the "smp" realm. */
    public boolean inSmp(String world) { return "smp".equals(realm(world)); }

    /**
     * Should a teleport be stopped? Teleports that leave a realm (to the lobby, another world or another realm)
     * are stopped, unless SmpGate itself is doing it (/lobby, /smp, /vanilla) or the player can bypass.
     * Portals and pearls inside a realm never leave it, so they're never stopped.
     */
    public boolean blockLeaving(String fromWorld, String toWorld, boolean byGate, boolean bypass) {
        if (byGate || bypass) return false;
        String from = realm(fromWorld);
        return from != null && !from.equals(realm(toWorld));
    }

    /** Milliseconds left before /lobby can be used, 0 if it can be used now. */
    public long combatLeft(long lastPvpHit, long now) {
        if (lastPvpHit <= 0) return 0;
        long left = lastPvpHit + combatMillis - now;
        return Math.max(0, left);
    }

    /** Whole seconds to show the player, rounded up so "0s" never shows while still blocked. */
    public static long secondsUp(long millis) { return (millis + 999) / 1000; }
}
