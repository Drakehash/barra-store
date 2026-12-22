package dev.barrapvp.gamble.core;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Reads the amount a player types: 500, 1,500, $2.5k, 1.5m. */
public final class Stake {
    private Stake() {}

    /** The amount in whole cents, or -1 when it is not a positive amount (or is more than a trillion dollars, which no economy holds). */
    public static long parse(String text) {
        if (text == null) return -1;
        String s = text.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "");
        if (s.startsWith("$")) s = s.substring(1);
        if (s.isEmpty()) return -1;
        BigDecimal factor = BigDecimal.ONE;
        char last = s.charAt(s.length() - 1);
        if (last == 'k') factor = BigDecimal.valueOf(1_000L);
        else if (last == 'm') factor = BigDecimal.valueOf(1_000_000L);
        else if (last == 'b') factor = BigDecimal.valueOf(1_000_000_000L);
        if (!factor.equals(BigDecimal.ONE)) s = s.substring(0, s.length() - 1);
        if (s.isEmpty() || !s.matches("[0-9]*\\.?[0-9]*") || s.equals(".")) return -1;
        BigDecimal dollars;
        try { dollars = new BigDecimal(s).multiply(factor); } catch (NumberFormatException e) { return -1; }
        BigDecimal cents = dollars.movePointRight(2);
        if (cents.compareTo(BigDecimal.valueOf(100_000_000_000_000L)) > 0) return -1;
        long whole = cents.setScale(0, RoundingMode.DOWN).longValueExact();
        // an amount with a fraction of a cent is not an amount: 0.001 is refused rather than rounded to nothing
        if (cents.compareTo(BigDecimal.valueOf(whole)) != 0) return -1;
        return whole > 0 ? whole : -1;
    }
}
