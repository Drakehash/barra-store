import dev.barrapvp.worldisolate.core.Isolation;
import java.util.*;

public class IsolationHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] x) {
        Isolation i = new Isolation(List.of("vanilla", "Vanilla_Nether", " "), List.of("SMPEssentials", ""));
        check(i.skip("SMPEssentials", "vanilla") && i.skip("smpessentials", "VANILLA_NETHER"), "SMPE is off in vanilla worlds (any case)");
        check(!i.skip("SMPEssentials", "smp3") && !i.skip("SMPEssentials", "spawn_void"), "SMPE still works everywhere else");
        check(!i.skip("FasterHoppers", "vanilla") && !i.skip("WorldIsolate", "vanilla"), "other plugins untouched");
        check(!i.skip("SMPEssentials", null) && !i.isolatedWorld(""), "unknown world never skipped");
        check(Isolation.label("/SMPEssentials:smpe menu").equals("smpe") && Isolation.label("smpe").equals("smpe") && Isolation.label("/").isEmpty(), "labels");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
