package dev.barrapvp.worldisolate.core;

import java.util.*;

/** Which plugins are switched off in which worlds. Pure Java so it can be tested without a server. */
public final class Isolation {
    private final Set<String> worlds = new HashSet<>();
    private final Set<String> plugins = new HashSet<>();

    public Isolation(Collection<String> worlds, Collection<String> plugins) {
        for (String w : worlds) if (w != null && !w.isBlank()) this.worlds.add(w.trim().toLowerCase(Locale.ROOT));
        for (String p : plugins) if (p != null && !p.isBlank()) this.plugins.add(p.trim().toLowerCase(Locale.ROOT));
    }

    /** Is this world one where the listed plugins are switched off? */
    public boolean isolatedWorld(String world) { return world != null && worlds.contains(world.toLowerCase(Locale.ROOT)); }

    /** Is this plugin one of the ones switched off there? (name as shown in /plugins, any case) */
    public boolean targets(String plugin) { return plugin != null && plugins.contains(plugin.toLowerCase(Locale.ROOT)); }

    /** Should an event that happened in this world be hidden from this plugin? */
    public boolean skip(String plugin, String world) { return targets(plugin) && isolatedWorld(world); }

    /** "/SMPEssentials:smpe menu" -> "smpe". */
    public static String label(String typed) {
        if (typed == null) return "";
        String s = typed.trim();
        while (s.startsWith("/")) s = s.substring(1);
        int sp = s.indexOf(' ');
        if (sp >= 0) s = s.substring(0, sp);
        int c = s.lastIndexOf(':');
        if (c >= 0) s = s.substring(c + 1);
        return s.toLowerCase(Locale.ROOT);
    }

    public Set<String> plugins() { return Collections.unmodifiableSet(plugins); }
    public Set<String> worlds() { return Collections.unmodifiableSet(worlds); }
}
