package dev.barrapvp.oplock.core;

import java.util.*;
import java.util.function.Predicate;

/** Plain rules with no Bukkit or LuckPerms types, so they can be tested without a server. */
public final class Guard {
    private Guard() {}

    public static boolean isSmp(String world, Collection<String> smpWorlds) {
        if (world == null) return false;
        for (String w : smpWorlds) if (w.equalsIgnoreCase(world)) return true;
        return false;
    }

    /** Every permission the player has as true that the default group does not have as true. */
    public static Set<String> toRevoke(Map<String, Boolean> userPerms, Predicate<String> defaultHas) {
        Set<String> out = new TreeSet<>();
        for (Map.Entry<String, Boolean> e : userPerms.entrySet())
            if (Boolean.TRUE.equals(e.getValue()) && !defaultHas.test(e.getKey())) out.add(e.getKey());
        return out;
    }

    /** "/Essentials:GameMode c" -> "gamemode". */
    public static String label(String cmdline) {
        String s = cmdline == null ? "" : cmdline.trim();
        if (s.startsWith("/")) s = s.substring(1);
        int sp = s.indexOf(' ');
        if (sp >= 0) s = s.substring(0, sp);
        int c = s.lastIndexOf(':');
        if (c >= 0) s = s.substring(c + 1);
        return s.toLowerCase(Locale.ROOT);
    }

    /**
     * Would this command (typed by staff outside the SMP) reach a player inside the SMP?
     * Blocks any argument that is an SMP player's name, or a selector (@a, @p...) while anyone is in the SMP.
     */
    public static boolean reachesSmp(String cmdline, Set<String> smpNamesLower, Collection<String> allowed) {
        if (smpNamesLower.isEmpty()) return false;
        String lab = label(cmdline);
        if (lab.isEmpty()) return false;
        for (String a : allowed) if (label(a).equals(lab)) return false;
        String[] parts = cmdline.trim().split("\\s+");
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i];
            if (p.startsWith("@")) return true;
            if (smpNamesLower.contains(p.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
