package dev.barrapvp.sellshop.core;

/**
 * The bulk price: the more of one item is sold at once (or lately), the less each further one pays. Plain Java, whole cents and
 * whole basis points (1/100 of a percent), so a total never depends on floating point.
 *
 * <p>The first {@code freeAmount} items of a kind pay the full price. After that every further item pays a little less than the one
 * before: each {@code stepSize} items lower the price by {@code dropBp} basis points of the normal price, down to {@code minBp}.
 * Every item is rounded down to a whole cent on its own, so a price can never go above the normal one.
 */
public final class Curve {
    /** 100% in basis points. */
    public static final int FULL = 10_000;

    private final boolean enabled;
    private final int freeAmount, stepSize, dropBp, minBp;

    /**
     * @param freeAmount items of one kind sold at full price (0 or more)
     * @param stepSize   how many further items lower the price by dropBp (1 or more)
     * @param dropBp     basis points of the normal price lost per step (0..10000)
     * @param minBp      the price never goes below this share of the normal one (0..10000)
     */
    public Curve(boolean enabled, int freeAmount, int stepSize, int dropBp, int minBp) {
        this.enabled = enabled;
        this.freeAmount = Math.max(0, freeAmount);
        this.stepSize = Math.max(1, stepSize);
        this.dropBp = Math.max(0, Math.min(FULL, dropBp));
        this.minBp = Math.max(0, Math.min(FULL, minBp));
    }

    /** A curve that never lowers anything. */
    public static Curve off() {
        return new Curve(false, 0, 1, 0, FULL);
    }

    public boolean enabled() { return enabled; }
    public int freeAmount() { return freeAmount; }
    public int stepSize() { return stepSize; }
    public int dropBp() { return dropBp; }
    public int minBp() { return minBp; }

    /** The share of the normal price (in basis points) that the item with this number pays; number 0 is the first one sold. */
    public int factorBp(long number) {
        if (!enabled || number < freeAmount) return FULL;
        long over = Math.min(number, 1_000_000_000_000L) - freeAmount + 1; // far beyond any real amount: the cap keeps the product below a long's limit
        long drop = (long) dropBp * over / stepSize;
        long factor = FULL - drop;
        return (int) Math.max(minBp, Math.min(FULL, factor));
    }

    /** What one item with this number pays, in cents. */
    public long unitCents(long unitCents, long number) {
        if (unitCents <= 0) return 0;
        int f = factorBp(number);
        if (f >= FULL) return unitCents;
        long cut = java.math.BigInteger.valueOf(unitCents).multiply(java.math.BigInteger.valueOf(f)).divide(java.math.BigInteger.valueOf(FULL)).longValueExact();
        return Math.max(1, cut); // an item with a price never pays nothing: at least one cent, and never more than the normal price
    }

    /**
     * What {@code amount} items are worth when {@code alreadySold} items of the same kind were sold lately (a fraction counts
     * down: 10.9 means ten). The items are numbered from there on.
     */
    public long value(long unitCents, double alreadySold, int amount) {
        if (unitCents <= 0 || amount <= 0) return 0;
        if (!enabled) return Money.times(unitCents, amount);
        long start = alreadySold > 0 && !Double.isNaN(alreadySold) ? (long) Math.floor(Math.min(alreadySold, 1e12)) : 0;
        long sum = 0;
        for (int i = 0; i < amount; i++) sum = Math.addExact(sum, unitCents(unitCents, start + i));
        return sum;
    }
}
