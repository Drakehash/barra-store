package dev.barrapvp.cosmetics.core;

public enum Type {
    KILL("kill effect"), TRAIL("trail"), TAG("chat tag"), NAME("name style");
    public final String label;
    Type(String label) { this.label = label; }
    public static Type parse(String s) {
        if (s == null) return null;
        return switch (s.toLowerCase()) {
            case "kill", "effect", "effects" -> KILL;
            case "trail", "trails" -> TRAIL;
            case "tag", "tags" -> TAG;
            case "name", "names" -> NAME;
            default -> null;
        };
    }
}
