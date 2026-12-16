package dev.barrapvp.cmdlock.core;

import java.util.*;

/**
 * Which commands a player may run. Pure Java so it can be tested without a server.
 * Non-ops may only run allowed commands; always-blocked commands are blocked for everyone, ops included.
 */
public final class Lock {
    private final Set<String> allowed = new HashSet<>();
    private final Set<String> alwaysBlocked = new HashSet<>();
    private final Set<String> vanillaAllowed = new HashSet<>();

    public Lock(Collection<String> allowed, Collection<String> alwaysBlocked) {
        this(allowed, alwaysBlocked, List.of());
    }

    /** @param vanillaAllowed the only commands non-ops may run in a vanilla world (e.g. lobby) */
    public Lock(Collection<String> allowed, Collection<String> alwaysBlocked, Collection<String> vanillaAllowed) {
        for (String c : allowed) { String n = clean(c); if (!n.isEmpty()) this.allowed.add(n); }
        for (String c : alwaysBlocked) { String n = clean(c); if (!n.isEmpty()) this.alwaysBlocked.add(n); }
        for (String c : vanillaAllowed) { String n = clean(c); if (!n.isEmpty()) this.vanillaAllowed.add(n); }
    }

    /** "/Essentials:MSG Bob hi" -> "msg". */
    public static String label(String typed) {
        if (typed == null) return "";
        String s = typed.trim();
        while (s.startsWith("/")) s = s.substring(1);
        int sp = s.indexOf(' ');
        if (sp >= 0) s = s.substring(0, sp);
        int colon = s.lastIndexOf(':');
        if (colon >= 0) s = s.substring(colon + 1);
        return s.toLowerCase(Locale.ROOT);
    }

    /** A command name as typed in /cmdlock add: no slash, no spaces, no plugin prefix. */
    public static String clean(String raw) { return raw == null ? "" : label(raw); }

    /** @param free true for ops / players with the bypass permission */
    public boolean canRun(String typed, boolean free) { return canRun(typed, free, false); }

    /** @param vanilla the player is in a vanilla world: non-ops may only run vanilla-allowed commands there */
    public boolean canRun(String typed, boolean free, boolean vanilla) {
        String l = label(typed);
        if (l.isEmpty()) return true;
        if (alwaysBlocked.contains(l)) return false;
        if (free) return true;
        return vanilla ? vanillaAllowed.contains(l) : allowed.contains(l);
    }
}
