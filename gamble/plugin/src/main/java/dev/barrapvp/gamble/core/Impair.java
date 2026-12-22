package dev.barrapvp.gamble.core;

/**
 * How drink and drugs spoil a player's game. The Depths says how much of each substance is in a player (alcohol, cocaine, Glow Spore, Soul Smoke,
 * Chorus Dust, Siren's Kelp: 0 = none, 1 = one fresh dose); this turns that into three numbers between 0 and 1:
 * <ul>
 * <li><b>clumsy</b>: the hands slip, so a click sometimes lands on the next button (hit instead of stand);</li>
 * <li><b>blur</b>: the cards swim, so some cards are read wrongly (a nine looks like a six);</li>
 * <li><b>rush</b>: the head is not there, so there is less time to decide.</li>
 * </ul>
 * Plain Java, no Minecraft. A misread card is always the same wrong card for the same player in the same game (a player cannot refresh to see the
 * truth), and it clears up as the substance wears off.
 */
public final class Impair {
    private Impair() {}

    public static final int ALCOHOL = 0, COCAINE = 1, GLOW_SPORE = 2, SOUL_SMOKE = 3, CHORUS_DUST = 4, SIREN_KELP = 5, KINDS = 6;
    public static final String[] NAMES = {"Alcohol", "Cocaine", "Glow Spore", "Soul Smoke", "Chorus Dust", "Siren's Kelp"};

    // what one fresh dose of each substance does to (clumsy, blur, rush)
    private static final double[][] WEIGHTS = {
        {0.32, 0.22, 0.08},   // alcohol: clumsy hands, a blur
        {0.10, 0.04, 0.30},   // cocaine: racing, no patience
        {0.08, 0.50, 0.10},   // glow spore: the cards breathe
        {0.22, 0.10, 0.34},   // soul smoke: heavy and slow
        {0.14, 0.14, 0.30},   // chorus dust: flickering in and out
        {0.10, 0.28, 0.06},   // siren's kelp: listening to the sea
    };

    /** A level over this does nothing extra (a player cannot be more than very drunk). */
    public static final double LEVEL_CAP = 6.0;
    /** Below this a substance is considered gone. */
    public static final double PRESENT = 0.15;

    public record Profile(double clumsy, double blur, double rush, double[] levels) {
        public static final Profile SOBER = new Profile(0, 0, 0, new double[KINDS]);

        /** clumsy + blur + rush, 0..3: one number for "how far gone". */
        public double score() { return clumsy + blur + rush; }

        public boolean sober() { return clumsy < 0.01 && blur < 0.01 && rush < 0.01; }

        public boolean present(int kind) { return levels[kind] >= PRESENT; }
    }

    private static double clean(double v) { return Double.isNaN(v) || v < 0 ? 0 : Math.min(v, LEVEL_CAP); }

    /** The profile for these levels (any array shorter than KINDS counts the missing ones as none). */
    public static Profile of(double[] levels) {
        double[] l = new double[KINDS];
        if (levels != null) for (int i = 0; i < KINDS && i < levels.length; i++) l[i] = clean(levels[i]) >= PRESENT ? clean(levels[i]) : 0;
        double[] sum = new double[3];
        for (int k = 0; k < KINDS; k++) for (int j = 0; j < 3; j++) sum[j] += WEIGHTS[k][j] * l[k];
        return new Profile(Math.min(1, sum[0]), Math.min(1, sum[1]), Math.min(1, sum[2]), l);
    }

    /** The chance (0..1) a click lands on the wrong button. */
    public static double fumbleChance(Profile p, double maxFumble) { return clamp01(p.clumsy() * clamp01(maxFumble)); }

    /** The chance (0..1) a card is read wrongly. */
    public static double misreadChance(Profile p, double maxMisread) { return clamp01(p.blur() * clamp01(maxMisread)); }

    /** Seconds to decide: the usual time less what the head loses, but never under {@code minSeconds} (or the usual time, if that is shorter). */
    public static int seconds(int base, Profile p, double maxLoss, int minSeconds) {
        double kept = 1 - clamp01(p.rush() * clamp01(maxLoss));
        int s = (int) Math.round(base * kept);
        return Math.max(Math.min(base, Math.max(1, minSeconds)), s);
    }

    private static double clamp01(double v) { return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v)); }

    // ------------------------------------------------------------------ misreading cards

    private static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** A number in [0, 1) that is always the same for the same game, viewer and card. */
    static double unit(long game, long viewer, int cardIndex, int salt) {
        long h = mix(mix(game ^ mix(viewer)) ^ ((long) cardIndex << 8) ^ salt);
        return (h >>> 11) * 0x1.0p-53;
    }

    /**
     * What this viewer sees when the card is really {@code real}. When the card is misread it is another rank (one to three ranks away) and
     * sometimes the other suit of the same colour. {@code chance} is {@link #misreadChance}. Nothing about the card's place in the deck is needed:
     * {@code slot} is any number that tells this card from the others in the game (its index in the deck).
     */
    public static Card perceive(Card real, long game, long viewer, int slot, double chance) {
        if (chance <= 0 || unit(game, viewer, slot, 1) >= chance) return real;
        int step = 1 + (int) (unit(game, viewer, slot, 2) * 3);                 // 1, 2 or 3
        boolean up = unit(game, viewer, slot, 3) < 0.5;
        int r = (real.rank() - 2 + (up ? step : -step) + 13) % 13 + 2;
        Card seen = real.withRank(r);
        if (unit(game, viewer, slot, 4) < 0.5) seen = seen.withSuit(Card.sameColourSuit(real.suit()));
        return seen;
    }

    // ------------------------------------------------------------------ words

    /** "sober", "a little off", "impaired", "very impaired" or "barely upright". */
    public static String label(Profile p) {
        double s = p.score();
        if (s < 0.1) return "sober";
        if (s < 0.5) return "a little off";
        if (s < 1.0) return "impaired";
        if (s < 1.6) return "very impaired";
        return "barely upright";
    }

    /** The names of what is in the blood, "Alcohol, Glow Spore", or "" when nothing is. */
    public static String substances(Profile p) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < KINDS; k++) if (p.present(k)) { if (sb.length() > 0) sb.append(", "); sb.append(NAMES[k]); }
        return sb.toString();
    }
}
