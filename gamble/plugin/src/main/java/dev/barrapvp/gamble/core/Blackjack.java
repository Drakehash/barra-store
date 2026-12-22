package dev.barrapvp.gamble.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Blackjack between two players (no dealer, no house): each is dealt two cards, then one after the other each hits or stands, and when both are
 * done the hand closest to 21 without going over wins. Both over 21, or the same total, is a push. A natural blackjack (an ace and a ten-value card
 * as the first two cards) beats every other 21 and ends the hand on the spot.
 *
 * <p>The engine knows every card; who may SEE which card is the table's business. Which seat acts first is decided by the caller (a coin toss),
 * so neither seat has the advantage of going last on average.
 */
public final class Blackjack {
    public enum Action { HIT, STAND }

    /** Who won the hand. */
    public enum Result { WIN0, WIN1, PUSH }

    private final Deck deck;
    private final List<List<Card>> hands = List.of(new ArrayList<>(), new ArrayList<>());
    private final boolean[] stood = new boolean[2];
    private final int first;
    private int actor;
    private Result result;

    /** Deals two cards to each seat (seat 0, seat 1, seat 0, seat 1). {@code firstActor} is the seat that plays first (0 or 1). */
    public Blackjack(Deck deck, int firstActor) {
        if (firstActor != 0 && firstActor != 1) throw new IllegalArgumentException("firstActor " + firstActor);
        this.deck = deck;
        this.first = firstActor;
        for (int i = 0; i < 2; i++) for (int s = 0; s < 2; s++) hands.get(s).add(deck.deal());
        this.actor = firstActor;
        boolean n0 = natural(0), n1 = natural(1);
        if (n0 || n1) {
            stood[0] = stood[1] = true;
            actor = -1;
            result = n0 && n1 ? Result.PUSH : n0 ? Result.WIN0 : Result.WIN1;
        } else {
            skipFinished();
        }
    }

    public int firstActor() { return first; }

    /** The seat whose turn it is, or -1 when the hand is over. */
    public int actor() { return actor; }

    public boolean finished() { return result != null; }

    /** null while the hand is still being played. */
    public Result result() { return result; }

    public List<Card> hand(int seat) { return List.copyOf(hands.get(seat)); }

    public int cards(int seat) { return hands.get(seat).size(); }

    public int total(int seat) { return total(hands.get(seat)); }

    public boolean soft(int seat) { return soft(hands.get(seat)); }

    public boolean busted(int seat) { return total(seat) > 21; }

    public boolean stood(int seat) { return stood[seat]; }

    /** An ace and a ten-value card as the two cards dealt (a later 21 is not a natural). */
    public boolean natural(int seat) { return hands.get(seat).size() == 2 && total(seat) == 21; }

    /** Hit draws a card and returns it; Stand returns null. Only the seat whose turn it is may act. */
    public Card act(int seat, Action action) {
        if (finished()) throw new IllegalStateException("the hand is over");
        if (seat != actor) throw new IllegalStateException("not seat " + seat + "'s turn");
        Card drawn = null;
        if (action == Action.HIT) {
            drawn = deck.deal();
            hands.get(seat).add(drawn);
            if (total(seat) >= 21) stood[seat] = true;     // over 21 is a bust, exactly 21 cannot be improved
        } else {
            stood[seat] = true;
        }
        skipFinished();
        return drawn;
    }

    private void skipFinished() {
        int second = 1 - first;
        if (!stood[first]) actor = first;
        else if (!stood[second]) actor = second;
        else {
            actor = -1;
            result = decide();
        }
    }

    private Result decide() {
        boolean b0 = busted(0), b1 = busted(1);
        if (b0 && b1) return Result.PUSH;
        if (b0) return Result.WIN1;
        if (b1) return Result.WIN0;
        int t0 = total(0), t1 = total(1);
        return t0 > t1 ? Result.WIN0 : t1 > t0 ? Result.WIN1 : Result.PUSH;
    }

    // ------------------------------------------------------------------ card arithmetic

    /** 2-10 as printed, face cards 10, an ace 11 unless that would go over 21 (then 1). */
    public static int value(Card c) { return c.rank() == 14 ? 11 : Math.min(10, c.rank()); }

    public static int total(List<Card> cards) {
        int sum = 0, aces = 0;
        for (Card c : cards) { sum += value(c); if (c.rank() == 14) aces++; }
        while (sum > 21 && aces > 0) { sum -= 10; aces--; }
        return sum;
    }

    /** True when an ace is counting as 11 ("soft 17"). */
    public static boolean soft(List<Card> cards) {
        int sum = 0, aces = 0;
        for (Card c : cards) { sum += value(c); if (c.rank() == 14) aces++; }
        while (sum > 21 && aces > 0) { sum -= 10; aces--; }
        return aces > 0 && sum <= 21;
    }
}
