package dev.barrapvp.cmdlock.core;

import java.util.*;

/**
 * Which commands a player may run. Pure Java so it can be tested without a server.
 * Non-ops may only run allowed commands; always-blocked commands are blocked for everyone, ops included.
 */
public final class Lock {
    private final Set<String> allowed = new HashSet<>();
    private final Set<String> alwaysBlocked = new HashSet<>();
    /** Always-blocked entries with a plugin prefix ("essentials:sell"): block only that plugin's version. */
    private final Set<String> alwaysBlockedPrefixed = new HashSet<>();
    private final Set<String> vanillaAllowed = new HashSet<>();

    public Lock(Collection<String> allowed, Collection<String> alwaysBlocked) {
        this(allowed, alwaysBlocked, List.of());
    }

    /** @param vanillaAllowed the only commands non-ops may run in a vanilla world (e.g. lobby) */
    public Lock(Collection<String> allowed, Collection<String> alwaysBlocked, Collection<String> vanillaAllowed) {
        for (String c : allowed) { String n = clean(c); if (!n.isEmpty()) this.allowed.add(n); }
        for (String c : alwaysBlocked) {
            String full = full(c);
            if (full.contains(":")) { if (!full.endsWith(":")) this.alwaysBlockedPrefixed.add(full); }
            else { String n = clean(c); if (!n.isEmpty()) this.alwaysBlocked.add(n); }
        }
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

    /** "/Essentials:Sell hand" -> "essentials:sell" (keeps the plugin prefix if there is one). */
    public static String full(String typed) {
        if (typed == null) return "";
        String s = typed.trim();
        while (s.startsWith("/")) s = s.substring(1);
        int sp = s.indexOf(' ');
        if (sp >= 0) s = s.substring(0, sp);
        return s.toLowerCase(Locale.ROOT);
    }

    /**
     * Which plugin a typed command goes to. "/essentials:sell" -> "essentials". A bare "/sell" goes to whichever plugin owns
     * /sell on the server, passed in as {@code owner} (lower case, may be null if unknown).
     */
    private static String plugin(String typed, String owner) {
        String f = full(typed);
        int c = f.lastIndexOf(':');
        return c >= 0 ? f.substring(0, c) : owner;
    }

    /** A command name as typed in /cmdlock add: no slash, no spaces, no plugin prefix. */
    public static String clean(String raw) { return raw == null ? "" : label(raw); }

    /** @param free true for ops / players with the bypass permission */
    public boolean canRun(String typed, boolean free) { return canRun(typed, free, false); }

    /** @param vanilla the player is in a vanilla world: non-ops may only run vanilla-allowed commands there */
    public boolean canRun(String typed, boolean free, boolean vanilla) { return canRun(typed, free, vanilla, null); }

    /**
     * @param owner the plugin that owns the bare command on this server (lower case, e.g. "sellshop"), or null if unknown.
     *              Lets "essentials:sell" in always-blocked stop EssentialsX's /sell without stopping another plugin's /sell.
     */
    public boolean canRun(String typed, boolean free, boolean vanilla, String owner) {
        String l = label(typed);
        if (l.isEmpty()) return true;
        if (alwaysBlocked.contains(l)) return false;
        String p = plugin(typed, owner);
        if (p != null && alwaysBlockedPrefixed.contains(p.toLowerCase(Locale.ROOT) + ":" + l)) return false;
        if (free) return true;
        return vanilla ? vanillaAllowed.contains(l) : allowed.contains(l);
    }
}
