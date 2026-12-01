package dev.barrapvp.cosmetics.core;

/**
 * The big in-game cosmetics board (/cosmetics board): a flat picture drawn from the resource pack's barra:poster model.
 * At scale 1 the picture is 1 block wide and 2 blocks tall, centred on the entity; scale multiplies both.
 */
public final class Board {
    private Board() {}

    public static final String MODEL = "barra:poster";
    public static final double DEFAULT_SCALE = 4;
    public static final double MIN_SCALE = 1;
    public static final double MAX_SCALE = 24;

    /** Blank gives the default, a number is clamped to the allowed range, anything else gives null. */
    public static Double parseScale(String s) {
        if (s == null || s.isBlank()) return DEFAULT_SCALE;
        try {
            double v = Double.parseDouble(s.trim());
            if (Double.isNaN(v) || Double.isInfinite(v)) return null;
            return Math.max(MIN_SCALE, Math.min(MAX_SCALE, v));
        } catch (NumberFormatException e) { return null; }
    }

    /** Height of the picture in blocks. */
    public static double height(double scale) { return 2 * scale; }
    /** The entity sits in the middle of the picture, so its feet-level offset is half the height. */
    public static double centreAbove(double scale) { return height(scale) / 2; }

    /** Horizontal unit direction a player with this yaw (degrees, Bukkit convention) is facing: x then z. */
    public static double[] forward(float yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new double[]{-Math.sin(r), Math.cos(r)};
    }

    /** How far in front of the player the board's centre goes: far enough that the whole board is in view. */
    public static double distance(double scale) { return 2.5 + scale * 0.8; }
}
