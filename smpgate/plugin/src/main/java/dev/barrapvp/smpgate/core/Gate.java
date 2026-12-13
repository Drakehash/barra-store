package dev.barrapvp.smpgate.core;

import java.util.*;

/** The rules for leaving the SMP and using /lobby. Pure Java so it can be tested without a server. */
public final class Gate {
    private final Set<String> smpWorlds = new HashSet<>();
    private final long combatMillis;

    /** @param smpWorlds the SMP world and its linked worlds (nether, end, underworld...) */
    public Gate(Collection<String> smpWorlds, long combatMillis) {
        for (String w : smpWorlds) if (w != null && !w.isBlank()) this.smpWorlds.add(w.toLowerCase(Locale.ROOT));
        this.combatMillis = Math.max(0, combatMillis);
    }

    public boolean inSmp(String world) { return world != null && smpWorlds.contains(world.toLowerCase(Locale.ROOT)); }

    /**
     * Should a teleport be stopped? Only teleports that leave the SMP worlds are stopped,
     * unless SmpGate itself is doing it (/lobby) or the player can bypass.
     * Portals and ender pearls inside the SMP never leave it, so they're never stopped.
     */
    public boolean blockLeaving(String fromWorld, String toWorld, boolean byGate, boolean bypass) {
        if (byGate || bypass) return false;
        return inSmp(fromWorld) && !inSmp(toWorld);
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
