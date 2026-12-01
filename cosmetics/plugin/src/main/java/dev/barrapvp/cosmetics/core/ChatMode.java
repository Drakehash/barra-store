package dev.barrapvp.cosmetics.core;

import java.util.Locale;

/** How BarraCosmetics shows tags and name styles in chat (config key chat.mode). */
public enum ChatMode {
    /** The plugin writes the whole chat line itself: &lt;[Tag] Name&gt; message. Works with any setup. */
    REPLACE,
    /** Keep whatever layout another chat plugin produces and only swap in the decorated name. */
    WRAP,
    /** Leave chat alone. */
    OFF;

    /** Blank or missing gives REPLACE; something unrecognised gives null so the caller can warn. */
    public static ChatMode parse(String s) {
        if (s == null || s.isBlank()) return REPLACE;
        return switch (s.trim().toLowerCase(Locale.ROOT)) {
            case "replace" -> REPLACE;
            case "wrap" -> WRAP;
            case "off", "false", "none", "disabled" -> OFF;
            default -> null;
        };
    }
}
