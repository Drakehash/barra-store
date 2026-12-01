import dev.barrapvp.cosmetics.core.*;
import java.util.*;

public class CoreHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        check(Catalog.ALL.size() == 20, "20 cosmetics");
        check(Catalog.ofType(Type.KILL).size() == 5 && Catalog.ofType(Type.TRAIL).size() == 6 && Catalog.ofType(Type.TAG).size() == 5 && Catalog.ofType(Type.NAME).size() == 4, "counts per type");

        UUID u = UUID.randomUUID(); Selections s = new Selections();
        Set<String> owned = new HashSet<>(List.of("flame_trail", "heart_trail", "tag_gg"));
        var owns = (java.util.function.Predicate<Catalog.Cosmetic>) c -> owned.contains(c.id());
        check(s.equip(u, "void_implosion", owns) == Selections.Result.NOT_OWNED, "unowned refused");
        check(s.equip(u, "nonsense", owns) == Selections.Result.UNKNOWN, "unknown refused");
        check(s.equip(u, "flame_trail", owns) == Selections.Result.EQUIPPED && s.get(u, Type.TRAIL).id().equals("flame_trail"), "equip trail");
        s.equip(u, "heart_trail", owns);
        check(s.get(u, Type.TRAIL).id().equals("heart_trail"), "one trail at a time (replaces)");
        s.equip(u, "tag_gg", owns);
        check(s.get(u, Type.TAG) != null && s.get(u, Type.TRAIL) != null, "different types coexist");
        check(s.equip(u, "TAG_GG", owns) == Selections.Result.EQUIPPED, "ids are case-insensitive");
        owned.remove("heart_trail");
        check(s.prune(u, owns) == 1 && s.get(u, Type.TRAIL) == null && s.get(u, Type.TAG) != null, "prune drops only what is no longer owned");
        check(s.unequip(u, Type.TAG) && !s.unequip(u, Type.TAG), "unequip");
        s.equip(u, "flame_trail", owns); check(s.clear(u) && s.all(u).isEmpty(), "clear all");

        int[] g = Gradient.colors(5, new int[]{0x000000, 0xFFFFFF});
        check(g[0] == 0 && g[4] == 0xFFFFFF && g[2] == 0x808080, "two-stop gradient endpoints and midpoint");
        int[] g3 = Gradient.colors(5, new int[]{0xFF0000, 0x00FF00, 0xFF0000});
        check(g3[0] == 0xFF0000 && g3[2] == 0x00FF00 && g3[4] == 0xFF0000, "three-stop shimmer goes there and back");
        check(Gradient.colors(1, new int[]{0x123456, 0xFFFFFF})[0] == 0x123456, "single char takes first colour");
        int[] rb = Gradient.colors(6, null); Set<Integer> distinct = new HashSet<>(); for (int c : rb) distinct.add(c);
        check(distinct.size() == 6 && Gradient.colors(0, null).length == 0, "rainbow gives distinct colours; empty ok");
        for (Catalog.Cosmetic c : Catalog.ofType(Type.TAG)) check(c.tagText().startsWith("[") && c.colors().length == 1, "tag data " + c.id());
        check(Type.parse("Trails") == Type.TRAIL && Type.parse("x") == null, "type parsing");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
