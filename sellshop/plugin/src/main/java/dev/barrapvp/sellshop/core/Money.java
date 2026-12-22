package dev.barrapvp.sellshop.core;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money is whole cents everywhere, so totals never drift. Plain Java: no Minecraft classes in here. */
public final class Money {
    /**
     * The biggest price one item may have ($1,000,000,000.00). With at most 54 stacks of 64 in a chest, nothing can ever
     * overflow a long.
     */
    public static final long MAX_PRICE_CENTS = 100_000_000_000L;

    private Money() {}

    /**
     * A price from the config (a number, or text like "1.50", "$1,200") in cents.
     * Returns -1 when it is not a positive amount, is not a number, rounds to less than one cent or is above {@link #MAX_PRICE_CENTS}.
     */
    public static long parse(Object value) {
        if (value == null) return -1;
        String s = value.toString().trim();
        if (s.startsWith("$")) s = s.substring(1);
        s = s.replace(",", "");
        BigDecimal dollars;
        try {
            dollars = new BigDecimal(s);
        } catch (NumberFormatException e) {
            return -1;
        }
        if (dollars.signum() <= 0) return -1;
        BigDecimal cents = dollars.movePointRight(2).setScale(0, RoundingMode.HALF_UP);
        if (cents.signum() <= 0 || cents.compareTo(BigDecimal.valueOf(MAX_PRICE_CENTS)) > 0) return -1;
        return cents.longValueExact();
    }

    /**
     * cents x multiplier, rounded DOWN to a whole cent (rounding down can never make an item worth more than the things it is made of).
     * A bad multiplier (zero, negative, NaN, infinite) gives 0. The result never goes above {@link #MAX_PRICE_CENTS}.
     */
    public static long scale(long cents, double multiplier) {
        if (cents <= 0 || Double.isNaN(multiplier) || Double.isInfinite(multiplier) || multiplier <= 0) return 0;
        BigDecimal r = BigDecimal.valueOf(cents).multiply(BigDecimal.valueOf(multiplier)).setScale(0, RoundingMode.FLOOR);
        if (r.compareTo(BigDecimal.valueOf(MAX_PRICE_CENTS)) > 0) return MAX_PRICE_CENTS;
        return r.longValueExact();
    }

    /** unit price x amount, exact (throws ArithmeticException on overflow, which the price limits make impossible). */
    public static long times(long unitCents, int amount) {
        return Math.multiplyExact(unitCents, (long) amount);
    }

    /** A balance from an economy plugin (dollars) in whole cents, rounded down. Not a number, negative or huge gives 0 or the cap. */
    public static long cents(double dollars) {
        if (Double.isNaN(dollars) || dollars <= 0) return 0;
        if (Double.isInfinite(dollars) || dollars >= 1e15) return 1_000_000_000_000_000L;
        return (long) Math.floor(dollars * 100.0 + 1e-6);
    }

    /** How many items at unitCents each a balance pays for (rounded down). 0 for a bad price or balance. */
    public static long affordable(long balanceCents, long unitCents) {
        if (balanceCents <= 0 || unitCents <= 0) return 0;
        return balanceCents / unitCents;
    }

    /** What an economy plugin is given (dollars). */
    public static double dollars(long cents) {
        return cents / 100.0;
    }

    /** 123456 -> "$1,234.56". The symbol comes from the config. */
    public static String format(long cents, String symbol) {
        String sym = symbol == null ? "" : symbol;
        boolean negative = cents < 0;
        long abs = negative ? -cents : cents;
        String whole = Long.toString(abs / 100);
        int frac = (int) (abs % 100);
        StringBuilder sb = new StringBuilder();
        if (negative) sb.append('-');
        sb.append(sym);
        for (int i = 0; i < whole.length(); i++) {
            if (i > 0 && (whole.length() - i) % 3 == 0) sb.append(',');
            sb.append(whole.charAt(i));
        }
        sb.append('.');
        if (frac < 10) sb.append('0');
        sb.append(frac);
        return sb.toString();
    }
}
