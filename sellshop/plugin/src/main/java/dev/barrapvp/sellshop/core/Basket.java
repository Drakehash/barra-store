package dev.barrapvp.sellshop.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything in the sell chest that has a price: how many items, how much money, and what it is made of (for the SELL button). */
public final class Basket {

    /** All the items of one kind. */
    public static final class Line {
        private final String key;
        private int amount;
        private long cents;

        Line(String key) {
            this.key = key;
        }

        public String key() { return key; }
        public int amount() { return amount; }
        public long cents() { return cents; }
    }

    private final Map<String, Line> lines = new LinkedHashMap<>();
    private long total;
    private int items;

    /** Adds amount items worth unitCents each. Anything that is not a positive amount at a positive price is ignored. */
    public void add(String key, int amount, long unitCents) {
        if (amount <= 0 || unitCents <= 0) return;
        long value = Money.times(unitCents, amount);
        Line line = lines.computeIfAbsent(key, Line::new);
        line.amount = Math.addExact(line.amount, amount);
        line.cents = Math.addExact(line.cents, value);
        total = Math.addExact(total, value);
        items = Math.addExact(items, amount);
    }

    /** Adds amount items that are worth {@code cents} together (a price that is not the same for every item, like the bulk price). */
    public void addValue(String key, int amount, long cents) {
        if (amount <= 0 || cents <= 0) return;
        Line line = lines.computeIfAbsent(key, Line::new);
        line.amount = Math.addExact(line.amount, amount);
        line.cents = Math.addExact(line.cents, cents);
        total = Math.addExact(total, cents);
        items = Math.addExact(items, amount);
    }

    public long total() { return total; }

    /** How many items (not stacks). */
    public int items() { return items; }

    public boolean isEmpty() { return items == 0; }

    /** The kinds of item, the most valuable first (ties by key). */
    public List<Line> sorted() {
        List<Line> out = new ArrayList<>(lines.values());
        out.sort((a, b) -> {
            int c = Long.compare(b.cents, a.cents);
            return c != 0 ? c : a.key.compareTo(b.key);
        });
        return out;
    }
}
