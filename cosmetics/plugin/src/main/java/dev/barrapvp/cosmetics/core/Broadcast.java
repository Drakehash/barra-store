package dev.barrapvp.cosmetics.core;

import java.util.List;

/** Settings logic for the repeating "visit the shop" chat message. Pure Java so it can be tested without a server. */
public final class Broadcast {
    private Broadcast() {}

    public static final int DEFAULT_MINUTES = 10;
    /** ASCII only on purpose: some panel file editors mangle other characters in config files. */
    public static final List<String> DEFAULT_LINES = List.of(
        "",
        "&6&lBarraPVP Cosmetics",
        "&7Weapon and armour skins, kill effects, trails, chat tags and name styles.");
    public static final String DEFAULT_LINK_TEXT = "&e&n[ Click here to open the shop ]";
    public static final String DEFAULT_HOVER = "&7Opens the BarraPVP shop in your browser";

    /** Blank gives null (not set). Anything without a scheme gets https:// in front, so pasting "shop.example.com" works. */
    public static String normaliseUrl(String s) {
        if (s == null) return null;
        String t = s.trim();
        if (t.isEmpty()) return null;
        return t.contains("://") ? t : "https://" + t;
    }

    /** Only http(s) links are allowed to be clickable, and no spaces. */
    public static boolean isValidUrl(String u) {
        if (u == null || u.length() > 256 || u.chars().anyMatch(Character::isWhitespace)) return false;
        String l = u.toLowerCase();
        String rest = l.startsWith("https://") ? l.substring(8) : l.startsWith("http://") ? l.substring(7) : null;
        return rest != null && rest.length() > 2 && rest.contains(".") && !rest.startsWith(".") && !rest.startsWith("/");
    }

    /** Minutes to server ticks, kept between 1 minute and 24 hours. */
    public static long intervalTicks(int minutes) {
        return Math.max(1, Math.min(1440, minutes)) * 60L * 20L;
    }
}
