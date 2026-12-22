import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Coin;
import dev.barrapvp.gamble.core.Holdem;
import dev.barrapvp.gamble.core.Holdem.Legal;
import dev.barrapvp.gamble.core.Holdem.Move;
import dev.barrapvp.gamble.core.Impair;
import dev.barrapvp.gamble.core.Ledger;
import dev.barrapvp.gamble.core.PokerMatch;
import dev.barrapvp.gamble.core.Roulette;
import dev.barrapvp.gamble.core.Stake;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** The poker match, the revolver, the coin, amounts, the money ledger and the drink-and-drugs model. */
final class OtherTests {
    private OtherTests() {}

    static void run() {
        match();
        roulette();
        coin();
        stake();
        ledger();
        impair();
    }

    // ------------------------------------------------------------------------------------------------ poker match

    static void play(Holdem h, PokerMatch m, Random rnd) {
        int guard = 0;
        while (!h.finished()) {
            int who = h.toAct();
            Legal l = h.legal(who);
            Move mv = l.raise() && rnd.nextInt(100) < 30 ? Move.raiseTo(l.minRaiseTo() + (long) (rnd.nextDouble() * (l.maxRaiseTo() - l.minRaiseTo() + 1)))
                : l.call() && rnd.nextInt(100) < 85 ? Move.call() : l.check() ? Move.check() : l.fold() ? Move.fold() : Move.call();
            if (mv.kind() == Holdem.Kind.RAISE && mv.to() > l.maxRaiseTo()) mv = Move.raiseTo(l.maxRaiseTo());
            h.act(who, mv);
            m.afterMove();
            if (++guard > 300) throw new IllegalStateException("a hand that never ends");
        }
    }

    static void match() {
        T.section("poker match");
        Random rnd = new Random(99);
        int busts = 0, limits = 0;
        for (int n = 0; n < 4000; n++) {
            long a = 100 + rnd.nextInt(3000), b = 100 + rnd.nextInt(3000), bb = 2 + rnd.nextInt(60);
            int limit = rnd.nextInt(3) == 0 ? 0 : 1 + rnd.nextInt(12);
            PokerMatch m = new PokerMatch(a, b, bb, limit, rnd.nextInt(2), rnd);
            int lastButton = -1, hands = 0;
            while (!m.over()) {
                Holdem h = m.startHand();
                hands++;
                if (lastButton >= 0 && h.button() == lastButton) T.check("the button switches every hand", false);
                lastButton = h.button();
                play(h, m, rnd);
                if (m.chips(0) + m.chips(1) != a + b) { T.check("chips conserved between hands", false); break; }
                if (hands > 1000) { T.check("a match that never ends", false); break; }
            }
            T.eq("hand count", m.handNo(), hands);
            T.eq("all chips are still there", m.chips(0) + m.chips(1), a + b);
            if (m.chips(0) == 0 || m.chips(1) == 0) busts++;
            else { limits++; T.check("a match without a bust ended on the hand limit", limit > 0 && hands == limit); }
            if (limit > 0) T.check("never more hands than the limit", hands <= limit);
            T.throwsIt("no hand after the end", m::startHand);
        }
        T.check("some matches ended in a bust and some on the limit (" + busts + "/" + limits + ")", busts > 100 && limits > 100);

        PokerMatch m = new PokerMatch(1000, 1000, 20, 5, 0, new Random(3));
        T.eq("blinds", m.smallBlind() * 1000 + m.bigBlind(), 10L * 1000 + 20);
        T.eq("a tiny blind has a small blind of at least one", new PokerMatch(10, 10, 1, 0, 0, new Random(1)).smallBlind(), 1L);
        Holdem h = m.startHand();
        T.eq("the first button is seat 0", h.button(), 0);
        T.throwsIt("only one hand at a time", m::startHand);
        T.eq("mid-hand chips count what has been put in", m.chips(0) + m.chips(1), 2000L);
        m.leave(0);
        T.check("leaving ends the match", m.over() && m.leaver() == 0);
        T.eq("the leaver's hand was folded: the other seat took the blinds", m.chips(1), 1010L);
        T.eq("the leaver keeps the rest", m.chips(0), 990L);
        PokerMatch c = new PokerMatch(500, 700, 10, 5, 1, new Random(4));
        T.eq("the first button follows the argument", c.startHand().button(), 1);
        c.hand().act(1, Move.call());
        c.cancel();
        T.check("cancelling returns every chip put in", c.over() && c.chips(0) == 500 && c.chips(1) == 700);
        T.throwsIt("bad buy-in", () -> new PokerMatch(0, 10, 2, 0, 0, new Random(1)));
        T.throwsIt("bad blind", () -> new PokerMatch(10, 10, 0, 0, 0, new Random(1)));
    }

    // ------------------------------------------------------------------------------------------------ revolver

    static void roulette() {
        T.section("roulette");
        // exact odds: every placement of one bullet and every starting chamber
        int firstLoses = 0, cases = 0;
        for (int bullet = 0; bullet < 6; bullet++) for (int pos = 0; pos < 6; pos++) {
            boolean[] ch = new boolean[6];
            ch[bullet] = true;
            Roulette r = Roulette.withChambers(ch, pos, 0);
            while (!r.finished()) r.pull();
            cases++;
            if (r.loser() == 0) firstLoses++;
            T.eq("the loser's opponent is the winner", r.winner(), 1 - r.loser());
            T.check("one bullet ends within six pulls", r.pulls() >= 1 && r.pulls() <= 6);
        }
        T.eq("with one bullet the first player loses in exactly half of the 36 cases", firstLoses * 2, cases);
        // with two bullets the player who starts is worse off: 9 of 15 placements
        int bad = 0, total = 0;
        for (int i = 0; i < 6; i++) for (int j = i + 1; j < 6; j++) for (int pos = 0; pos < 6; pos++) {
            boolean[] ch = new boolean[6];
            ch[i] = ch[j] = true;
            Roulette r = Roulette.withChambers(ch, pos, 0);
            while (!r.finished()) r.pull();
            total++;
            if (r.loser() == 0) bad++;
        }
        T.eq("two bullets: the first player loses 9 times in 15", bad * 15, total * 9);

        boolean[] only3 = new boolean[6];
        only3[3] = true;
        Roulette r = Roulette.withChambers(only3, 2, 1);
        T.eq("seat 1 starts", r.actor(), 1);
        T.eq("position", r.position(), 2);
        T.check("chambers start unspent", !r.spent(2) && !r.wasLoaded(3));
        T.eq("a bullet is waiting", r.bulletsLeft(), 1);
        T.check("an empty chamber: click", !r.pull());
        T.eq("the turn passes", r.actor(), 0);
        T.eq("the cylinder turns", r.position(), 3);
        T.check("the empty chamber is spent but was not loaded", r.spent(2) && !r.wasLoaded(2));
        T.check("the next one is loaded", r.pull());
        T.check("the game ends", r.finished() && r.loser() == 0 && r.winner() == 1 && r.actor() == -1);
        T.check("the loaded chamber shows once fired", r.wasLoaded(3));
        T.eq("no bullets left", r.bulletsLeft(), 0);
        T.eq("two pulls", r.pulls(), 2);
        T.throwsIt("no pull after the end", r::pull);
        T.throwsIt("no bullets", () -> new Roulette(0, 0, new Random(1)));
        T.throwsIt("six bullets", () -> new Roulette(6, 0, new Random(1)));
        T.throwsIt("bad first seat", () -> new Roulette(1, 2, new Random(1)));
        // random games: the bullet count is right and every game ends
        Random rnd = new Random(5);
        int[] firstLost = new int[6];
        for (int n = 0; n < 60_000; n++) {
            int bullets = 1 + n % 5;
            Roulette g = new Roulette(bullets, rnd.nextInt(2), rnd);
            T.check("the bullets are in the cylinder", g.bulletsLeft() == bullets);
            int first = g.actor();
            while (!g.finished()) g.pull();
            if (g.loser() == first) firstLost[bullets]++;
            if (g.pulls() > 6 - bullets + 1) T.check("a bullet is always found in time", false);
        }
        // the first seat is chosen at random in this test, so each seat loses about half the games with one bullet
        T.check("with one bullet and a random starter: 50% (" + firstLost[1] + " of 12000)", Math.abs(firstLost[1] - 6000) < 300);
    }

    // ------------------------------------------------------------------------------------------------ coin

    static void coin() {
        T.section("coin");
        Random rnd = new Random(8);
        int heads = 0;
        for (int i = 0; i < 1_000_000; i++) if (Coin.heads(rnd)) heads++;
        T.check("a fair coin (" + heads + " heads in a million)", Math.abs(heads - 500_000) < 3000);
    }

    // ------------------------------------------------------------------------------------------------ amounts

    static void stake() {
        T.section("stake amounts");
        Object[][] cases = {
            {"500", 50_000L}, {"1,500", 150_000L}, {"$2.5k", 250_000L}, {"1.5m", 150_000_000L}, {"2b", 200_000_000_000L}, {"0.5", 50L}, {"10.25", 1025L},
            {" 100 ", 10_000L}, {"1_000", 100_000L}, {"1K", 100_000L}, {".5", 50L}, {"5.", 500L}, {"$ 5", -1L}, {"0", -1L}, {"-5", -1L}, {"", -1L}, {"abc", -1L},
            {"1e5", -1L}, {"0.001", -1L}, {"1.005", -1L}, {"k", -1L}, {".", -1L}, {"1.2.3", -1L}, {"99999999999999999999", -1L}, {"5kk", -1L}, {null, -1L}, {"all", -1L}, {"+5", -1L}};
        for (Object[] c : cases) T.eq("stake \"" + c[0] + "\"", Stake.parse((String) c[0]), c[1]);
    }

    // ------------------------------------------------------------------------------------------------ ledger

    static void ledger() {
        T.section("ledger");
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        Ledger l = new Ledger();
        T.check("empty", l.empty() && l.owedTo(a) == 0 && !l.holding("g1"));
        l.hold("g1", a, 500);
        l.hold("g1", b, 500);
        l.hold("g2", a, 200);
        T.eq("held for a", l.heldFor("g1", a), 500L);
        T.eq("held total", l.heldTotal("g1"), 1000L);
        T.check("holding", l.holding("g1") && l.holding("g2"));
        T.throwsIt("zero hold", () -> l.hold("g3", a, 0));
        Map<UUID, Long> rel = l.release("g1");
        T.eq("released", rel.get(a) + rel.get(b), 1000L);
        T.check("forgotten", !l.holding("g1") && l.heldFor("g1", a) == 0);
        T.eq("releasing twice gives nothing", l.release("g1").size(), 0);
        l.owe(a, 700);
        l.owe(a, 50);
        l.owe(b, 0);
        T.eq("owed", l.owedTo(a), 750L);
        T.eq("zero is nothing", l.owedTo(b), 0L);
        l.paid(a, 700);
        T.eq("part paid", l.owedTo(a), 50L);
        l.paid(a, 50);
        T.check("fully paid is forgotten", l.owedTo(a) == 0 && l.owedAll().isEmpty());
        l.paid(a, 10);
        T.eq("overpaying never goes negative", l.owedTo(a), 0L);
        Ledger saved = Ledger.fromLines(l.toLines(), null);
        T.eq("a round trip keeps g2", saved.heldFor("g2", a), 200L);
        l.owe(b, 123);
        l.hold("g9", b, 77);
        List<String> lines = l.toLines();
        Ledger back = Ledger.fromLines(lines, null);
        T.eq("round trip owed", back.owedTo(b), 123L);
        T.eq("round trip held", back.heldFor("g9", b), 77L);
        T.eq("round trip lines", back.toLines(), lines);
        long moved = back.recover();
        T.eq("a crash turns every stake held into money owed", moved, 277L);
        T.check("nothing is held after recovery", !back.holding("g9") && !back.holding("g2"));
        T.eq("owed after recovery: a", back.owedTo(a), 200L);
        T.eq("owed after recovery: b", back.owedTo(b), 200L);
        List<String> junk = new ArrayList<>(List.of("", "garbage", "H|g|not-a-uuid|5", "H||" + a + "|5", "O|" + a + "|-5", "O|" + a + "|abc", "H|g|" + a + "|5|extra", "O|" + a + "|9"));
        int[] skipped = new int[1];
        Ledger g = Ledger.fromLines(junk, skipped);
        T.eq("junk lines skipped", skipped[0], 6);
        T.eq("the good line was kept", g.owedTo(a), 9L);
        Ledger over = new Ledger();
        over.owe(a, Long.MAX_VALUE);
        T.throwsIt("overflow is an error and not a wrong number", () -> over.owe(a, 1));
    }

    // ------------------------------------------------------------------------------------------------ drink and drugs

    static double[] lv(double alc, double coke, double glow, double soul, double chorus, double siren) { return new double[]{alc, coke, glow, soul, chorus, siren}; }

    static void impair() {
        T.section("impairment");
        Impair.Profile sober = Impair.of(lv(0, 0, 0, 0, 0, 0));
        T.check("nothing in the blood is sober", sober.sober() && sober.score() == 0 && Impair.label(sober).equals("sober") && Impair.substances(sober).isEmpty());
        T.check("a null array is sober", Impair.of(null).sober());
        T.check("a short array is fine", Impair.of(new double[]{1.0}).clumsy() > 0);
        T.check("NaN and negative levels count as nothing", Impair.of(lv(Double.NaN, -3, Double.NEGATIVE_INFINITY, 0, 0, 0)).sober());
        T.check("a trace below 0.15 is gone", Impair.of(lv(0.14, 0, 0, 0, 0, 0)).sober());
        Impair.Profile one = Impair.of(lv(1, 0, 0, 0, 0, 0));
        T.check("a bottle makes the hands slip most", one.clumsy() > one.blur() && one.blur() > one.rush());
        T.eq("a bottle: substance named", Impair.substances(one), "Alcohol");
        Impair.Profile glow = Impair.of(lv(0, 0, 1, 0, 0, 0));
        T.check("glow spore is mostly blur", glow.blur() > glow.clumsy() && glow.blur() > glow.rush());
        Impair.Profile coke = Impair.of(lv(0, 1, 0, 0, 0, 0));
        T.check("cocaine is mostly rush", coke.rush() > coke.clumsy() && coke.rush() > coke.blur());
        Impair.Profile smoke = Impair.of(lv(0, 0, 0, 1, 0, 0));
        T.check("soul smoke slows you most", smoke.rush() > smoke.clumsy());
        T.eq("two substances named", Impair.substances(Impair.of(lv(1, 0, 1, 0, 0, 0))), "Alcohol, Glow Spore");
        // more of anything is never better
        Random rnd = new Random(12);
        for (int n = 0; n < 5000; n++) {
            double[] x = new double[6];
            for (int i = 0; i < 6; i++) x[i] = rnd.nextInt(3) == 0 ? 0 : rnd.nextDouble() * 4;
            Impair.Profile p = Impair.of(x);
            T.check("channels stay within 0..1", p.clumsy() >= 0 && p.clumsy() <= 1 && p.blur() >= 0 && p.blur() <= 1 && p.rush() >= 0 && p.rush() <= 1);
            int k = rnd.nextInt(6);
            double[] y = x.clone();
            y[k] += rnd.nextDouble() * 2;
            Impair.Profile q = Impair.of(y);
            T.check("more of a substance never helps", q.clumsy() >= p.clumsy() - 1e-12 && q.blur() >= p.blur() - 1e-12 && q.rush() >= p.rush() - 1e-12);
        }
        T.check("huge levels are capped", Impair.of(lv(1e9, 0, 0, 0, 0, 0)).clumsy() <= 1);
        T.eq("labels: a little off", Impair.label(Impair.of(lv(0.5, 0, 0, 0, 0, 0))), "a little off");
        T.eq("labels: impaired", Impair.label(Impair.of(lv(1.5, 0, 0, 0, 0, 0))), "impaired");
        T.eq("labels: barely upright", Impair.label(Impair.of(lv(4, 0, 2, 0, 0, 0))), "barely upright");

        // the three effects
        T.eq("fumble chance scales with the maximum", Impair.fumbleChance(one, 0.35), one.clumsy() * 0.35);
        T.eq("a maximum of zero turns fumbling off", Impair.fumbleChance(one, 0), 0.0);
        T.check("a maximum over 1 is capped", Impair.fumbleChance(Impair.of(lv(6, 0, 0, 0, 0, 0)), 5) <= 1);
        T.eq("misread chance", Impair.misreadChance(glow, 0.6), glow.blur() * 0.6);
        T.eq("sober has the full time", Impair.seconds(30, sober, 0.65, 8), 30);
        T.check("the head loses time", Impair.seconds(30, coke, 0.65, 8) < 30);
        T.eq("never less than the minimum", Impair.seconds(30, Impair.of(lv(6, 6, 6, 6, 6, 6)), 1.0, 8), 8);
        T.eq("a base shorter than the minimum is kept", Impair.seconds(5, Impair.of(lv(6, 6, 6, 6, 6, 6)), 1.0, 8), 5);
        T.eq("a loss of zero keeps the time", Impair.seconds(30, Impair.of(lv(6, 6, 6, 6, 6, 6)), 0, 8), 30);

        // misreading cards
        Card ace = Card.parse("As");
        T.eq("a clear head sees the true card", Impair.perceive(ace, 1, 2, 3, 0), ace);
        int changed = 0, same = 0, rankSame = 0, suitSwapped = 0;
        for (int slot = 0; slot < 52; slot++) {
            Card real = Card.ofIndex(slot);
            Card seen = Impair.perceive(real, 77, 1234, slot, 1.0);
            if (!seen.equals(real)) changed++; else same++;
            if (seen.rank() == real.rank()) rankSame++;
            if (seen.suit() != real.suit()) { suitSwapped++; T.check("only the same colour is confused", seen.red() == real.red()); }
            T.check("the misread rank is 1-3 away", Math.abs(seen.rank() - real.rank()) <= 3 || Math.abs(seen.rank() - real.rank()) >= 10);
            T.eq("the same card is always misread the same way", Impair.perceive(real, 77, 1234, slot, 1.0), seen);
        }
        T.eq("at full blur every card is misread", changed, 52);
        T.eq("and the rank is always different", rankSame, 0);
        T.check("some suits were swapped (" + suitSwapped + ")", suitSwapped > 10 && suitSwapped < 42);
        // the misread set only shrinks as the blur fades
        int prev = 52;
        for (double chance = 1.0; chance >= 0; chance -= 0.05) {
            int n = 0;
            for (int slot = 0; slot < 52; slot++) if (!Impair.perceive(Card.ofIndex(slot), 9, 8, slot, chance).equals(Card.ofIndex(slot))) n++;
            T.check("a clearer head misreads no more cards (" + n + " <= " + prev + ")", n <= prev);
            prev = n;
        }
        // a card that is misread at a low chance is misread the same way at a high one
        for (int slot = 0; slot < 52; slot++) {
            Card low = Impair.perceive(Card.ofIndex(slot), 5, 6, slot, 0.3);
            if (!low.equals(Card.ofIndex(slot))) T.eq("the same wrong card at any blur", Impair.perceive(Card.ofIndex(slot), 5, 6, slot, 0.9), low);
        }
        // the share of misread cards follows the chance
        int hits = 0;
        for (int g = 0; g < 2000; g++) for (int slot = 0; slot < 52; slot++) if (!Impair.perceive(Card.ofIndex(slot), g, 42, slot, 0.25).equals(Card.ofIndex(slot))) hits++;
        T.check("a 25% blur misreads about a quarter of the cards (" + hits + " of 104000)", Math.abs(hits - 26000) < 800);
        // different viewers see different mistakes, a different game a different one
        int differ = 0;
        for (int slot = 0; slot < 52; slot++) if (!Impair.perceive(Card.ofIndex(slot), 1, 10, slot, 1.0).equals(Impair.perceive(Card.ofIndex(slot), 1, 11, slot, 1.0))) differ++;
        T.check("two viewers do not share their mistakes (" + differ + ")", differ > 20);
        int differGame = 0;
        for (int slot = 0; slot < 52; slot++) if (!Impair.perceive(Card.ofIndex(slot), 1, 10, slot, 1.0).equals(Impair.perceive(Card.ofIndex(slot), 2, 10, slot, 1.0))) differGame++;
        T.check("a new game has new mistakes (" + differGame + ")", differGame > 20);
    }
}
