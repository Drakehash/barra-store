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

        // pack hash helpers
        check(PackHash.toHex(PackHash.sha1("abc".getBytes())).equals("a9993e364706816aba3e25717850c26c9cd0d89d"), "sha1 of abc");
        check(PackHash.isAuto("auto") && PackHash.isAuto(" AUTO ") && PackHash.isAuto("") && PackHash.isAuto(null) && !PackHash.isAuto("d127ccd39d85422afbe9ed74f57e7387783e6509"), "auto detection");
        check(PackHash.isSha1Hex("D127ccd39d85422afbe9ed74f57e7387783e6509") && !PackHash.isSha1Hex("xyz") && !PackHash.isSha1Hex("d127"), "hex validation");
        byte[] h = PackHash.fromHex("d127ccd39d85422afbe9ed74f57e7387783e6509");
        check(h.length == 20 && (h[0] & 0xff) == 0xd1 && PackHash.toHex(h).equals("d127ccd39d85422afbe9ed74f57e7387783e6509"), "hex round trip");
        boolean threw = false; try { PackHash.fromHex("nope"); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "bad hex rejected");

        // skins catalogue
        check(Skins.ALL.size() == 8, "8 skins");
        check("sword_void".equals(Skins.modelFor(Skins.ALL.get("sword_void"), "NETHERITE_SWORD")) && Skins.modelFor(Skins.ALL.get("sword_void"), "DIAMOND_AXE") == null, "weapon skins fit swords only");
        check("armor_aqua_boots".equals(Skins.modelFor(Skins.ALL.get("armor_aqua"), "IRON_BOOTS")) && Skins.modelFor(Skins.ALL.get("armor_aqua"), "DIAMOND_SWORD") == null, "armour skins fit armour only");
        check("barracosmetics.sword_void".equals(Skins.ALL.get("sword_void").permission()), "skin permission node");
        for (String id : Skins.ALL.keySet()) check(!Catalog.ALL.containsKey(id), "skin id not also a cosmetic: " + id);
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
