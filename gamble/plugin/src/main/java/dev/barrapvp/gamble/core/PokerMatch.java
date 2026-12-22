package dev.barrapvp.gamble.core;

import java.util.random.RandomGenerator;

/**
 * A heads-up poker match: the chips each player bought in with are played hand after hand (the button switches each hand, the blinds stay the same)
 * until somebody has no chips, the hand limit is reached, or somebody leaves. Whatever chips a player has at the end are theirs: one chip is one cent.
 */
public final class PokerMatch {
    private final long[] stack = new long[2];
    private final long[] buyIn = new long[2];
    private final long bigBlind, smallBlind;
    private final int maxHands;
    private final RandomGenerator rng;
    private Holdem hand;
    private int handNo;
    private int button;
    private boolean over;
    private int leaver = -1;

    /** {@code maxHands} 0 means no limit. {@code firstButton} is the dealer seat of the first hand. */
    public PokerMatch(long stack0, long stack1, long bigBlind, int maxHands, int firstButton, RandomGenerator rng) {
        if (stack0 <= 0 || stack1 <= 0 || bigBlind <= 0) throw new IllegalArgumentException("chips and blind must be positive");
        stack[0] = buyIn[0] = stack0;
        stack[1] = buyIn[1] = stack1;
        this.bigBlind = bigBlind;
        this.smallBlind = Math.max(1, bigBlind / 2);
        this.maxHands = Math.max(0, maxHands);
        this.button = 1 - firstButton;     // flipped once more when the first hand starts
        this.rng = rng;
    }

    public boolean over() { return over; }

    public int handNo() { return handNo; }

    public int maxHands() { return maxHands; }

    public Holdem hand() { return hand; }

    public long bigBlind() { return bigBlind; }

    public long smallBlind() { return smallBlind; }

    public long buyIn(int seat) { return buyIn[seat]; }

    /** The seat's chips: between hands everything it has, during a hand what it has behind plus what it has put in. */
    public long chips(int seat) { return hand != null && !hand.finished() ? hand.stack(seat) + hand.committed(seat) : stack[seat]; }

    /** Who left the table, or -1. */
    public int leaver() { return leaver; }

    public boolean handInProgress() { return hand != null && !hand.finished(); }

    /** Deals the next hand. Only when the last hand is over and the match is not. */
    public Holdem startHand() {
        if (over) throw new IllegalStateException("the match is over");
        if (handInProgress()) throw new IllegalStateException("a hand is still being played");
        button = 1 - button;
        handNo++;
        hand = new Holdem(stack[0], stack[1], smallBlind, bigBlind, button, new Deck(rng));
        afterMove();
        return hand;
    }

    /** Call after every move: when the hand has ended the stacks are taken from it and the match may end. */
    public void afterMove() {
        if (hand == null || !hand.finished()) return;
        stack[0] = hand.stack(0);
        stack[1] = hand.stack(1);
        if (stack[0] == 0 || stack[1] == 0 || (maxHands > 0 && handNo >= maxHands)) over = true;
    }

    /** A seat leaves: it gives up the hand in play (if any), keeps its chips, and the match ends. */
    public void leave(int seat) {
        if (over) return;
        if (handInProgress()) hand.forfeit(seat);
        afterMove();
        leaver = seat;
        over = true;
    }

    /** The match is ending for another reason (the server stops): the hand in play is cancelled and every chip put in goes back to its owner. */
    public void cancel() {
        if (over) return;
        if (handInProgress()) {
            stack[0] = hand.stack(0) + hand.committed(0);
            stack[1] = hand.stack(1) + hand.committed(1);
            hand = null;
        }
        over = true;
    }
}
