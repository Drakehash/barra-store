import dev.barrapvp.origintweaks.core.Multipliers;
import java.util.*;

public class MultipliersHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] x) {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("dwarf", 2.0); cfg.put("Giant", "1.5"); cfg.put("bad", "abc"); cfg.put("neg", -1);
        Multipliers m = new Multipliers(cfg);
        check(m.forOrigins(List.of("dwarf")) == 2.0 && m.forOrigins(List.of("Dwarf")) == 2.0, "dwarf takes x2 (any case)");
        check(m.forOrigins(List.of("human")) == 1.0 && m.forOrigins(List.of()) == 1.0, "others unchanged");
        check(m.forOrigins(List.of("giant")) == 1.5, "string numbers work");
        check(m.forOrigins(List.of("bad")) == 1.0 && m.forOrigins(List.of("neg")) == 1.0, "bad values ignored");
        check(m.forOrigins(List.of("human", "dwarf")) == 2.0, "listed origin found among several layers");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
