import dev.barrapvp.bounty.core.BountyBook;
import java.util.*;

public class BountyHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] x) {
        BountyBook b = new BountyBook();
        UUID a = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();
        check(b.add(a, "Alex", 500) == 500 && b.add(a, "Alex", 250) == 750, "bounties stack");
        b.add(c, "Cara", 2000); b.add(d, "Dan", 750);
        check(b.top(5).equals(List.of(c, a, d)), "top sorted high to low, ties by name");
        check(b.top(1).equals(List.of(c)) && b.top(10).size() == 3, "top limit");
        check(b.claim(c) == 2000 && b.get(c) == 0 && b.claim(c) == 0, "claim pays once then clears");
        check(b.top(5).equals(List.of(a, d)), "claimed bounty leaves the board");
        check(BountyBook.format(950).equals("950") && BountyBook.format(1500).equals("1.5k") && BountyBook.format(12000).equals("12k")
            && BountyBook.format(2_500_000).equals("2.5m") && BountyBook.format(999_999).equals("999.9k"), "money format");
        check(BountyBook.parse("1.5k") == 1500 && BountyBook.parse("2m") == 2_000_000 && BountyBook.parse("$1,000") == 1000
            && BountyBook.parse("250") == 250, "money parse");
        check(BountyBook.parse("-5") == -1 && BountyBook.parse("abc") == -1 && BountyBook.parse("0") == -1 && BountyBook.parse("NaN") == -1
            && BountyBook.parse("Infinity") == -1, "bad amounts rejected");
        boolean threw = false; try { b.add(a, "Alex", -1); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "negative add refused");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
