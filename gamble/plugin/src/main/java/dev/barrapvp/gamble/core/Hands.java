package dev.barrapvp.gamble.core;

import java.util.List;

/**
 * Poker hands. A hand's strength is one long: the category in the high bits, then the ranks that break a tie, so two hands compare with
 * a plain {@code Long.compare}. Works for 5 cards, or the best five of 6 or 7.
 */
public final class Hands {
    private Hands() {}

    public static final int HIGH_CARD = 0, PAIR = 1, TWO_PAIR = 2, TRIPS = 3, STRAIGHT = 4, FLUSH = 5, FULL_HOUSE = 6, QUADS = 7, STRAIGHT_FLUSH = 8;

    /** The category (0 high card ... 8 straight flush) of a strength. */
    public static int category(long strength) { return (int) (strength >> 20); }

    private static long pack(int category, int... ranks) {
        long v = category;
        for (int i = 0; i < 5; i++) v = (v << 4) | (i < ranks.length ? ranks[i] : 0);
        return v;
    }

    /** The strength of exactly five cards. */
    public static long strength5(Card a, Card b, Card c, Card d, Card e) {
        int[] ranks = {a.rank(), b.rank(), c.rank(), d.rank(), e.rank()};
        int[] suits = {a.suit(), b.suit(), c.suit(), d.suit(), e.suit()};
        boolean flush = suits[0] == suits[1] && suits[1] == suits[2] && suits[2] == suits[3] && suits[3] == suits[4];
        // count each rank
        int[] count = new int[15];
        for (int r : ranks) count[r]++;
        // ranks grouped by how many there are, highest first
        int[] quad = new int[1], trip = new int[1];
        int[] pairs = new int[2];
        int nq = 0, nt = 0, np = 0;
        int[] singles = new int[5];
        int ns = 0;
        for (int r = 14; r >= 2; r--) {
            switch (count[r]) {
                case 4 -> { quad[nq++] = r; }
                case 3 -> { trip[nt++] = r; }
                case 2 -> { pairs[np++] = r; }
                case 1 -> { singles[ns++] = r; }
                default -> { }
            }
        }
        int straightTop = 0;
        if (nq == 0 && nt == 0 && np == 0) {
            // five different ranks: a straight when they are consecutive, or ace-low (A 2 3 4 5)
            if (singles[0] - singles[4] == 4) straightTop = singles[0];
            else if (singles[0] == 14 && singles[1] == 5 && singles[2] == 4 && singles[3] == 3 && singles[4] == 2) straightTop = 5;
        }
        if (straightTop > 0 && flush) return pack(STRAIGHT_FLUSH, straightTop);
        if (nq == 1) return pack(QUADS, quad[0], singles[0]);
        if (nt == 1 && np == 1) return pack(FULL_HOUSE, trip[0], pairs[0]);
        if (flush) return pack(FLUSH, singles[0], singles[1], singles[2], singles[3], singles[4]);
        if (straightTop > 0) return pack(STRAIGHT, straightTop);
        if (nt == 1) return pack(TRIPS, trip[0], singles[0], singles[1]);
        if (np == 2) return pack(TWO_PAIR, pairs[0], pairs[1], singles[0]);
        if (np == 1) return pack(PAIR, pairs[0], singles[0], singles[1], singles[2]);
        return pack(HIGH_CARD, singles[0], singles[1], singles[2], singles[3], singles[4]);
    }

    /** The strength of the best five cards among these 5 to 7 cards. */
    public static long best(List<Card> cards) {
        int n = cards.size();
        if (n < 5 || n > 7) throw new IllegalArgumentException("need 5 to 7 cards, got " + n);
        long best = -1;
        for (int i = 0; i < n; i++)
            for (int j = i + 1; j < n; j++)
                for (int k = j + 1; k < n; k++)
                    for (int l = k + 1; l < n; l++)
                        for (int m = l + 1; m < n; m++) {
                            long s = strength5(cards.get(i), cards.get(j), cards.get(k), cards.get(l), cards.get(m));
                            if (s > best) best = s;
                        }
        return best;
    }

    private static int rankAt(long strength, int slot) { return (int) ((strength >> (4 * (4 - slot))) & 0xF); }

    /** "Pair of Kings", "Flush, Ace high", "Full House, Kings over Fours" ... for a strength. */
    public static String describe(long strength) {
        int cat = category(strength);
        int r0 = rankAt(strength, 0), r1 = rankAt(strength, 1);
        return switch (cat) {
            case HIGH_CARD -> "High Card, " + Card.rankName(r0);
            case PAIR -> "Pair of " + Card.rankPlural(r0);
            case TWO_PAIR -> "Two Pair, " + Card.rankPlural(r0) + " and " + Card.rankPlural(r1);
            case TRIPS -> "Three of a Kind, " + Card.rankPlural(r0);
            case STRAIGHT -> "Straight, " + Card.rankName(r0) + " high";
            case FLUSH -> "Flush, " + Card.rankName(r0) + " high";
            case FULL_HOUSE -> "Full House, " + Card.rankPlural(r0) + " over " + Card.rankPlural(r1);
            case QUADS -> "Four of a Kind, " + Card.rankPlural(r0);
            default -> r0 == 14 ? "Royal Flush" : "Straight Flush, " + Card.rankName(r0) + " high";
        };
    }

    /** A short name of the category only ("Flush"), for a label that has little room. */
    public static String categoryName(int category) {
        return switch (category) {
            case HIGH_CARD -> "High Card";
            case PAIR -> "Pair";
            case TWO_PAIR -> "Two Pair";
            case TRIPS -> "Three of a Kind";
            case STRAIGHT -> "Straight";
            case FLUSH -> "Flush";
            case FULL_HOUSE -> "Full House";
            case QUADS -> "Four of a Kind";
            default -> "Straight Flush";
        };
    }
}
