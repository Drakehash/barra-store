import dev.barrapvp.gamble.core.Card;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** A second, differently written poker evaluator (it works on lists, not on counts): used only to check the real one. */
final class Reference {
    private Reference() {}

    /** The best five of the cards as a list: category, then the tie-break ranks. */
    static List<Integer> best(List<Card> cards) {
        List<Integer> best = null;
        int n = cards.size();
        for (int mask = 0; mask < (1 << n); mask++) {
            if (Integer.bitCount(mask) != 5) continue;
            List<Card> five = new ArrayList<>();
            for (int i = 0; i < n; i++) if ((mask & (1 << i)) != 0) five.add(cards.get(i));
            List<Integer> v = value(five);
            if (best == null || cmp(v, best) > 0) best = v;
        }
        return best;
    }

    static int compare(List<Card> a, List<Card> b) { return cmp(best(a), best(b)); }

    static int cmp(List<Integer> a, List<Integer> b) {
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) if (!a.get(i).equals(b.get(i))) return Integer.compare(a.get(i), b.get(i));
        return Integer.compare(a.size(), b.size());
    }

    static List<Integer> value(List<Card> five) {
        TreeMap<Integer, Integer> counts = new TreeMap<>(Comparator.reverseOrder());
        Set<Integer> suits = new HashSet<>();
        for (Card c : five) { counts.merge(c.rank(), 1, Integer::sum); suits.add(c.suit()); }
        boolean flush = suits.size() == 1;
        List<Integer> distinct = new ArrayList<>(counts.keySet());
        int top = 0;
        if (distinct.size() == 5) {
            if (distinct.get(0) - distinct.get(4) == 4) top = distinct.get(0);
            else if (distinct.equals(List.of(14, 5, 4, 3, 2))) top = 5;
        }
        // ranks ordered by (how many, which rank) the biggest first
        List<Integer> ordered = new ArrayList<>(counts.keySet());
        ordered.sort((x, y) -> counts.get(x) != counts.get(y).intValue() ? Integer.compare(counts.get(y), counts.get(x)) : Integer.compare(y, x));
        List<Integer> shape = new ArrayList<>();
        for (int r : ordered) shape.add(counts.get(r));
        List<Integer> out = new ArrayList<>();
        int cat;
        if (top > 0 && flush) { cat = 8; out.add(cat); out.add(top); return out; }
        else if (shape.equals(List.of(4, 1))) cat = 7;
        else if (shape.equals(List.of(3, 2))) cat = 6;
        else if (flush) cat = 5;
        else if (top > 0) { out.add(4); out.add(top); return out; }
        else if (shape.equals(List.of(3, 1, 1))) cat = 3;
        else if (shape.equals(List.of(2, 2, 1))) cat = 2;
        else if (shape.equals(List.of(2, 1, 1, 1))) cat = 1;
        else cat = 0;
        out.add(cat);
        out.addAll(ordered);
        return out;
    }
}
