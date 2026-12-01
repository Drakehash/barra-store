package dev.barrapvp.cosmetics.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns a chat tag and a name style into coloured text pieces. Pure Java so it can be tested without a server;
 * the plugin converts the pieces to Adventure components (chat, tab list) or legacy colour codes (PlaceholderAPI).
 */
public final class NameFormat {
    private NameFormat() {}

    /** One run of text in one colour. rgb is 0xRRGGBB, or NONE for "no colour set" (inherits whatever the line uses). */
    public record Segment(String text, int rgb) {
        public static final int NONE = -1;
        public boolean coloured() { return rgb != NONE; }
    }

    /** The tag, e.g. "[Legend] " in its colour (note the trailing space). Empty when there is no tag. */
    public static List<Segment> tag(Catalog.Cosmetic tag) {
        if (tag == null || tag.type() != Type.TAG || tag.tagText() == null) return List.of();
        int colour = tag.colors() != null && tag.colors().length > 0 ? tag.colors()[0] : Segment.NONE;
        return List.of(new Segment(tag.tagText() + " ", colour));
    }

    /** The player's name one letter at a time along the gradient. Empty when there is no name style. */
    public static List<Segment> styledName(String playerName, Catalog.Cosmetic style) {
        if (style == null || style.type() != Type.NAME || playerName == null || playerName.isEmpty()) return List.of();
        int[] letters = playerName.codePoints().toArray();
        int[] cols = Gradient.colors(letters.length, style.colors());
        List<Segment> out = new ArrayList<>(letters.length);
        for (int i = 0; i < letters.length; i++) out.add(new Segment(new String(Character.toChars(letters[i])), cols[i]));
        return out;
    }

    /** Tag followed by the name (styled if there is a style, plain otherwise). */
    public static List<Segment> full(String playerName, Catalog.Cosmetic tag, Catalog.Cosmetic style) {
        List<Segment> out = new ArrayList<>(tag(tag));
        List<Segment> name = styledName(playerName, style);
        if (name.isEmpty()) out.add(new Segment(playerName == null ? "" : playerName, Segment.NONE));
        else out.addAll(name);
        return out;
    }

    public static String plain(List<Segment> segments) {
        StringBuilder sb = new StringBuilder();
        for (Segment s : segments) sb.append(s.text());
        return sb.toString();
    }

    /**
     * Legacy colour-code text with hex colours (section sign, "x" then each hex digit), which Paper, TAB and most
     * chat plugins understand. Ends with a reset so nothing after it picks up the last colour.
     */
    public static String legacy(List<Segment> segments) {
        StringBuilder sb = new StringBuilder();
        boolean open = false;
        for (Segment s : segments) {
            if (s.coloured()) { sb.append(hex(s.rgb())); open = true; }
            else if (open) { sb.append("§r"); open = false; }
            sb.append(s.text());
        }
        if (open) sb.append("§r");
        return sb.toString();
    }

    static String hex(int rgb) {
        StringBuilder sb = new StringBuilder("§x");
        String h = String.format("%06x", rgb & 0xFFFFFF);
        for (char c : h.toCharArray()) sb.append('§').append(c);
        return sb.toString();
    }
}
