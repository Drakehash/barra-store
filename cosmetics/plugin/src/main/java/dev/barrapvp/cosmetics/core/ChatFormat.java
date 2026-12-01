package dev.barrapvp.cosmetics.core;

import java.util.ArrayList;
import java.util.List;

/** Parses the chat.format setting, e.g. "&lt;{name}&gt; {message}", into pieces the plugin can turn into a chat line. */
public final class ChatFormat {
    private ChatFormat() {}

    public static final String DEFAULT = "<{name}> {message}";

    public enum Kind { TEXT, NAME, MESSAGE }
    public record Token(Kind kind, String text) {}

    /** A format is only usable if it shows the message; otherwise chat would swallow what players type. */
    public static boolean isValid(String format) {
        return format != null && format.toLowerCase().contains("{message}");
    }

    /** Never returns an empty list: a missing or unusable format becomes the default. */
    public static List<Token> parse(String format) {
        String f = isValid(format) ? format : DEFAULT;
        List<Token> out = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        int i = 0;
        while (i < f.length()) {
            if (f.regionMatches(true, i, "{name}", 0, 6)) { flush(out, text); out.add(new Token(Kind.NAME, null)); i += 6; }
            else if (f.regionMatches(true, i, "{message}", 0, 9)) { flush(out, text); out.add(new Token(Kind.MESSAGE, null)); i += 9; }
            else text.append(f.charAt(i++));
        }
        flush(out, text);
        return out;
    }

    private static void flush(List<Token> out, StringBuilder text) {
        if (text.length() > 0) { out.add(new Token(Kind.TEXT, text.toString())); text.setLength(0); }
    }
}
