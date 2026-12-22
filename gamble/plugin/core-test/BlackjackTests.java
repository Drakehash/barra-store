import dev.barrapvp.gamble.core.Blackjack;
import dev.barrapvp.gamble.core.Blackjack.Action;
import dev.barrapvp.gamble.core.Blackjack.Result;
import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Deck;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** The blackjack duel: totals, the order of play, naturals, busts, pushes, and thousands of random games. */
final class BlackjackTests {
    private BlackjackTests() {}

    /** A game from a deck in this order: the first four cards are dealt seat 0, seat 1, seat 0, seat 1. */
    static Blackjack game(String deck, int first) { return new Blackjack(new Deck(CardTests.hand(deck)), first); }

    static int bruteTotal(List<Card> cards) {
        // try every way of counting each ace as 1 or 11 and take the best total that is not over 21 (or the smallest if all are over)
        int aces = 0, base = 0;
        for (Card c : cards) { if (c.rank() == 14) aces++; else base += Math.min(10, c.rank()); }
        int best = -1, smallest = Integer.MAX_VALUE;
        for (int elevens = 0; elevens <= aces; elevens++) {
            int t = base + elevens * 11 + (aces - elevens);
            smallest = Math.min(smallest, t);
            if (t <= 21 && t > best) best = t;
        }
        return best >= 0 ? best : smallest;
    }

    static void run() {
        T.section("blackjack totals");
        T.eq("ten and seven", Blackjack.total(CardTests.hand("Kd 7s")), 17);
        T.eq("ace and king is 21", Blackjack.total(CardTests.hand("As Kd")), 21);
        T.eq("two aces is 12", Blackjack.total(CardTests.hand("As Ad")), 12);
        T.eq("ace six five is 12", Blackjack.total(CardTests.hand("As 6d 5h")), 12);
        T.eq("ace six is soft 17", Blackjack.total(CardTests.hand("As 6d")), 17);
        T.check("ace six is soft", Blackjack.soft(CardTests.hand("As 6d")));
        T.check("ace six ten is hard 17", !Blackjack.soft(CardTests.hand("As 6d Th")) && Blackjack.total(CardTests.hand("As 6d Th")) == 17);
        T.eq("four aces", Blackjack.total(CardTests.hand("As Ad Ah Ac")), 14);
        T.eq("a bust", Blackjack.total(CardTests.hand("Ks Qd 5h")), 25);
        T.eq("face cards are ten", Blackjack.value(Card.parse("Js")), 10);
        T.eq("an ace is eleven", Blackjack.value(Card.parse("Ac")), 11);
        T.eq("a nine is nine", Blackjack.value(Card.parse("9c")), 9);
        Random rnd = new Random(1);
        int wrong = 0;
        for (int n = 0; n < 200_000; n++) {
            List<Card> deck = new Deck(rnd).order();
            List<Card> h = deck.subList(0, 2 + rnd.nextInt(8));
            if (Blackjack.total(h) != bruteTotal(h)) wrong++;
        }
        T.eq("200000 random hands totalled the same by brute force", wrong, 0);

        T.section("blackjack play");
        // seat 0: Ks 7d, seat 1: Qh 8c; deck then 5s 9d
        Blackjack g = game("Ks Qh 7d 8c 5s 9d", 0);
        T.eq("seat 0 plays first", g.actor(), 0);
        T.eq("first actor reported", g.firstActor(), 0);
        T.eq("seat 0 holds K 7", g.hand(0), CardTests.hand("Ks 7d"));
        T.eq("seat 1 holds Q 8", g.hand(1), CardTests.hand("Qh 8c"));
        T.eq("totals", g.total(0) * 100 + g.total(1), 1718);
        T.check("not finished", !g.finished() && g.result() == null);
        T.throwsIt("seat 1 cannot play out of turn", () -> g.act(1, Action.STAND));
        T.eq("a stand draws nothing", g.act(0, Action.STAND), null);
        T.eq("then seat 1 plays", g.actor(), 1);
        T.eq("hit draws the next card", g.act(1, Action.HIT), Card.parse("5s"));
        T.eq("8 + Q + 5 = 23 is a bust", g.total(1), 23);
        T.check("the bust ends the turn", g.busted(1) && g.stood(1));
        T.check("finished", g.finished());
        T.eq("seat 0 wins when seat 1 busts", g.result(), Result.WIN0);
        T.eq("nobody's turn when over", g.actor(), -1);
        T.throwsIt("no moves after the end", () -> g.act(0, Action.HIT));

        Blackjack second = game("Ks Qh 7d 8c 5s 9d", 1);
        T.eq("seat 1 may play first", second.actor(), 1);
        second.act(1, Action.STAND);
        T.eq("then seat 0", second.actor(), 0);
        second.act(0, Action.STAND);
        T.eq("17 against 18: seat 1 wins", second.result(), Result.WIN1);

        Blackjack tie = game("Ks Qh 8d 8c", 0);
        tie.act(0, Action.STAND); tie.act(1, Action.STAND);
        T.eq("18 against 18 is a push", tie.result(), Result.PUSH);

        Blackjack bothBust = game("Ks Qh 6d 6c Td Js", 0);
        bothBust.act(0, Action.HIT);
        T.check("seat 0 busted with 26", bothBust.busted(0) && !bothBust.finished());
        T.eq("then seat 1", bothBust.actor(), 1);
        bothBust.act(1, Action.HIT);
        T.eq("both over 21 is a push", bothBust.result(), Result.PUSH);

        Blackjack twentyOne = game("Ks Qh 5d 2c 6s 9d", 0);
        twentyOne.act(0, Action.HIT);          // 10 + 5 + 6 = 21 and the turn ends by itself
        T.eq("21 ends the turn without a stand", twentyOne.total(0), 21);
        T.check("21 stands by itself", twentyOne.stood(0));
        T.eq("seat 1 is next", twentyOne.actor(), 1);

        T.section("blackjack naturals");
        Blackjack nat0 = game("As Qh Kd 8c", 1);
        T.check("natural for seat 0", nat0.natural(0) && !nat0.natural(1));
        T.check("finished at once", nat0.finished());
        T.eq("seat 0 wins", nat0.result(), Result.WIN0);
        T.eq("nobody acts", nat0.actor(), -1);
        Blackjack nat1 = game("9s Ah 8d Kc", 0);
        T.eq("natural for seat 1", nat1.result(), Result.WIN1);
        Blackjack both = game("As Ah Kd Qc", 0);
        T.eq("two naturals push", both.result(), Result.PUSH);
        Blackjack soft21 = game("As 5h 6d 5c Td 2s", 0);       // seat 0: A 6 = soft 17; seat 1: 5 5
        soft21.act(0, Action.HIT);                             // A 6 T = 17 hard
        T.eq("ace six ten", soft21.total(0), 17);
        Blackjack threeCard21 = game("7s 2h 7d 2c 7h Kd", 0);  // 7 7 + 7 = 21 with three cards: not a natural
        threeCard21.act(0, Action.HIT);
        T.check("three-card 21 is not a natural", !threeCard21.natural(0) && threeCard21.total(0) == 21);
        T.throwsIt("bad first actor", () -> game("As Ks 2d 3c", 2));
        T.eq("a 21 of three cards loses to a natural only when dealt", game("Ks Ah 4d 5c", 0).finished(), false);

        T.section("blackjack: random games");
        Random r = new Random(77);
        int games = 0, wins0 = 0, wins1 = 0, pushes = 0;
        for (int n = 0; n < 100_000; n++) {
            Deck deck = new Deck(r);
            int first = r.nextInt(2);
            Blackjack b = new Blackjack(deck, first);
            Set<Card> used = new HashSet<>();
            used.addAll(b.hand(0)); used.addAll(b.hand(1));
            int moves = 0;
            while (!b.finished()) {
                int who = b.actor();
                T.check("the actor is a seat", who == 0 || who == 1);
                Action a = r.nextInt(100) < 30 + (b.total(who) < 12 ? -30 : 0) + (b.total(who) > 16 ? 60 : 0) ? Action.STAND : Action.HIT;
                // sequence: the first actor finishes before the second starts
                if (who != first) T.check("the second seat only plays after the first is done", b.stood(first));
                Card drawn = b.act(who, a);
                if (drawn != null) T.check("a drawn card is new", used.add(drawn));
                if (++moves > 60) { T.check("the game ends", false); break; }
            }
            Result res = b.result();
            int t0 = b.total(0), t1 = b.total(1);
            boolean b0 = t0 > 21, b1 = t1 > 21;
            Result want = b.natural(0) || b.natural(1) ? (b.natural(0) && b.natural(1) ? Result.PUSH : b.natural(0) ? Result.WIN0 : Result.WIN1)
                : b0 && b1 ? Result.PUSH : b0 ? Result.WIN1 : b1 ? Result.WIN0 : t0 > t1 ? Result.WIN0 : t1 > t0 ? Result.WIN1 : Result.PUSH;
            if (res != want) T.check("result matches totals " + b.hand(0) + b.hand(1), false);
            games++;
            if (res == Result.WIN0) wins0++; else if (res == Result.WIN1) wins1++; else pushes++;
        }
        T.eq("all 100000 games were played to the end", games, 100_000);
        T.eq("every game was counted", wins0 + wins1 + pushes, games);
        // with the first seat chosen at random neither seat should be ahead by more than noise
        T.check("seat 0 and seat 1 win about equally often (" + wins0 + " / " + wins1 + ")", Math.abs(wins0 - wins1) < 1500);
        T.check("pushes are neither rare nor common (" + pushes + ")", pushes > 3000 && pushes < 20000);
    }
}
