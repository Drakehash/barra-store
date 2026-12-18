package dev.barrapvp.sellshop.core;

/** Fills the placeholders of a message from the config. */
public final class Text {
    private Text() {}

    /** fill("Sold <items> for <total>", "items", "5", "total", "$3") replaces each <name> with its value. A missing pair is left alone. */
    public static String fill(String template, String... keyValues) {
        String s = template == null ? "" : template;
        for (int i = 0; i + 1 < keyValues.length; i += 2) s = s.replace("<" + keyValues[i] + ">", keyValues[i + 1]);
        return s;
    }
}
