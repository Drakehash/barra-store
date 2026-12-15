import dev.barrapvp.oplock.core.Guard;
import java.util.*;

public class GuardHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] x) {
        List<String> smp = List.of("smp3", "smp3_nether", "smp3_the_end", "underworld", "the_depths");
        check(Guard.isSmp("smp3", smp) && Guard.isSmp("The_Depths", smp) && !Guard.isSmp("spawn_void", smp) && !Guard.isSmp(null, smp), "smp worlds");

        Map<String, Boolean> user = new LinkedHashMap<>();
        user.put("*", true); user.put("essentials.tpa", true); user.put("essentials.gamemode", true);
        user.put("essentials.kit", false); user.put("vortexah.use", true);
        Set<String> def = Set.of("essentials.tpa", "vortexah.use");
        Set<String> r = Guard.toRevoke(user, def::contains);
        check(r.equals(new TreeSet<>(List.of("*", "essentials.gamemode"))), "only extra perms are revoked: " + r);
        check(Guard.toRevoke(Map.of("essentials.tpa", true), def::contains).isEmpty(), "default player loses nothing");

        check(Guard.label("/Essentials:GameMode c").equals("gamemode") && Guard.label("give").equals("give"), "labels");
        Set<String> in = Set.of("bob");
        List<String> ok = List.of("msg", "tpa");
        check(Guard.reachesSmp("/give Bob diamond 64", in, ok) && Guard.reachesSmp("/eco give bob 1000", in, ok)
            && Guard.reachesSmp("/invsee Bob", in, ok) && Guard.reachesSmp("/minecraft:effect give @a strength", in, ok), "admin commands on SMP players blocked");
        check(!Guard.reachesSmp("/msg Bob hi", in, ok) && !Guard.reachesSmp("/essentials:tpa Bob", in, ok), "allowed commands still work");
        check(!Guard.reachesSmp("/give Steve diamond", in, ok) && !Guard.reachesSmp("/give @a diamond", Set.of(), ok), "nobody in SMP = no block");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
