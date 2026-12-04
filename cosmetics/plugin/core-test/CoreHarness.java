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

        // chat tag + name style pieces
        Catalog.Cosmetic legend = Catalog.ALL.get("tag_legend"), aqua = Catalog.ALL.get("name_aqua"), rainbow = Catalog.ALL.get("name_rainbow");
        var tagSeg = NameFormat.tag(legend);
        check(tagSeg.size() == 1 && tagSeg.get(0).text().equals("[Legend] ") && tagSeg.get(0).rgb() == 0xFFAA00, "tag piece is '[Legend] ' in its colour");
        check(NameFormat.tag(null).isEmpty() && NameFormat.tag(aqua).isEmpty(), "no tag piece without a tag (a name style is not a tag)");
        var nameSeg = NameFormat.styledName("CromHaz", aqua);
        check(nameSeg.size() == 7 && nameSeg.get(0).rgb() == 0x00FFFF && nameSeg.get(6).rgb() == 0x0066FF && NameFormat.plain(nameSeg).equals("CromHaz"), "gradient name is one piece per letter, first and last colours right");
        check(NameFormat.styledName("CromHaz", null).isEmpty() && NameFormat.styledName("CromHaz", legend).isEmpty() && NameFormat.styledName("", aqua).isEmpty(), "no name pieces without a name style");
        check(NameFormat.styledName("A", rainbow).size() == 1, "single letter name works with the rainbow");
        check(NameFormat.styledName("a\uD83D\uDE00b", aqua).size() == 3, "an emoji in a name is one piece, not split");
        check(NameFormat.plain(NameFormat.full("CromHaz", legend, null)).equals("[Legend] CromHaz") && !NameFormat.full("CromHaz", legend, null).get(1).coloured(), "tag only: tag then the plain name");
        check(NameFormat.plain(NameFormat.full("CromHaz", legend, aqua)).equals("[Legend] CromHaz") && NameFormat.full("CromHaz", legend, aqua).size() == 8, "tag and style together");
        check(NameFormat.plain(NameFormat.full("CromHaz", null, null)).equals("CromHaz"), "nothing equipped: just the name");
        check(NameFormat.legacy(NameFormat.tag(legend)).equals("\u00a7x\u00a7f\u00a7f\u00a7a\u00a7a\u00a70\u00a70[Legend] \u00a7r"), "legacy colour codes for a tag (hex form, ends with a reset)");
        check(NameFormat.legacy(NameFormat.full("Bob", legend, null)).endsWith("\u00a7rBob"), "plain name after a tag gets a reset in front of it");
        check(NameFormat.legacy(NameFormat.full("Bob", null, null)).equals("Bob"), "no colour codes when nothing is coloured");

        // chat settings
        check(ChatMode.parse(null) == ChatMode.REPLACE && ChatMode.parse(" ") == ChatMode.REPLACE && ChatMode.parse("Replace") == ChatMode.REPLACE, "chat mode defaults to replace");
        check(ChatMode.parse("wrap") == ChatMode.WRAP && ChatMode.parse("OFF") == ChatMode.OFF && ChatMode.parse("false") == ChatMode.OFF, "chat mode wrap and off");
        check(ChatMode.parse("banana") == null, "unknown chat mode is reported, not guessed");
        var def = ChatFormat.parse(ChatFormat.DEFAULT);
        check(def.size() == 4 && def.get(0).kind() == ChatFormat.Kind.TEXT && def.get(0).text().equals("<") && def.get(1).kind() == ChatFormat.Kind.NAME
            && def.get(2).text().equals("> ") && def.get(3).kind() == ChatFormat.Kind.MESSAGE, "default format is <name> message");
        check(ChatFormat.parse(null).size() == 4 && ChatFormat.parse("no placeholder").size() == 4 && !ChatFormat.isValid("{name} only") && ChatFormat.isValid("{MESSAGE}"), "a format without {message} falls back to the default");
        var custom = ChatFormat.parse("{NAME} >> {message}!");
        check(custom.size() == 4 && custom.get(0).kind() == ChatFormat.Kind.NAME && custom.get(1).text().equals(" >> ") && custom.get(2).kind() == ChatFormat.Kind.MESSAGE && custom.get(3).text().equals("!"), "custom format, placeholders not case-sensitive");
        check(ChatFormat.parse("{message}").size() == 1, "message-only format");

        // chat runs on another thread: equipping while reading must not blow up
        Selections shared = new Selections(); UUID su = UUID.randomUUID(); var any = (java.util.function.Predicate<Catalog.Cosmetic>) c -> true;
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        Thread writer = new Thread(() -> { try { for (int i = 0; i < 50000; i++) { shared.equip(su, i % 2 == 0 ? "tag_gg" : "tag_legend", any); shared.equip(su, "name_aqua", any); if (i % 7 == 0) shared.clear(su); } } catch (Throwable t) { failure.set(t); } });
        Thread reader = new Thread(() -> { try { for (int i = 0; i < 50000; i++) { shared.get(su, Type.TAG); shared.get(su, Type.NAME); shared.all(su); } } catch (Throwable t) { failure.set(t); } });
        writer.start(); reader.start();
        try { writer.join(); reader.join(); } catch (InterruptedException ie) { failure.set(ie); }
        check(failure.get() == null, "equipping while chat reads is thread-safe");

        // in-game board
        check(Board.parseScale(null) == 4.0 && Board.parseScale("") == 4.0 && Board.parseScale("6") == 6.0 && Board.parseScale("2.5") == 2.5, "board scale parsing");
        check(Board.parseScale("0") == 1.0 && Board.parseScale("-3") == 1.0 && Board.parseScale("500") == 24.0, "board scale is clamped");
        check(Board.parseScale("big") == null && Board.parseScale("NaN") == null && Board.parseScale("Infinity") == null, "bad board scale rejected");
        check(Board.height(3) == 6 && Board.centreAbove(3) == 3 && Board.MODEL.equals("barra:poster"), "board is 1 wide x 2 tall per scale, centred");
        double[] f0 = Board.forward(0f), f90 = Board.forward(90f), f180 = Board.forward(180f);
        check(Math.abs(f0[0]) < 1e-9 && Math.abs(f0[1] - 1) < 1e-9, "yaw 0 faces +z (south)");
        check(Math.abs(f90[0] + 1) < 1e-9 && Math.abs(f90[1]) < 1e-9, "yaw 90 faces -x (west)");
        check(Math.abs(f180[1] + 1) < 1e-9, "yaw 180 faces -z (north)");
        check(Board.distance(4) > Board.distance(1), "bigger boards go further away");

        // shop broadcast settings
        check(Broadcast.normaliseUrl(null) == null && Broadcast.normaliseUrl("  ") == null, "blank shop link means not set");
        check(Broadcast.normaliseUrl("barra-store.onrender.com").equals("https://barra-store.onrender.com") && Broadcast.normaliseUrl(" http://x.io/a ").equals("http://x.io/a"), "link gets https:// when the scheme is missing");
        check(Broadcast.isValidUrl("https://barra-store.onrender.com") && Broadcast.isValidUrl("http://shop.example.com/store?x=1"), "normal links are valid");
        check(!Broadcast.isValidUrl("javascript:alert(1)") && !Broadcast.isValidUrl("ftp://a.b") && !Broadcast.isValidUrl("https://") && !Broadcast.isValidUrl("https://nodot") && !Broadcast.isValidUrl("https://a b.com") && !Broadcast.isValidUrl(null), "only plain http(s) links are clickable");
        check(Broadcast.intervalTicks(10) == 12000 && Broadcast.intervalTicks(0) == 1200 && Broadcast.intervalTicks(-5) == 1200 && Broadcast.intervalTicks(99999) == 1440 * 1200, "interval is 10 min = 12000 ticks, clamped to 1 min..24 h");
        check(Broadcast.DEFAULT_LINES.stream().allMatch(l -> l.chars().allMatch(c -> c < 128)) && Broadcast.DEFAULT_LINK_TEXT.chars().allMatch(c -> c < 128), "default broadcast text is plain ASCII");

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
        // give / take
        check(Grants.resolve("tag_gg").equals(List.of("tag_gg")) && Grants.resolve("SWORD_VOID").equals(List.of("sword_void")), "give resolves cosmetics and skins");
        check(Grants.resolve("bundle_legend").size() == 4 && Grants.resolve("all").size() == Catalog.ALL.size() + Skins.ALL.size(), "give resolves bundles and all");
        check(Grants.resolve("nope") == null && Grants.resolve(null) == null, "unknown give id rejected");
        for (List<String> b : Grants.BUNDLES.values()) for (String id : b) check(Catalog.ALL.containsKey(id) || Skins.ALL.containsKey(id), "bundle item exists: " + id);
        check(Grants.isValidName("CromHaz") && Grants.isValidName(".BedrockGuy") && !Grants.isValidName("a b") && !Grants.isValidName("x;op") && !Grants.isValidName("") && !Grants.isValidName("abcdefghijklmnopq"), "player name validation");
        check(Grants.commands("CromHaz", List.of("tag_gg"), true).equals(List.of("lp user CromHaz permission set barracosmetics.tag_gg true")), "give command");
        check(Grants.commands("CromHaz", List.of("tag_gg"), false).equals(List.of("lp user CromHaz permission unset barracosmetics.tag_gg")), "take command");
        boolean threw2 = false; try { Grants.commands("x y", List.of("tag_gg"), true); } catch (IllegalArgumentException e) { threw2 = true; }
        check(threw2, "bad name never reaches a command");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
