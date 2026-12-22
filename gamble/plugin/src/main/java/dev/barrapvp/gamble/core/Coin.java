package dev.barrapvp.gamble.core;

import java.util.random.RandomGenerator;

/** A fair coin. */
public final class Coin {
    private Coin() {}

    /** true is heads. */
    public static boolean heads(RandomGenerator rng) { return rng.nextBoolean(); }
}
