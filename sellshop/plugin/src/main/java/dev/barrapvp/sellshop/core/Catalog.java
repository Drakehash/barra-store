package dev.barrapvp.sellshop.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The price list: every item in the game in a fixed order, which can be filtered, and cut into pages. */
public final class Catalog {
    private Catalog() {}

    public enum Filter {
        ALL, SELLABLE, NOT_SELLABLE;

        public Filter next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** One line of the list. */
    public static final class Entry {
        private final String key;
        private final boolean custom;
        private final long unitCents;

        Entry(String key, boolean custom, long unitCents) {
            this.key = key;
            this.custom = custom;
            this.unitCents = unitCents;
        }

        /** The Minecraft name of the item, or the PriceBook key of a custom resource. */
        public String key() { return key; }
        public boolean custom() { return custom; }
        /** Price of one item in cents, 0 = not sellable. */
        public long unitCents() { return unitCents; }
        public boolean sellable() { return unitCents > 0; }
    }

    /**
     * The order: the server's own resources first, then everything with a price in the order the config lists it (woods, then ores),
     * then every other item A to Z. Each item appears once.
     *
     * @param customKeys    keys of the custom resources, in config order
     * @param sellableOrder keys of the plain items with a price, in config order (those that are not real items on this server are ignored)
     * @param itemNames     the Minecraft names of every item on this server
     */
    public static List<Entry> build(List<String> customKeys, List<String> sellableOrder, Collection<String> itemNames, PriceBook book) {
        List<Entry> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (String k : customKeys) {
            if (used.add(k)) out.add(new Entry(k, true, book.unitCents(k)));
        }
        Set<String> items = new HashSet<>(itemNames);
        for (String k : sellableOrder) {
            if (items.contains(k) && book.sellable(k) && used.add(k)) out.add(new Entry(k, false, book.unitCents(k)));
        }
        List<String> rest = new ArrayList<>();
        for (String n : items) if (!used.contains(n)) rest.add(n);
        Collections.sort(rest);
        for (String n : rest) out.add(new Entry(n, false, book.unitCents(n)));
        return out;
    }

    public static List<Entry> filter(List<Entry> all, Filter f) {
        if (f == Filter.ALL) return all;
        List<Entry> out = new ArrayList<>();
        for (Entry e : all) if (e.sellable() == (f == Filter.SELLABLE)) out.add(e);
        return out;
    }

    /** How many pages for size entries (always at least 1, so an empty list still has a page). */
    public static int pages(int size, int perPage) {
        return Math.max(1, (size + perPage - 1) / perPage);
    }

    /** page forced into 0 .. pages-1. */
    public static int clamp(int page, int pages) {
        return Math.max(0, Math.min(page, pages - 1));
    }
}
