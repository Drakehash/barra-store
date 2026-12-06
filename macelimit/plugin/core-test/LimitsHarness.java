import dev.barrapvp.macelimit.core.Limits;
import java.util.*;

public class LimitsHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    static Map<String, Integer> m(Object... kv) { Map<String, Integer> o = new LinkedHashMap<>(); for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], (Integer) kv[i + 1]); return o; }
    public static void main(String[] a) {
        Limits l = new Limits(Limits.DEFAULT_ALLOWED);
        check(l.newlyAddedNotAllowed(true, m("wind_burst", 3), m()).isEmpty(), "wind burst on mace ok");
        check(l.newlyAddedNotAllowed(true, m("minecraft:mending", 1, "unbreaking", 3), m()).isEmpty(), "mending + unbreaking ok");
        check(l.newlyAddedNotAllowed(true, m("density", 5), m()).equals(List.of("minecraft:density")), "density blocked");
        check(l.newlyAddedNotAllowed(true, m("breach", 4, "smite", 5, "fire_aspect", 2), m()).equals(List.of("minecraft:breach", "minecraft:fire_aspect", "minecraft:smite")), "breach/smite/fire aspect blocked");
        check(l.newlyAddedNotAllowed(true, m("density", 7, "breach", 3, "mending", 1), m("density", 7, "breach", 3)).isEmpty(), "plugin mace can still get mending");
        check(l.newlyAddedNotAllowed(true, m("density", 7), m("density", 7)).isEmpty(), "plugin mace repair ok");
        check(l.newlyAddedNotAllowed(true, m("density", 5), m("density", 4)).equals(List.of("minecraft:density")), "can't raise density");
        check(l.newlyAddedNotAllowed(false, m("sharpness", 5), m()).isEmpty(), "swords untouched");
        check(l.newlyAddedNotAllowed(false, m("wind_burst", 1), m()).equals(List.of("minecraft:wind_burst")), "wind burst off non-mace");
        check(l.filterTableRoll(m("density", 3, "unbreaking", 2, "smite", 4)).equals(m("minecraft:unbreaking", 2)), "table roll filtered");
        check(l.filterTableRoll(m("density", 3)).isEmpty(), "table roll can end empty");
        check(new Limits(List.of("mending")).allowedOnMace("MINECRAFT:MENDING") && !new Limits(List.of("mending")).allowedOnMace("wind_burst"), "custom list");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
