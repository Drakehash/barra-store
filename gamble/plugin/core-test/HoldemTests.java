import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Deck;
import dev.barrapvp.gamble.core.Hands;
import dev.barrapvp.gamble.core.Holdem;
import dev.barrapvp.gamble.core.Holdem.Kind;
import dev.barrapvp.gamble.core.Holdem.Legal;
import dev.barrapvp.gamble.core.Holdem.Move;
import dev.barrapvp.gamble.core.Holdem.Street;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Heads-up hold'em: scripted hands with known cards, then a hundred thousand random hands that must never lose or make a chip. */
final class HoldemTests {
    private HoldemTests() {}

    /** The order the cards come off the deck: seat 0 card 1, seat 1 card 1, seat 0 card 2, seat 1 card 2, flop x3, turn, river. */
    static Deck deck(String h0, String h1, String board) {
        List<String> a = T.cards(h0), b = T.cards(h1), c = T.cards(board);
        return new Deck(CardTests.hand(a.get(0) + " " + b.get(0) + " " + a.get(1) + " " + b.get(1) + " " + String.join(" ", c)));
    }

    static Holdem hand(long s0, long s1, long sb, long bb, int button, String h0, String h1, String board) { return new Holdem(s0, s1, sb, bb, button, deck(h0, h1, board)); }

    static void run() {
        T.section("holdem: blinds and the first move");
        Holdem h = hand(1000, 1000, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        T.eq("street", h.street(), Street.PREFLOP);
        T.eq("button posts the small blind", h.bet(0), 10L);
        T.eq("the other seat posts the big blind", h.bet(1), 20L);
        T.eq("stacks after blinds", h.stack(0) * 10000 + h.stack(1), 990L * 10000 + 980);
        T.eq("pot", h.pot(), 30L);
        T.eq("button acts first before the flop", h.toAct(), 0);
        T.eq("hole cards", h.hole(0), CardTests.hand("As Ah"));
        T.eq("hole cards of seat 1", h.hole(1), CardTests.hand("Ks Kh"));
        Legal l = h.legal(0);
        T.check("small blind may fold, call or raise but not check", l.fold() && l.call() && !l.check() && l.raise());
        T.eq("it costs 10 to call", l.callAmount(), 10L);
        T.eq("the smallest raise is to 40", l.minRaiseTo(), 40L);
        T.eq("the biggest raise is everything (1000)", l.maxRaiseTo(), 1000L);
        T.eq("the other seat may not act", h.legal(1), new Legal(false, false, false, 0, false, 0, 0));
        T.throwsIt("seat 1 cannot move first", () -> h.act(1, Move.check()));
        T.throwsIt("cannot check facing a bet", () -> h.act(0, Move.check()));
        T.throwsIt("raise to less than the minimum", () -> h.act(0, Move.raiseTo(30)));
        T.throwsIt("raise to the current bet", () -> h.act(0, Move.raiseTo(20)));
        T.throwsIt("raise to more than the stacks", () -> h.act(0, Move.raiseTo(1001)));

        T.section("holdem: folding");
        h.act(0, Move.fold());
        T.check("finished by a fold", h.finished() && h.street() == Street.DONE && !h.showdown());
        T.eq("seat 1 wins", h.winner(), 1);
        T.eq("seat 0 lost the small blind", h.net(0), -10L);
        T.eq("seat 1 won it", h.net(1), 10L);
        T.eq("stacks add up", h.stack(0) + h.stack(1), 2000L);
        T.eq("nobody to act", h.toAct(), -1);
        T.throwsIt("no moves after the end", () -> h.act(1, Move.check()));
        T.throwsIt("no forfeit after the end", () -> h.forfeit(0));

        T.section("holdem: calling and checking down");
        Holdem c = hand(1000, 1000, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        c.act(0, Move.call());
        T.eq("after the call both have 20 in", c.bet(0) + c.bet(1), 40L);
        T.eq("the big blind still gets its option", c.toAct(), 1);
        T.check("the big blind may check or raise", c.legal(1).check() && c.legal(1).raise() && !c.legal(1).fold() && !c.legal(1).call());
        c.act(1, Move.check());
        T.eq("the flop is dealt", c.board(), CardTests.hand("2c 3d 7h"));
        T.eq("street flop", c.street(), Street.FLOP);
        T.eq("the pot is 40", c.pot(), 40L);
        T.eq("the seat that is not the button acts first after the flop", c.toAct(), 1);
        T.eq("a bet is at least the big blind", c.legal(1).minRaiseTo(), 20L);
        c.act(1, Move.check());
        T.eq("then the button", c.toAct(), 0);
        c.act(0, Move.check());
        T.eq("the turn", c.board().size(), 4);
        c.act(1, Move.check()); c.act(0, Move.check());
        T.eq("the river", c.board(), CardTests.hand("2c 3d 7h 9s Jd"));
        c.act(1, Move.check()); c.act(0, Move.check());
        T.check("showdown", c.finished() && c.showdown());
        T.eq("aces beat kings", c.winner(), 0);
        T.eq("seat 0 won 20", c.net(0), 20L);
        T.eq("seat 1 lost 20", c.net(1), -20L);

        T.section("holdem: raising");
        Holdem r = hand(1000, 1000, 10, 20, 0, "7s 2h", "Ks Kh", "3c 4d 8h 9s Jd");
        r.act(0, Move.raiseTo(60));
        T.eq("the bet is 60", r.currentBet(), 60L);
        Legal back = r.legal(1);
        T.eq("seat 1 owes 40 to call", back.callAmount(), 40L);
        T.eq("the next raise is at least 40 more", back.minRaiseTo(), 100L);
        T.throwsIt("a raise under the minimum", () -> r.act(1, Move.raiseTo(90)));
        r.act(1, Move.raiseTo(140));
        T.eq("seat 0 owes 80", r.legal(0).callAmount(), 80L);
        T.eq("and may raise to at least 220", r.legal(0).minRaiseTo(), 220L);
        r.act(0, Move.call());
        T.eq("pot 280 and the flop is out", r.pot(), 280L);
        T.eq("flop", r.street(), Street.FLOP);
        r.act(1, Move.raiseTo(100));
        r.act(0, Move.fold());
        T.eq("seat 1 takes the pot", r.winner(), 1);
        T.eq("seat 1 wins what seat 0 put in: 140", r.net(1), 140L);
        T.eq("seat 0 lost 140", r.net(0), -140L);

        T.section("holdem: all in");
        Holdem a = hand(1000, 1000, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        a.act(0, Move.raiseTo(1000));
        T.check("seat 0 is all in", a.stack(0) == 0 && a.allIn(0));
        T.check("seat 1 can only call or fold", a.legal(1).call() && a.legal(1).fold() && !a.legal(1).raise());
        a.act(1, Move.call());
        T.check("everything is dealt and the hand is over", a.finished() && a.board().size() == 5 && a.showdown());
        T.eq("aces win", a.winner(), 0);
        T.eq("seat 0 now has 2000", a.stack(0), 2000L);
        T.eq("seat 1 has nothing", a.stack(1), 0L);

        Holdem u = hand(1000, 300, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        T.eq("the big stack may only raise to what the short stack can call", u.legal(0).maxRaiseTo(), 300L);
        u.act(0, Move.raiseTo(300));
        u.act(1, Move.call());
        T.eq("pot 600 to the winner", u.stack(0), 1300L);
        T.eq("the extra 700 never left seat 0", u.stack(0) + u.stack(1), 1300L);
        Holdem v = hand(1000, 300, 10, 20, 0, "2s 3h", "Ks Kh", "7c 8d 9h Js Qd");
        v.act(0, Move.raiseTo(300));
        T.check("no raise is offered against an all-in", !v.legal(1).raise());
        v.act(1, Move.fold());
        T.eq("seat 0 won seat 1's blind", v.net(0), 20L);

        T.section("holdem: short blinds");
        Holdem sb = hand(1000, 15, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        T.eq("the short big blind is all in for 15", sb.bet(1), 15L);
        T.eq("seat 0 still owes 5", sb.legal(0).callAmount(), 5L);
        T.check("seat 0 cannot raise an all-in player", !sb.legal(0).raise());
        sb.act(0, Move.call());
        T.check("called, dealt and decided", sb.finished() && sb.showdown());
        T.eq("seat 0 won 15", sb.net(0), 15L);
        Holdem sb2 = hand(1000, 5, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        T.check("a blind nobody needs to answer is dealt out at once", sb2.finished() && sb2.board().size() == 5);
        T.eq("seat 0 got its extra 5 back and won 5", sb2.net(0), 5L);
        T.eq("seat 1 lost its 5", sb2.net(1), -5L);
        Holdem sb3 = hand(6, 1000, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        T.check("a short small blind is all in", sb3.finished() && sb3.showdown());
        T.eq("seat 0 won 6", sb3.net(0), 6L);
        T.eq("seat 1 got 14 of its blind back", sb3.stack(1), 994L);

        T.section("holdem: ties and kickers");
        Holdem tie = hand(1000, 1000, 10, 20, 1, "2s 3h", "2c 3d", "As Ks Qs Js Ts");
        tie.act(1, Move.call()); tie.act(0, Move.check());
        for (int i = 0; i < 6; i++) { int who = tie.toAct(); tie.act(who, Move.check()); }
        T.check("playing the board: a split", tie.finished() && tie.winner() == -1);
        T.eq("each gets its blind back", tie.stack(0) + tie.stack(1), 2000L);
        T.eq("seat 0 even", tie.net(0), 0L);
        Holdem kick = hand(1000, 1000, 10, 20, 0, "As 2h", "Ac 9d", "Ad 7s 7h 4c 3d");
        kick.act(0, Move.call()); kick.act(1, Move.check());
        for (int i = 0; i < 6; i++) { int who = kick.toAct(); kick.act(who, Move.check()); }
        T.eq("a better kicker wins (nine over two)", kick.winner(), 1);

        T.section("holdem: the button");
        Holdem b1 = hand(1000, 1000, 10, 20, 1, "7s 2h", "Ks Kh", "3c 4d 8h 9s Jd");
        T.eq("with the button on seat 1 it posts the small blind", b1.bet(1), 10L);
        T.eq("and acts first", b1.toAct(), 1);
        b1.act(1, Move.call()); b1.act(0, Move.check());
        T.eq("then seat 0 acts first after the flop", b1.toAct(), 0);
        T.throwsIt("no chips", () -> new Holdem(0, 10, 1, 2, 0, new Deck(new Random(1))));
        T.throwsIt("blinds the wrong way round", () -> new Holdem(10, 10, 5, 2, 0, new Deck(new Random(1))));
        T.throwsIt("bad button", () -> new Holdem(10, 10, 1, 2, 2, new Deck(new Random(1))));

        T.section("holdem: leaving");
        Holdem f = hand(1000, 1000, 10, 20, 0, "As Ah", "Ks Kh", "2c 3d 7h 9s Jd");
        f.act(0, Move.call());
        f.forfeit(0);                           // seat 0 leaves while it is seat 1's turn
        T.eq("the one who stays wins the pot", f.winner(), 1);
        T.eq("and gets the blind", f.net(1), 20L);
        T.eq("no chips lost", f.stack(0) + f.stack(1), 2000L);

        fuzz();
    }

    static long total(Holdem h) { return h.stack(0) + h.stack(1) + h.pot(); }

    /** Random hands with random stacks and blinds, random legal moves. */
    static void fuzz() {
        T.section("holdem: random hands");
        Random rnd = new Random(31337);
        int finished = 0, showdowns = 0, folds = 0, splits = 0, allins = 0;
        for (int n = 0; n < 100_000; n++) {
            long s0 = 1 + rnd.nextInt(rnd.nextBoolean() ? 60 : 5000), s1 = 1 + rnd.nextInt(rnd.nextBoolean() ? 60 : 5000);
            long sb = 1 + rnd.nextInt(30), bb = sb + rnd.nextInt(30);
            int button = rnd.nextInt(2);
            Holdem h = new Holdem(s0, s1, sb, bb, button, new Deck(rnd));
            long all = s0 + s1;
            int steps = 0;
            Street last = h.street();
            boolean wentAllIn = false;
            while (!h.finished()) {
                if (total(h) != all) { T.check("chips conserved mid-hand " + n, false); break; }
                if (h.stack(0) < 0 || h.stack(1) < 0) { T.check("negative stack " + n, false); break; }
                int who = h.toAct();
                if (who != 0 && who != 1) { T.check("somebody must be to act " + n, false); break; }
                T.check("the other seat has no moves", h.legal(1 - who).equals(new Legal(false, false, false, 0, false, 0, 0)));
                Legal l = h.legal(who);
                if (!(l.fold() || l.check() || l.call())) { T.check("an actor with no move " + n, false); break; }
                T.check("check and call are exclusive", l.check() != l.call());
                T.check("call amount fits the stack", !l.call() || (l.callAmount() > 0 && l.callAmount() <= h.stack(who)));
                if (l.raise()) {
                    T.check("raise bounds in order", l.minRaiseTo() > h.currentBet() && l.minRaiseTo() <= l.maxRaiseTo());
                    T.check("a raise can be matched", l.maxRaiseTo() <= h.bet(1 - who) + h.stack(1 - who) && l.maxRaiseTo() <= h.bet(who) + h.stack(who));
                }
                Move m;
                int pick = rnd.nextInt(100);
                if (l.raise() && pick < 35) {
                    long to = pick < 8 ? l.maxRaiseTo() : l.minRaiseTo() + (l.maxRaiseTo() > l.minRaiseTo() ? (long) (rnd.nextDouble() * (l.maxRaiseTo() - l.minRaiseTo() + 1)) : 0);
                    m = Move.raiseTo(Math.min(to, l.maxRaiseTo()));
                } else if (l.call() && pick < 85) m = Move.call();
                else if (l.check()) m = Move.check();
                else if (l.fold() && pick < 92) m = Move.fold();
                else m = l.call() ? Move.call() : Move.check();
                int boardBefore = h.board().size();
                h.act(who, m);
                if (h.stack(0) == 0 || h.stack(1) == 0) wentAllIn = true;
                if (!h.finished()) {
                    T.check("the board only grows", h.board().size() >= boardBefore);
                    T.check("board size matches the street", h.board().size() == (h.street() == Street.PREFLOP ? 0 : h.street() == Street.FLOP ? 3 : h.street() == Street.TURN ? 4 : 5));
                    if (h.street() == last && h.toAct() == who) { T.check("the turn passes to the other seat " + n, false); break; }
                    if (h.street() != last) T.check("after a new street the seat after the button acts first (unless all in)", h.toAct() == 1 - h.button());
                    last = h.street();
                }
                if (++steps > 200) { T.check("the hand ends", false); break; }
            }
            if (!h.finished()) continue;
            finished++;
            if (total(h) != all || h.stack(0) + h.stack(1) != all) T.check("chips conserved at the end " + n, false);
            if (h.pot() != 0) T.check("the pot is empty at the end", false);
            if (wentAllIn) allins++;
            if (h.showdown()) {
                showdowns++;
                T.check("showdown has a full board", h.board().size() == 5);
                T.eq("both seats put in the same", h.committed(0), h.committed(1));
                long a = Hands.best(cards(h, 0)), b = Hands.best(cards(h, 1));
                int want = a > b ? 0 : b > a ? 1 : -1;
                if (h.winner() != want) T.check("the better hand won", false);
                long c = h.committed(0);
                if (want == 0) T.eq("winner nets what the other put in", h.net(0), c);
                if (want == 1) T.eq("winner nets what the other put in", h.net(1), c);
                if (want == -1) { splits++; T.check("a split pays each its own back (within a chip)", Math.abs(h.net(0)) <= 1 && h.net(0) + h.net(1) == 0); }
            } else {
                folds++;
                int w = h.winner();
                T.check("a fold has a winner", w == 0 || w == 1);
                T.check("the folder lost what it put in", h.net(1 - w) == -h.committed(1 - w) && h.net(w) == h.committed(1 - w));
            }
            Set<Card> seen = new HashSet<>();
            seen.addAll(h.hole(0)); seen.addAll(h.hole(1)); seen.addAll(h.board());
            if (seen.size() != 4 + h.board().size()) T.check("no card dealt twice", false);
        }
        T.eq("every random hand finished", finished, 100_000);
        T.check("the fuzz saw showdowns, folds and all-ins (" + showdowns + "/" + folds + "/" + allins + ")", showdowns > 10_000 && folds > 10_000 && allins > 5_000);
    }

    static List<Card> cards(Holdem h, int seat) {
        List<Card> all = new java.util.ArrayList<>(h.hole(seat));
        all.addAll(h.board());
        return all;
    }
}
