import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Deck;
import dev.barrapvp.gamble.core.Hands;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** Cards, the deck and the poker hand evaluator (checked against every possible five-card hand). */
final class CardTests {
    private CardTests() {}

    static List<Card> hand(String codes) {
        List<Card> out = new ArrayList<>();
        for (String c : T.cards(codes)) out.add(Card.parse(c));
        return out;
    }

    static long s(String codes) { return Hands.best(hand(codes)); }

    static void run() {
        T.section("cards");
        Set<String> codes = new HashSet<>();
        for (int i = 0; i < 52; i++) {
            Card c = Card.ofIndex(i);
            T.eq("index round trip " + i, c.index(), i);
            T.eq("code round trip " + c.code(), Card.parse(c.code()), c);
            codes.add(c.code());
            T.check("red matches suit " + c.code(), c.red() == (c.suit() == Card.HEARTS || c.suit() == Card.DIAMONDS));
            T.check("model name is unique-looking " + c.modelName(), c.modelName().equals("card_" + c.rank() + "_" + c.suit()));
        }
        T.eq("52 different codes", codes.size(), 52);
        T.eq("ace of spades", Card.parse("As").fullName(), "Ace of Spades");
        T.eq("ten of diamonds label", Card.parse("Td").rankLabel(), "10");
        T.eq("king label", Card.parse("Kh").rankLabel(), "K");
        T.eq("suit symbol", Card.parse("2c").suitSymbol(), "\u2663");
        T.throwsIt("rank 1", () -> new Card(1, 0));
        T.throwsIt("rank 15", () -> new Card(15, 0));
        T.throwsIt("suit 4", () -> new Card(2, 4));
        T.throwsIt("bad code", () -> Card.parse("1s"));
        T.throwsIt("bad code length", () -> Card.parse("Aso"));
        T.throwsIt("bad index", () -> Card.ofIndex(52));
        T.eq("same colour suit of clubs", Card.sameColourSuit(Card.CLUBS), Card.SPADES);
        T.eq("same colour suit of hearts", Card.sameColourSuit(Card.HEARTS), Card.DIAMONDS);
        for (int su = 0; su < 4; su++) {
            T.check("same colour suit is another suit " + su, Card.sameColourSuit(su) != su);
            T.eq("same colour suit is its own partner " + su, Card.sameColourSuit(Card.sameColourSuit(su)), su);
            T.eq("partner has the same colour " + su, new Card(2, Card.sameColourSuit(su)).red(), new Card(2, su).red());
        }

        T.section("deck");
        Deck d = new Deck(new Random(7));
        Set<Card> seen = new HashSet<>();
        for (int i = 0; i < 52; i++) { T.eq("left " + i, d.left(), 52 - i); T.check("no card twice", seen.add(d.deal())); }
        T.eq("52 cards dealt", seen.size(), 52);
        T.throwsIt("empty deck", d::deal);
        List<Card> a = new Deck(new Random(5)).order(), b = new Deck(new Random(5)).order(), c2 = new Deck(new Random(6)).order();
        T.eq("the same seed shuffles the same", a, b);
        T.check("another seed shuffles differently", !a.equals(c2));
        Deck arranged = new Deck(hand("As Kd 7h"));
        T.eq("arranged first", arranged.deal(), Card.parse("As"));
        T.eq("arranged second", arranged.deal(), Card.parse("Kd"));
        T.eq("arranged third", arranged.deal(), Card.parse("7h"));
        T.eq("arranged deck still has 52", new Deck(hand("As Kd 7h")).order().size(), 52);
        T.throwsIt("a card twice in an arranged deck", () -> new Deck(hand("As As")));
        // every position gets every card over many shuffles (the shuffle is not stuck)
        int[][] first = new int[52][1];
        Random r = new Random(11);
        for (int i = 0; i < 52 * 400; i++) first[new Deck(r).order().get(0).index()][0]++;
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int[] f : first) { lo = Math.min(lo, f[0]); hi = Math.max(hi, f[0]); }
        T.check("the top card is spread evenly (" + lo + ".." + hi + " of about 400)", lo > 300 && hi < 500);

        T.section("hands: categories");
        T.eq("royal flush", Hands.category(s("As Ks Qs Js Ts")), Hands.STRAIGHT_FLUSH);
        T.eq("royal flush described", Hands.describe(s("As Ks Qs Js Ts")), "Royal Flush");
        T.eq("straight flush described", Hands.describe(s("9h 8h 7h 6h 5h")), "Straight Flush, Nine high");
        T.eq("wheel straight flush", Hands.describe(s("5d 4d 3d 2d Ad")), "Straight Flush, Five high");
        T.eq("four of a kind", Hands.describe(s("9s 9h 9d 9c 2s")), "Four of a Kind, Nines");
        T.eq("full house", Hands.describe(s("Ks Kh Kd 4c 4s")), "Full House, Kings over Fours");
        T.eq("flush", Hands.describe(s("As 9s 7s 4s 2s")), "Flush, Ace high");
        T.eq("straight", Hands.describe(s("Td 9h 8s 7c 6d")), "Straight, Ten high");
        T.eq("wheel", Hands.describe(s("5d 4h 3s 2c Ad")), "Straight, Five high");
        T.eq("broadway", Hands.describe(s("Ad Kh Qs Jc Td")), "Straight, Ace high");
        T.eq("trips", Hands.describe(s("7s 7h 7d Kc 2s")), "Three of a Kind, Sevens");
        T.eq("two pair", Hands.describe(s("As Ah 8d 8c 2s")), "Two Pair, Aces and Eights");
        T.eq("pair", Hands.describe(s("Qs Qh 9d 5c 2s")), "Pair of Queens");
        T.eq("high card", Hands.describe(s("As Qh 9d 5c 2s")), "High Card, Ace");
        T.eq("no wrap-around straight (Q K A 2 3)", Hands.category(s("Qs Kh Ad 2c 3s")), Hands.HIGH_CARD);
        T.eq("no wrap-around straight (K A 2 3 4)", Hands.category(s("Ks Ah 2d 3c 4s")), Hands.HIGH_CARD);

        T.section("hands: order");
        String[] ladder = {
            "Ks Qh 9d 5c 2s", "As Qh 9d 5c 2s", "As Qh 9d 6c 2s", "2s 2h 9d 5c 3s", "3s 3h 9d 5c 2s", "3s 3h Kd 5c 2s", "As Ah 8d 8c 2s", "As Ah 8d 8c 3s",
            "2s 2h 2d 9c 3s", "3s 3h 3d 4c 2s", "Ad 2h 3s 4c 5d", "2d 3h 4s 5c 6d", "Td 9h 8s 7c 6d", "Ad Kh Qs Jc Td",
            "7s 5s 4s 3s 2s", "8s 5s 4s 3s 2s", "As 5s 4s 3s 2h".replace("2h", "9s"), "2s 2h 2d 3c 3s", "3s 3h 3d 2c 2s", "3s 3h 3d 4c 4s",
            "2s 2h 2d 2c 3s", "2s 2h 2d 2c Ks", "3s 3h 3d 3c 2s", "5d 4d 3d 2d Ad", "6d 5d 4d 3d 2d", "As Ks Qs Js Ts"};
        for (int i = 0; i + 1 < ladder.length; i++) T.check("order " + ladder[i] + " < " + ladder[i + 1], s(ladder[i]) < s(ladder[i + 1]));
        T.check("same hand, different suits tie", s("As Kd 9h 5c 2s") == s("Ac Kh 9d 5s 2c"));
        T.check("wheel loses to the six-high straight", s("5d 4h 3s 2c Ad") < s("6d 5h 4s 3c 2d"));
        T.check("best five of seven uses the board", s("As Ks Qs Js Ts 2h 3d") == s("As Ks Qs Js Ts 9h 8d"));
        T.check("seven cards: a flush beats the three aces in the same seven", Hands.category(s("As 9s 7s 4s 2s Ah Ad")) == Hands.FLUSH);
        T.check("seven cards: a flush beats two pair in the same seven", Hands.category(s("As 9s 7s 4s 2s Ah 9d")) == Hands.FLUSH);
        T.check("kicker decides pairs", s("As Ah Kd 5c 2s") > s("As Ah Qd 5c 2s"));
        T.check("second kicker decides pairs", s("As Ah Kd 9c 2s") > s("As Ah Kd 8c 7s"));
        T.check("six cards work", Hands.category(s("As Ks Qs Js Ts 2h")) == Hands.STRAIGHT_FLUSH);
        T.throwsIt("four cards", () -> Hands.best(hand("As Ks Qs Js")));
        T.throwsIt("eight cards", () -> Hands.best(hand("As Ks Qs Js Ts 2h 3d 4c")));

        T.section("hands: every five-card hand");
        // all 2,598,960 five-card hands, counted by category, against the known exact numbers
        long[] counts = new long[9];
        long royal = 0;
        Card[] all = new Card[52];
        for (int i = 0; i < 52; i++) all[i] = Card.ofIndex(i);
        for (int i = 0; i < 52; i++) for (int j = i + 1; j < 52; j++) for (int k = j + 1; k < 52; k++) for (int l = k + 1; l < 52; l++) for (int m = l + 1; m < 52; m++) {
            long st = Hands.strength5(all[i], all[j], all[k], all[l], all[m]);
            counts[Hands.category(st)]++;
            if (Hands.category(st) == Hands.STRAIGHT_FLUSH && ((st >> 16) & 0xF) == 14) royal++;
        }
        long[] expect = {1_302_540, 1_098_240, 123_552, 54_912, 10_200, 5_108, 3_744, 624, 40};
        for (int c = 0; c < 9; c++) T.eq("number of " + Hands.categoryName(c) + " hands", counts[c], expect[c]);
        T.eq("royal flushes", royal, 4L);

        T.section("hands: against a second evaluator");
        Random rnd = new Random(2026);
        int disagreements = 0;
        for (int n = 0; n < 60_000; n++) {
            List<Card> deck = new Deck(rnd).order();
            List<Card> h1 = new ArrayList<>(deck.subList(0, 7)), h2 = new ArrayList<>(deck.subList(7, 14));
            // give both hands the same five community cards, as at a table
            for (int i = 2; i < 7; i++) h2.set(i, h1.get(i));
            if (new HashSet<>(h2).size() < 7) continue;
            int want = Integer.signum(Reference.compare(h1, h2)), got = Long.compare(Hands.best(h1), Hands.best(h2));
            if (want != Integer.signum(got)) disagreements++;
        }
        T.eq("random pairs of seven-card hands ranked the same by both evaluators", disagreements, 0);
    }
}
