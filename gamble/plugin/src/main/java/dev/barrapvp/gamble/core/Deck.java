package dev.barrapvp.gamble.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.random.RandomGenerator;

/** A shuffled 52-card deck dealt from the top. The shuffle uses the generator it is given, so a test can deal a known deck. */
public final class Deck {
    private final List<Card> cards = new ArrayList<>(52);
    private int next;

    /** A fresh deck, shuffled with Fisher-Yates using {@code rng}. */
    public Deck(RandomGenerator rng) {
        for (int i = 0; i < 52; i++) cards.add(Card.ofIndex(i));
        for (int i = 51; i > 0; i--) Collections.swap(cards, i, rng.nextInt(i + 1));
    }

    /** A deck in exactly this order (a test arranges the cards). The rest of the deck follows in index order. */
    public Deck(List<Card> top) {
        boolean[] used = new boolean[52];
        for (Card c : top) {
            if (used[c.index()]) throw new IllegalArgumentException("card twice: " + c);
            used[c.index()] = true;
            cards.add(c);
        }
        for (int i = 0; i < 52; i++) if (!used[i]) cards.add(Card.ofIndex(i));
    }

    public Card deal() {
        if (next >= cards.size()) throw new IllegalStateException("the deck is empty");
        return cards.get(next++);
    }

    public int left() { return cards.size() - next; }

    /** How many cards have been dealt so far (the position of the next card). */
    public int dealt() { return next; }

    /** All cards in deck order (a copy), for tests that check no card is ever dealt twice. */
    public List<Card> order() { return new ArrayList<>(cards); }
}
