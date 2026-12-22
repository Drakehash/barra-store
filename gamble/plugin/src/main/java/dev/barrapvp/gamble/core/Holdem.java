package dev.barrapvp.gamble.core;

import java.util.ArrayList;
import java.util.List;

/**
 * One hand of heads-up Texas hold'em (two players). Chips are whole cents. The dealer button posts the small blind and acts first before the flop,
 * the other seat posts the big blind and acts first after it. Nobody can bet more than the other player can match, so there is never an uncalled
 * bet (except when a blind or a call is short, and that excess is handed back). When someone is all-in the rest of the board is dealt at once.
 * The sum of both stacks and the pot never changes: that is the rule every move is checked against.
 */
public final class Holdem {
    public enum Street { PREFLOP, FLOP, TURN, RIVER, DONE }

    public enum Kind { FOLD, CHECK, CALL, RAISE }

    /** A move. For RAISE, {@code to} is the new total bet of this betting round (a bet when nobody has bet yet). */
    public record Move(Kind kind, long to) {
        public static Move fold() { return new Move(Kind.FOLD, 0); }
        public static Move check() { return new Move(Kind.CHECK, 0); }
        public static Move call() { return new Move(Kind.CALL, 0); }
        public static Move raiseTo(long to) { return new Move(Kind.RAISE, to); }
    }

    /** What a seat may do right now. */
    public record Legal(boolean fold, boolean check, boolean call, long callAmount, boolean raise, long minRaiseTo, long maxRaiseTo) {
        static final Legal NONE = new Legal(false, false, false, 0, false, 0, 0);
    }

    private final long[] stack = new long[2];
    private final long[] bet = new long[2];          // what each seat has put in during this betting round
    private final long[] committed = new long[2];    // what each seat has put in during the whole hand
    private final boolean[] folded = new boolean[2];
    private final boolean[] acted = new boolean[2];
    private final List<List<Card>> hole = List.of(new ArrayList<>(), new ArrayList<>());
    private final List<Card> board = new ArrayList<>();
    private final long[] start = new long[2];
    private final Deck deck;
    private final int button;
    private final long bigBlind;
    private Street street = Street.PREFLOP;
    private long currentBet;
    private long lastRaise;
    private int toAct;
    private boolean showdown;
    private int winner = -2;       // -2 while playing, 0 or 1, or -1 for a split pot
    private long pot;              // chips taken from stacks in earlier rounds (this round's bets are in bet[])

    /** Posts the blinds and deals two cards to each seat. {@code button} is the dealer seat (the small blind). */
    public Holdem(long stack0, long stack1, long smallBlind, long bigBlind, int button, Deck deck) {
        if (stack0 <= 0 || stack1 <= 0) throw new IllegalArgumentException("both seats need chips");
        if (smallBlind <= 0 || bigBlind < smallBlind) throw new IllegalArgumentException("blinds " + smallBlind + "/" + bigBlind);
        if (button != 0 && button != 1) throw new IllegalArgumentException("button " + button);
        this.stack[0] = start[0] = stack0;
        this.stack[1] = start[1] = stack1;
        this.button = button;
        this.bigBlind = bigBlind;
        this.deck = deck;
        for (int i = 0; i < 2; i++) for (int s = 0; s < 2; s++) hole.get(s).add(deck.deal());
        post(button, smallBlind);
        post(1 - button, bigBlind);
        currentBet = Math.max(bet[0], bet[1]);
        lastRaise = bigBlind;
        toAct = button;
        // a blind that put someone all-in can leave nothing to decide (nobody has anything left to answer): deal the board
        for (int x = 0; x < 2; x++) if (stack[x] == 0 && bet[1 - x] >= bet[x]) { endRound(); break; }
    }

    private void post(int seat, long amount) {
        long pay = Math.min(amount, stack[seat]);
        stack[seat] -= pay;
        bet[seat] += pay;
        committed[seat] += pay;
    }

    // ------------------------------------------------------------------ what the table shows

    public Street street() { return street; }

    public boolean finished() { return street == Street.DONE; }

    public int button() { return button; }

    public int toAct() { return finished() ? -1 : toAct; }

    public List<Card> hole(int seat) { return List.copyOf(hole.get(seat)); }

    public List<Card> board() { return List.copyOf(board); }

    public long stack(int seat) { return stack[seat]; }

    public long bet(int seat) { return bet[seat]; }

    public long committed(int seat) { return committed[seat]; }

    public boolean folded(int seat) { return folded[seat]; }

    public boolean allIn(int seat) { return stack[seat] == 0 && !finished(); }

    /** Everything in the middle: earlier rounds plus this round's bets. */
    public long pot() { return finished() ? 0 : pot + bet[0] + bet[1]; }

    public long currentBet() { return currentBet; }

    public long bigBlind() { return bigBlind; }

    public long startingStack(int seat) { return start[seat]; }

    /** After the hand: 0 or 1 for the winner, -1 for a split pot. */
    public int winner() { return winner; }

    /** True when the hand was decided by comparing cards (nobody folded). */
    public boolean showdown() { return showdown; }

    /** What the seat gained (negative: lost) over the whole hand. Only meaningful once the hand is over. */
    public long net(int seat) { return stack[seat] - start[seat]; }

    /** The strength of the seat's best five cards, using the board as dealt so far (the hole cards alone before the flop). */
    public long strength(int seat) {
        List<Card> all = new ArrayList<>(hole.get(seat));
        all.addAll(board);
        if (all.size() < 5) return -1;
        return Hands.best(all);
    }

    // ------------------------------------------------------------------ moves

    public Legal legal(int seat) {
        if (finished() || seat != toAct || folded[seat] || stack[seat] == 0) return Legal.NONE;
        int o = 1 - seat;
        long toCall = currentBet - bet[seat];
        boolean canFold = toCall > 0;
        boolean canCheck = toCall <= 0;
        boolean canCall = toCall > 0;
        long callAmount = Math.min(Math.max(0, toCall), stack[seat]);
        long maxTo = Math.min(bet[seat] + stack[seat], bet[o] + stack[o]);
        boolean canRaise = stack[o] > 0 && maxTo > currentBet;
        long minTo = Math.min(currentBet + lastRaise, maxTo);
        return new Legal(canFold, canCheck, canCall, callAmount, canRaise, canRaise ? minTo : 0, canRaise ? maxTo : 0);
    }

    /** Plays a move for the seat whose turn it is. Throws when the move is not legal (the table checks before it asks). */
    public void act(int seat, Move m) {
        Legal l = legal(seat);
        switch (m.kind()) {
            case FOLD -> {
                if (!l.fold()) throw new IllegalStateException("cannot fold");
                folded[seat] = true;
                finishByFold(seat);
                return;
            }
            case CHECK -> {
                if (!l.check()) throw new IllegalStateException("cannot check");
            }
            case CALL -> {
                if (!l.call()) throw new IllegalStateException("cannot call");
                long pay = l.callAmount();
                stack[seat] -= pay;
                bet[seat] += pay;
                committed[seat] += pay;
            }
            case RAISE -> {
                if (!l.raise()) throw new IllegalStateException("cannot raise");
                long to = m.to();
                if (to > l.maxRaiseTo() || to <= currentBet || (to < l.minRaiseTo() && to != l.maxRaiseTo())) throw new IllegalStateException("raise to " + to + " is not allowed");
                long pay = to - bet[seat];
                stack[seat] -= pay;
                bet[seat] += pay;
                committed[seat] += pay;
                long size = to - currentBet;
                if (size >= lastRaise) lastRaise = size;
                currentBet = to;
                acted[1 - seat] = false;
            }
        }
        acted[seat] = true;
        if (roundOver()) endRound(); else toAct = 1 - seat;
    }

    private boolean roundOver() {
        // somebody is all-in and the other seat already has at least as much in: nothing is left to answer
        for (int x = 0; x < 2; x++) if (stack[x] == 0 && bet[1 - x] >= bet[x]) return true;
        return acted[0] && acted[1] && bet[0] == bet[1];
    }

    private void endRound() {
        // hand back a bet nobody could call
        if (bet[0] != bet[1]) {
            int big = bet[0] > bet[1] ? 0 : 1;
            long excess = bet[big] - bet[1 - big];
            stack[big] += excess;
            bet[big] -= excess;
            committed[big] -= excess;
        }
        pot += bet[0] + bet[1];
        bet[0] = bet[1] = 0;
        currentBet = 0;
        lastRaise = bigBlind;
        acted[0] = acted[1] = false;
        boolean noMoreBetting = stack[0] == 0 || stack[1] == 0;
        advance(noMoreBetting);
    }

    private void advance(boolean runOut) {
        while (true) {
            switch (street) {
                case PREFLOP -> { board.add(deck.deal()); board.add(deck.deal()); board.add(deck.deal()); street = Street.FLOP; }
                case FLOP -> { board.add(deck.deal()); street = Street.TURN; }
                case TURN -> { board.add(deck.deal()); street = Street.RIVER; }
                case RIVER -> { finishByShowdown(); return; }
                default -> { return; }
            }
            if (!runOut) { toAct = 1 - button; return; }
        }
    }

    /** The seat gives up the hand now, on its turn or not (it left the table): the other seat takes the pot. */
    public void forfeit(int seat) {
        if (finished()) throw new IllegalStateException("the hand is over");
        folded[seat] = true;
        finishByFold(seat);
    }

    public long toCall(int seat) { return Math.max(0, currentBet - bet[seat]); }

    private void finishByFold(int seat) {
        int w = 1 - seat;
        // the loser's bet and the pot go to the winner; an uncalled part of the winner's bet goes back with it
        long all = pot + bet[0] + bet[1];
        stack[w] += all;
        pot = 0;
        bet[0] = bet[1] = 0;
        winner = w;
        showdown = false;
        street = Street.DONE;
    }

    private void finishByShowdown() {
        long all = pot;
        pot = 0;
        long s0 = strength(0), s1 = strength(1);
        showdown = true;
        if (s0 > s1) { winner = 0; stack[0] += all; }
        else if (s1 > s0) { winner = 1; stack[1] += all; }
        else {
            winner = -1;
            long half = all / 2;
            stack[0] += half;
            stack[1] += half;
            stack[1 - button] += all - 2 * half;      // the odd chip goes to the seat that acts first after the flop
        }
        street = Street.DONE;
    }
}
