package dev.barrapvp.gamble.core;

/**
 * One playing card. Rank 2..14 (11 jack, 12 queen, 13 king, 14 ace), suit 0..3 (clubs, diamonds, hearts, spades).
 * A card is a value: two cards with the same rank and suit are equal.
 */
public record Card(int rank, int suit) implements Comparable<Card> {
    public static final int CLUBS = 0, DIAMONDS = 1, HEARTS = 2, SPADES = 3;
    private static final String RANKS = "23456789TJQKA";
    private static final String[] SUIT_NAMES = {"Clubs", "Diamonds", "Hearts", "Spades"};
    private static final String[] SUIT_SYMBOLS = {"\u2663", "\u2666", "\u2665", "\u2660"};
    private static final String[] RANK_NAMES = {"Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Jack", "Queen", "King", "Ace"};
    private static final String[] RANK_PLURALS = {"Twos", "Threes", "Fours", "Fives", "Sixes", "Sevens", "Eights", "Nines", "Tens", "Jacks", "Queens", "Kings", "Aces"};

    public Card {
        if (rank < 2 || rank > 14) throw new IllegalArgumentException("rank " + rank);
        if (suit < 0 || suit > 3) throw new IllegalArgumentException("suit " + suit);
    }

    /** All 52 cards have a number 0..51 (suit * 13 + rank - 2). */
    public int index() { return suit * 13 + rank - 2; }

    public static Card ofIndex(int index) {
        if (index < 0 || index > 51) throw new IllegalArgumentException("index " + index);
        return new Card(index % 13 + 2, index / 13);
    }

    /** "As", "Td", "7h": the rank letter then the suit letter, the way poker players write them. */
    public String code() { return "" + RANKS.charAt(rank - 2) + "cdhs".charAt(suit); }

    public static Card parse(String code) {
        if (code == null || code.length() != 2) throw new IllegalArgumentException("card " + code);
        int r = RANKS.indexOf(Character.toUpperCase(code.charAt(0)));
        int s = "cdhs".indexOf(Character.toLowerCase(code.charAt(1)));
        if (r < 0 || s < 0) throw new IllegalArgumentException("card " + code);
        return new Card(r + 2, s);
    }

    /** "A", "10", "K": what is printed in the corner of the card. */
    public String rankLabel() {
        return switch (rank) { case 14 -> "A"; case 13 -> "K"; case 12 -> "Q"; case 11 -> "J"; default -> Integer.toString(rank); };
    }

    public String suitSymbol() { return SUIT_SYMBOLS[suit]; }

    public String suitName() { return SUIT_NAMES[suit]; }

    public boolean red() { return suit == DIAMONDS || suit == HEARTS; }

    /** "Ace of Spades". */
    public String fullName() { return RANK_NAMES[rank - 2] + " of " + SUIT_NAMES[suit]; }

    public static String rankName(int rank) { return RANK_NAMES[rank - 2]; }

    public static String rankPlural(int rank) { return RANK_PLURALS[rank - 2]; }

    /** The name of the card's picture in the resource pack: "ace_of_spades" is "card_14_3" so the files sort and never need escaping. */
    public String modelName() { return "card_" + rank + "_" + suit; }

    /** The same card with another rank (used for what a drunk player thinks they see). */
    public Card withRank(int newRank) { return new Card(newRank, suit); }

    public Card withSuit(int newSuit) { return new Card(rank, newSuit); }

    /** The other suit of the same colour (hearts and diamonds, spades and clubs): the one a blurry eye mixes up. */
    public static int sameColourSuit(int suit) { return switch (suit) { case CLUBS -> SPADES; case SPADES -> CLUBS; case DIAMONDS -> HEARTS; default -> DIAMONDS; }; }

    @Override public int compareTo(Card o) { return rank != o.rank ? Integer.compare(rank, o.rank) : Integer.compare(suit, o.suit); }

    @Override public String toString() { return code(); }
}
