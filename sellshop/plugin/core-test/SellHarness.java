import dev.barrapvp.sellshop.core.Basket;
import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.ClickRules;
import dev.barrapvp.sellshop.core.ClickRules.Verdict;
import dev.barrapvp.sellshop.core.Money;
import dev.barrapvp.sellshop.core.PriceBook;
import dev.barrapvp.sellshop.core.Text;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** Run with the path of config.yml as the only argument. Plain Java, no Minecraft classes. */
public class SellHarness {
    static int fails = 0, checks = 0;

    static void check(boolean ok, String what) {
        checks++;
        if (!ok) { fails++; System.out.println("FAIL " + what); }
    }

    static void eq(Object got, Object want, String what) {
        boolean ok = Objects.equals(got, want);
        check(ok, what + (ok ? "" : "  (got " + got + ", wanted " + want + ")"));
    }

    static boolean threw(Runnable r) {
        try { r.run(); return false; } catch (RuntimeException e) { return true; }
    }

    public static void main(String[] args) throws Exception {
        money();
        priceBook();
        basket();
        catalog();
        clicks();
        text();
        config(Path.of(args.length > 0 ? args[0] : "src/main/resources/config.yml"));
        System.out.println(checks + " checks");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }

    // ------------------------------------------------------------------------------------------------ money

    static void money() {
        eq(Money.parse("1.50"), 150L, "parse 1.50");
        eq(Money.parse(1.5), 150L, "parse double 1.5");
        eq(Money.parse(0.55), 55L, "parse double 0.55 (no float drift)");
        eq(Money.parse(5), 500L, "parse integer 5");
        eq(Money.parse(555.55), 55555L, "parse 555.55");
        eq(Money.parse("$1,200"), 120000L, "parse $1,200");
        eq(Money.parse(" 7 "), 700L, "parse with spaces");
        eq(Money.parse("0.005"), 1L, "half a cent rounds up to a cent");
        eq(Money.parse("1000000000"), 100_000_000_000L, "exactly the maximum price");
        eq(Money.parse("1000000000.01"), -1L, "above the maximum price");
        for (Object bad : new Object[]{null, "", "abc", "0", 0, -1, -0.5, "0.004", Double.NaN, Double.POSITIVE_INFINITY, "1e30", "--5", "5 dollars"}) {
            eq(Money.parse(bad), -1L, "bad price rejected: " + bad);
        }

        eq(Money.scale(100, 1.0), 100L, "scale x1");
        eq(Money.scale(100, 0.5), 50L, "scale x0.5");
        eq(Money.scale(33, 1.5), 49L, "scale rounds down (49.5)");
        eq(Money.scale(11, 0.5), 5L, "scale rounds down (5.5)");
        eq(Money.scale(1, 0.5), 0L, "a cent halved is nothing");
        eq(Money.scale(100, 0), 0L, "scale x0");
        eq(Money.scale(100, -2), 0L, "scale negative");
        eq(Money.scale(100, Double.NaN), 0L, "scale NaN");
        eq(Money.scale(100, Double.POSITIVE_INFINITY), 0L, "scale infinity");
        eq(Money.scale(Money.MAX_PRICE_CENTS, 10), Money.MAX_PRICE_CENTS, "scale is capped");
        eq(Money.scale(0, 3), 0L, "scale of nothing");
        for (long c : new long[]{1, 7, 33, 55, 4050, 123456}) {
            for (double m : new double[]{0.1, 0.33, 0.75, 1.0, 1.1, 2.5, 7.77}) {
                long s = Money.scale(c, m);
                check(s <= c * m + 1e-9 && s > c * m - 1.0 - 1e-9, "scale " + c + " x " + m + " is the floor of the exact product");
            }
        }

        eq(Money.format(0, "$"), "$0.00", "format 0");
        eq(Money.format(5, "$"), "$0.05", "format 5 cents");
        eq(Money.format(150, "$"), "$1.50", "format 1.50");
        eq(Money.format(99900, "$"), "$999.00", "format 999");
        eq(Money.format(100000, "$"), "$1,000.00", "format 1,000");
        eq(Money.format(123456, "$"), "$1,234.56", "format 1,234.56");
        eq(Money.format(100_000_000, "$"), "$1,000,000.00", "format 1,000,000");
        eq(Money.format(378000, "$"), "$3,780.00", "format netherite block");
        eq(Money.format(-150, "$"), "-$1.50", "format negative");
        eq(Money.format(150, null), "1.50", "format without a symbol");
        eq(Money.format(150, "EUR "), "EUR 1.50", "format with a word");
        eq(Money.dollars(123456), 1234.56, "dollars for the economy plugin");
        eq(Money.times(55, 64), 3520L, "times");
        check(threw(() -> Money.times(Long.MAX_VALUE, 2)), "overflow is an error, never a wrong number");
    }

    // ------------------------------------------------------------------------------------------------ price book

    static void priceBook() {
        Map<String, Long> base = new LinkedHashMap<>();
        base.put("OAK_LOG", 100L);
        base.put("COAL", 200L);
        base.put("PENNY", 1L);
        base.put("custom:nacre", 6000L);
        PriceBook b = new PriceBook(base, 1.0);
        eq(b.unitCents("OAK_LOG"), 100L, "price of a log");
        eq(b.unitCents("DIRT"), 0L, "unknown item has no price");
        check(b.sellable("COAL") && !b.sellable("DIRT"), "sellable");
        eq(b.unitCents(null), 0L, "null key");
        eq(b.size(), 4, "size");

        PriceBook half = new PriceBook(base, 0.5);
        eq(half.unitCents("OAK_LOG"), 50L, "multiplier 0.5");
        check(!half.sellable("PENNY"), "an item that rounds down to nothing stops being sellable");
        eq(half.size(), 3, "size after the multiplier");
        PriceBook rich = new PriceBook(base, 2.0);
        eq(rich.unitCents("custom:nacre"), 12000L, "multiplier 2 on a custom resource");
        check(threw(() -> new PriceBook(base, 0)), "multiplier 0 refused");
        check(threw(() -> new PriceBook(base, -1)), "negative multiplier refused");
        check(threw(() -> new PriceBook(base, Double.NaN)), "NaN multiplier refused");
        eq(PriceBook.customKey("Nacre"), "custom:nacre", "custom key is lower case");
        eq(new ArrayList<>(b.keys()), List.of("OAK_LOG", "COAL", "PENNY", "custom:nacre"), "keys keep their order");
    }

    // ------------------------------------------------------------------------------------------------ basket

    static void basket() {
        Basket b = new Basket();
        check(b.isEmpty(), "new basket is empty");
        b.add("OAK_LOG", 64, 100);
        b.add("COAL", 10, 200);
        b.add("OAK_LOG", 6, 100);
        b.add("DIRT", 0, 100);
        b.add("DIRT", 5, 0);
        b.add("DIRT", -3, 100);
        eq(b.items(), 80, "items counted, bad adds ignored");
        eq(b.total(), 70L * 100 + 10 * 200, "total");
        List<Basket.Line> s = b.sorted();
        eq(s.size(), 2, "two kinds");
        eq(s.get(0).key(), "OAK_LOG", "most valuable first");
        eq(s.get(0).amount(), 70, "logs merged into one line");
        eq(s.get(0).cents(), 7000L, "logs value");
        Basket tie = new Basket();
        tie.add("B", 1, 100);
        tie.add("A", 1, 100);
        eq(tie.sorted().get(0).key(), "A", "ties by key");
        check(!b.isEmpty(), "basket with items is not empty");
        Basket full = new Basket();
        for (int i = 0; i < 54; i++) full.add("NETHERITE_BLOCK", 64, 378_000);
        eq(full.total(), 54L * 64 * 378_000, "a whole chest of netherite blocks adds up");
    }

    // ------------------------------------------------------------------------------------------------ catalog

    static void catalog() {
        Map<String, Long> base = new LinkedHashMap<>();
        base.put("OAK_LOG", 100L);
        base.put("COAL", 200L);
        base.put("DIAMOND", 4000L);
        base.put("NOT_AN_ITEM", 100L);
        base.put("custom:nacre", 6000L);
        base.put("custom:stone", 5000L);
        PriceBook book = new PriceBook(base, 1.0);
        List<String> items = List.of("STONE", "DIAMOND", "OAK_LOG", "APPLE", "COAL", "BEDROCK", "APPLE");
        List<Catalog.Entry> list = Catalog.build(List.of("custom:nacre", "custom:stone"), List.of("OAK_LOG", "COAL", "DIAMOND", "NOT_AN_ITEM"), items, book);
        List<String> keys = new ArrayList<>();
        for (Catalog.Entry e : list) keys.add(e.key());
        eq(keys, List.of("custom:nacre", "custom:stone", "OAK_LOG", "COAL", "DIAMOND", "APPLE", "BEDROCK", "STONE"),
            "order: custom resources, then the config order, then the rest A to Z, once each");
        check(list.get(0).custom() && !list.get(2).custom(), "custom flag");
        check(list.get(2).sellable() && !list.get(5).sellable(), "sellable flag");
        eq(list.get(4).unitCents(), 4000L, "entry price");
        eq(Catalog.filter(list, Catalog.Filter.ALL).size(), 8, "filter all");
        eq(Catalog.filter(list, Catalog.Filter.SELLABLE).size(), 5, "filter sellable");
        eq(Catalog.filter(list, Catalog.Filter.NOT_SELLABLE).size(), 3, "filter not sellable");
        eq(Catalog.Filter.ALL.next(), Catalog.Filter.SELLABLE, "filter cycle 1");
        eq(Catalog.Filter.SELLABLE.next(), Catalog.Filter.NOT_SELLABLE, "filter cycle 2");
        eq(Catalog.Filter.NOT_SELLABLE.next(), Catalog.Filter.ALL, "filter cycle 3");
        eq(Catalog.pages(0, 45), 1, "empty list has one page");
        eq(Catalog.pages(45, 45), 1, "exactly one page");
        eq(Catalog.pages(46, 45), 2, "one over");
        eq(Catalog.pages(1370, 45), 31, "a whole game of items");
        eq(Catalog.clamp(-3, 5), 0, "clamp low");
        eq(Catalog.clamp(9, 5), 4, "clamp high");
        eq(Catalog.clamp(2, 5), 2, "clamp inside");
        // a priced item the plugin forgot to put in the config order still shows up, and as sellable
        List<Catalog.Entry> loose = Catalog.build(List.of(), List.of(), List.of("OAK_LOG", "DIRT"), book);
        check(loose.get(1).key().equals("OAK_LOG") && loose.get(1).sellable(), "priced items missing from the order list are still sellable");
    }

    // ------------------------------------------------------------------------------------------------ clicks

    static final String[] ACTIONS = {"NOTHING", "PICKUP_ALL", "PICKUP_SOME", "PICKUP_HALF", "PICKUP_ONE", "PLACE_ALL", "PLACE_SOME", "PLACE_ONE",
        "SWAP_WITH_CURSOR", "DROP_ALL_CURSOR", "DROP_ONE_CURSOR", "DROP_ALL_SLOT", "DROP_ONE_SLOT", "MOVE_TO_OTHER_INVENTORY",
        "HOTBAR_MOVE_AND_READD", "HOTBAR_SWAP", "CLONE_STACK", "COLLECT_TO_CURSOR", "UNKNOWN", "PICKUP_FROM_BUNDLE", "PICKUP_ALL_INTO_BUNDLE",
        "PICKUP_SOME_INTO_BUNDLE", "PLACE_FROM_BUNDLE", "PLACE_ALL_INTO_BUNDLE", "PLACE_SOME_INTO_BUNDLE"};
    static final Set<String> TAKE_OUT = Set.of("PICKUP_ALL", "PICKUP_SOME", "PICKUP_HALF", "PICKUP_ONE", "MOVE_TO_OTHER_INVENTORY");
    static final Set<String> CURSOR_IN = Set.of("PLACE_ALL", "PLACE_SOME", "PLACE_ONE", "SWAP_WITH_CURSOR");
    static final Set<String> SWAP_IN = Set.of("HOTBAR_SWAP", "HOTBAR_MOVE_AND_READD");
    static final int AREA = 45;

    static void clicks() {
        boolean[] tf = {true, false};
        for (String a : ACTIONS) {
            for (boolean cursor : tf) for (boolean swap : tf) for (boolean current : tf) {
                String ctx = a + " cursor=" + cursor + " swap=" + swap + " current=" + current;
                // the button row: nothing may ever move there
                for (int slot = AREA; slot < 54; slot++) eq(ClickRules.click(a, true, slot, AREA, cursor, swap, current), Verdict.DENY, "button row " + slot + " " + ctx);
                eq(ClickRules.click(a, true, -1, AREA, cursor, swap, current), Verdict.DENY, "slot -1 " + ctx);
                // the item area
                Verdict top = ClickRules.click(a, true, 7, AREA, cursor, swap, current);
                if (TAKE_OUT.contains(a)) eq(top, Verdict.ALLOW, "taking out is always fine: " + ctx);
                else if (CURSOR_IN.contains(a)) eq(top, cursor ? Verdict.ALLOW : Verdict.REJECT, "placing the cursor stack: " + ctx);
                else if (SWAP_IN.contains(a)) eq(top, swap ? Verdict.ALLOW : Verdict.REJECT, "number key / swap hands: " + ctx);
                else eq(top, Verdict.DENY, "drop, clone, gather, bundles are denied in the chest: " + ctx);
                // the player's own inventory
                Verdict bottom = ClickRules.click(a, false, 60, AREA, cursor, swap, current);
                if (a.equals("COLLECT_TO_CURSOR")) eq(bottom, Verdict.DENY, "double-click gathering is denied: " + ctx);
                else if (a.equals("MOVE_TO_OTHER_INVENTORY")) eq(bottom, current ? Verdict.ALLOW : Verdict.REJECT, "shift-click into the chest: " + ctx);
                else eq(bottom, Verdict.ALLOW, "own inventory is free: " + ctx);
            }
        }
        // the slot just before the buttons is still an item slot, the first button slot is not
        eq(ClickRules.click("PLACE_ALL", true, AREA - 1, AREA, true, true, true), Verdict.ALLOW, "last item slot");
        eq(ClickRules.click("PLACE_ALL", true, AREA, AREA, true, true, true), Verdict.DENY, "first button slot");
        // an action from a future version
        eq(ClickRules.click("SOMETHING_NEW", true, 3, AREA, true, true, true), Verdict.DENY, "unknown action in the chest");
        eq(ClickRules.click("SOMETHING_NEW", false, 60, AREA, true, true, true), Verdict.DENY, "unknown action in the player's inventory");

        // dragging
        eq(ClickRules.drag(List.of(3, 4, 5), 54, AREA, true), Verdict.ALLOW, "drag sellable over item slots");
        eq(ClickRules.drag(List.of(3, 4, 5), 54, AREA, false), Verdict.REJECT, "drag something unsellable over item slots");
        eq(ClickRules.drag(List.of(3, 49), 54, AREA, true), Verdict.DENY, "drag touching a button");
        eq(ClickRules.drag(List.of(AREA), 54, AREA, true), Verdict.DENY, "drag onto the first button slot");
        eq(ClickRules.drag(List.of(60, 61, 70), 54, AREA, false), Verdict.ALLOW, "drag only in the player's inventory");
        eq(ClickRules.drag(List.of(44, 54, 55), 54, AREA, true), Verdict.ALLOW, "drag across the chest and the inventory");
        eq(ClickRules.drag(List.of(44, 54, 55), 54, AREA, false), Verdict.REJECT, "unsellable across the chest and the inventory");
        eq(ClickRules.drag(List.of(-1), 54, AREA, true), Verdict.DENY, "drag onto a negative slot");
        eq(ClickRules.drag(List.of(), 54, AREA, false), Verdict.ALLOW, "drag over nothing");
    }

    static void text() {
        eq(Text.fill("Sold <items> for <total>.", "items", "5", "total", "$3.00"), "Sold 5 for $3.00.", "fill");
        eq(Text.fill("<a><a>", "a", "x"), "xx", "fill every occurrence");
        eq(Text.fill("<a> <b>", "a", "1"), "1 <b>", "a missing value is left alone");
        eq(Text.fill("<a>", "a", "$1,200.00"), "$1,200.00", "a $ in a value is not special");
        eq(Text.fill(null, "a", "1"), "", "null template");
        eq(Text.fill("<a>", "a"), "<a>", "odd number of arguments");
    }

    // ------------------------------------------------------------------------------------------------ the shipped config.yml

    /** A tiny reader for the two-level price sections and the custom items (the file is plain and regular on purpose). */
    static Map<String, Map<String, String>> sections(List<String> lines, String top) {
        Map<String, Map<String, String>> out = new LinkedHashMap<>();
        boolean inTop = false;
        String group = null;
        Pattern entry = Pattern.compile("^( +)([A-Za-z0-9_\\-]+): *(.*)$");
        for (String raw : lines) {
            String line = raw.replaceAll("\\s+#.*$", "");
            if (line.isBlank() || line.trim().startsWith("#")) continue;
            if (!line.startsWith(" ")) { inTop = line.equals(top + ":"); group = null; continue; }
            if (!inTop) continue;
            var m = entry.matcher(line);
            if (!m.matches()) continue;
            int indent = m.group(1).length();
            String k = m.group(2), v = m.group(3).trim();
            if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\"")) v = v.substring(1, v.length() - 1);
            if (indent == 2) {
                group = k;
                if (out.containsKey(group)) throw new IllegalStateException("duplicate group " + k);
                out.put(group, new LinkedHashMap<>());
            } else if (indent == 4 && group != null) {
                if (out.get(group).put(k, v) != null) throw new IllegalStateException("duplicate key " + group + "." + k);
            }
        }
        return out;
    }

    static final String[] TREES = {"OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK"};
    static final String[] FUNGI = {"CRIMSON", "WARPED"};

    static void config(Path file) throws Exception {
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        Map<String, Map<String, String>> prices = sections(lines, "prices");
        eq(new ArrayList<>(prices.keySet()), List.of("woods", "ores"), "the price groups are woods and ores, nothing else");
        Map<String, Long> woods = new LinkedHashMap<>(), ores = new LinkedHashMap<>();
        for (var e : prices.get("woods").entrySet()) woods.put(e.getKey(), Money.parse(e.getValue()));
        for (var e : prices.get("ores").entrySet()) ores.put(e.getKey(), Money.parse(e.getValue()));
        for (var e : woods.entrySet()) check(e.getValue() > 0, "wood price is a valid amount: " + e.getKey());
        for (var e : ores.entrySet()) check(e.getValue() > 0, "ore price is a valid amount: " + e.getKey());
        Set<String> overlap = new HashSet<>(woods.keySet());
        overlap.retainAll(ores.keySet());
        check(overlap.isEmpty(), "no item is in both groups " + overlap);

        // ---- woods: only wood things, all forms of every tree, and no way to make money by crafting
        Pattern woodName = Pattern.compile("^(STRIPPED_)?(OAK|SPRUCE|BIRCH|JUNGLE|ACACIA|DARK_OAK|MANGROVE|CHERRY|PALE_OAK)_(LOG|WOOD)$"
            + "|^(OAK|SPRUCE|BIRCH|JUNGLE|ACACIA|DARK_OAK|MANGROVE|CHERRY|PALE_OAK|CRIMSON|WARPED|BAMBOO)_PLANKS$"
            + "|^(STRIPPED_)?(CRIMSON|WARPED)_(STEM|HYPHAE)$|^(STRIPPED_)?BAMBOO_BLOCK$");
        for (String n : woods.keySet()) check(woodName.matcher(n).matches(), "only woods under woods: " + n);
        int expectedWoods = 0;
        for (String t : TREES) {
            for (String form : new String[]{t + "_LOG", "STRIPPED_" + t + "_LOG", t + "_WOOD", "STRIPPED_" + t + "_WOOD", t + "_PLANKS"}) {
                expectedWoods++;
                check(woods.containsKey(form), "priced: " + form);
            }
            long log = woods.getOrDefault(t + "_LOG", 0L);
            eq(woods.get("STRIPPED_" + t + "_LOG"), log, t + " stripped log = log");
            eq(woods.get(t + "_WOOD"), log, t + " wood = log (4 logs make only 3 wood)");
            eq(woods.get("STRIPPED_" + t + "_WOOD"), log, t + " stripped wood = log");
            eq(woods.getOrDefault(t + "_PLANKS", 0L) * 4, log, t + " 4 planks = 1 log");
        }
        for (String t : FUNGI) {
            for (String form : new String[]{t + "_STEM", "STRIPPED_" + t + "_STEM", t + "_HYPHAE", "STRIPPED_" + t + "_HYPHAE", t + "_PLANKS"}) {
                expectedWoods++;
                check(woods.containsKey(form), "priced: " + form);
            }
            long stem = woods.getOrDefault(t + "_STEM", 0L);
            eq(woods.get("STRIPPED_" + t + "_STEM"), stem, t + " stripped stem = stem");
            eq(woods.get(t + "_HYPHAE"), stem, t + " hyphae = stem");
            eq(woods.get("STRIPPED_" + t + "_HYPHAE"), stem, t + " stripped hyphae = stem");
            eq(woods.getOrDefault(t + "_PLANKS", 0L) * 4, stem, t + " 4 planks = 1 stem");
        }
        for (String f : new String[]{"BAMBOO_BLOCK", "STRIPPED_BAMBOO_BLOCK", "BAMBOO_PLANKS"}) { expectedWoods++; check(woods.containsKey(f), "priced: " + f); }
        eq(woods.get("STRIPPED_BAMBOO_BLOCK"), woods.get("BAMBOO_BLOCK"), "stripped bamboo block = bamboo block");
        eq(woods.getOrDefault("BAMBOO_PLANKS", 0L) * 2, woods.get("BAMBOO_BLOCK"), "2 bamboo planks = 1 bamboo block");
        eq(woods.size(), expectedWoods, "no wood price that isn't expected");
        for (String t : TREES) check(woods.get(t + "_LOG") >= 100 && woods.get(t + "_LOG") <= 200, t + " log is between $1 and $2");

        // ---- ores
        Pattern oreName = Pattern.compile("^(DEEPSLATE_)?(COAL|COPPER|IRON|GOLD|REDSTONE|LAPIS|DIAMOND|EMERALD)_ORE$|^NETHER_(GOLD|QUARTZ)_ORE$|^ANCIENT_DEBRIS$"
            + "|^RAW_(IRON|GOLD|COPPER)(_BLOCK)?$|^(COPPER|IRON|GOLD|NETHERITE)_INGOT$|^(COPPER|IRON|GOLD)_NUGGET$"
            + "|^(COAL|COPPER|IRON|GOLD|REDSTONE|LAPIS|DIAMOND|EMERALD|NETHERITE)_BLOCK$"
            + "|^(COAL|REDSTONE|LAPIS_LAZULI|QUARTZ|AMETHYST_SHARD|DIAMOND|EMERALD|NETHERITE_SCRAP)$");
        for (String n : ores.keySet()) check(oreName.matcher(n).matches(), "only ores under ores: " + n);
        long ingot, block;
        for (String m : new String[]{"COPPER", "IRON", "GOLD", "DIAMOND", "EMERALD", "NETHERITE", "COAL", "REDSTONE", "LAPIS"}) {
            long unit = m.equals("DIAMOND") || m.equals("EMERALD") || m.equals("COAL") || m.equals("REDSTONE") ? ores.get(m)
                : m.equals("LAPIS") ? ores.get("LAPIS_LAZULI") : ores.get(m + "_INGOT");
            eq(ores.get(m + "_BLOCK"), unit * 9, m + " block = 9 of what it is made of");
        }
        for (String m : new String[]{"COPPER", "IRON", "GOLD"}) {
            eq(ores.get("RAW_" + m + "_BLOCK"), ores.get("RAW_" + m) * 9, "raw " + m + " block = 9 raw");
            check(ores.get(m + "_NUGGET") * 9 <= ores.get(m + "_INGOT"), m + " 9 nuggets never beat an ingot");
            check(ores.get("RAW_" + m) < ores.get(m + "_INGOT"), m + " smelting adds value");
            eq(ores.get(m + "_ORE"), ores.get("RAW_" + m), m + " ore block = raw");
            eq(ores.get("DEEPSLATE_" + m + "_ORE"), ores.get(m + "_ORE"), m + " deepslate ore = ore");
        }
        for (String m : new String[]{"COAL", "DIAMOND", "EMERALD", "REDSTONE", "LAPIS"}) {
            long unit = m.equals("LAPIS") ? ores.get("LAPIS_LAZULI") : ores.get(m);
            eq(ores.get(m + "_ORE"), unit, m + " ore block = what a furnace gives");
            eq(ores.get("DEEPSLATE_" + m + "_ORE"), unit, m + " deepslate ore = ore");
        }
        eq(ores.get("NETHER_QUARTZ_ORE"), ores.get("QUARTZ"), "nether quartz ore = quartz");
        check(ores.get("NETHER_GOLD_ORE") <= ores.get("RAW_GOLD"), "nether gold ore is no better than gold ore");
        eq(ores.get("NETHERITE_INGOT"), ores.get("NETHERITE_SCRAP") * 4 + ores.get("GOLD_INGOT") * 4, "netherite ingot = 4 scrap + 4 gold ingots, exactly");
        check(ores.get("ANCIENT_DEBRIS") < ores.get("NETHERITE_SCRAP"), "smelting debris adds value");
        check(ores.get("DIAMOND") > ores.get("EMERALD") && ores.get("EMERALD") > ores.get("GOLD_INGOT") && ores.get("GOLD_INGOT") > ores.get("IRON_INGOT")
            && ores.get("IRON_INGOT") > ores.get("COPPER_INGOT"), "rarity order: diamond > emerald > gold > iron > copper");
        check(ores.get("NETHERITE_INGOT") > ores.get("DIAMOND") * 5, "netherite is far above diamond");
        check(ores.get("COAL") > woods.get("OAK_LOG"), "coal is worth more than a log");

        // ---- the server's own resources
        Map<String, Map<String, String>> custom = sections(lines, "custom-items");
        eq(new ArrayList<>(custom.keySet()), List.of("nacre", "nautilus_stone", "abyssal_ingot", "abyssal_nugget"), "custom resources");
        for (var e : custom.entrySet()) {
            Map<String, String> c = e.getValue();
            for (String f : new String[]{"name", "color", "material", "model", "match-key", "match-value", "price"}) check(c.containsKey(f), e.getKey() + " has " + f);
            check(Money.parse(c.get("price")) > 0, e.getKey() + " price is valid");
            check(c.get("color").matches("#[0-9A-Fa-f]{6}"), e.getKey() + " color is a hex colour");
            check(c.get("match-key").matches("[a-z0-9_.\\-]+:[a-z0-9_.\\-/]+"), e.getKey() + " match-key is a namespaced key");
            check(c.get("model").matches("[a-z0-9_.\\-]+:[a-z0-9_.\\-/]+"), e.getKey() + " model is a namespaced key");
            eq(c.get("match-value"), e.getKey(), e.getKey() + " matches on its own id");
        }
        eq(custom.get("nacre").get("match-key"), "thedepths:item", "Nacre is found by TheDepths' tag");
        eq(custom.get("nautilus_stone").get("match-key"), "thedepths:item", "Nautilus Stone is found by TheDepths' tag");
        eq(custom.get("abyssal_ingot").get("match-key"), "unstablelands:abyssal", "Abyssal ingot is found by UnstableLands' tag");
        eq(custom.get("abyssal_nugget").get("match-key"), "unstablelands:abyssal", "Abyssal nugget is found by UnstableLands' tag");
        eq(custom.get("abyssal_ingot").get("material"), "NETHERITE_INGOT", "Abyssal ingot material");
        eq(custom.get("abyssal_nugget").get("material"), "NETHERITE_SCRAP", "Abyssal nugget material");
        long nacre = Money.parse(custom.get("nacre").get("price")), stone = Money.parse(custom.get("nautilus_stone").get("price"));
        long ai = Money.parse(custom.get("abyssal_ingot").get("price")), an = Money.parse(custom.get("abyssal_nugget").get("price"));
        check(stone < nacre, "smelting a Nautilus Stone into Nacre adds value");
        check(an * 9 <= ai, "9 Abyssal nuggets never beat an Abyssal ingot");
        check(ai > ores.get("NETHERITE_INGOT"), "an Abyssal ingot is worth more than a netherite ingot");
        check(nacre > ores.get("DIAMOND"), "Nacre is worth more than a diamond");

        // ---- the settings this plugin reads exist
        String all = String.join("\n", lines);
        for (String key : new String[]{"sell-on-close:", "price-multiplier:", "currency-symbol:", "worlds:", "allow-creative:", "takeover-command:", "log-sales:", "breakdown-lines:"}) {
            check(all.contains("\n  " + key), "setting " + key);
        }
        check(all.contains("\n    - smp3\n") && all.contains("\n    - the_depths\n"), "SMP worlds are the default worlds");
        check(all.contains("allow-creative: false"), "creative selling is off by default");
        check(!all.contains("${") && !all.contains("@"), "nothing that Maven's resource filtering would touch");
    }
}
