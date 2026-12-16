import dev.barrapvp.smpgate.core.Gate;
import java.util.*;

public class GateHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        Gate g = new Gate(List.of("smp3", "smp3_nether", "smp3_the_end", "underworld", "The_Depths"), 15000);
        check(g.inSmp("SMP3") && g.inSmp("the_depths") && !g.inSmp("spawn_void") && !g.inSmp(null), "smp worlds");
        check(g.blockLeaving("smp3", "spawn_void", false, false), "/spawn out of smp blocked");
        check(g.blockLeaving("smp3_nether", "world", false, false), "tpa out of smp nether blocked");
        check(!g.blockLeaving("smp3", "spawn_void", true, false), "/lobby allowed");
        check(!g.blockLeaving("smp3", "spawn_void", false, true), "bypass allowed");
        check(!g.blockLeaving("smp3", "smp3_nether", false, false), "portal inside smp allowed");
        check(!g.blockLeaving("smp3", "smp3", false, false), "pearl inside smp allowed");
        check(!g.blockLeaving("spawn_void", "smp3", false, false), "entering smp not blocked");
        check(!g.blockLeaving("spawn_void", "ffa", false, false), "other worlds untouched");
        check(g.combatLeft(0, 99999) == 0, "never hit -> free");
        check(g.combatLeft(10000, 20000) == 5000, "5s left");
        check(g.combatLeft(10000, 30000) == 0, "combat over");
        check(Gate.secondsUp(4001) == 5 && Gate.secondsUp(5000) == 5 && Gate.secondsUp(0) == 0, "seconds round up");
        check(new Gate(List.of("x"), -5).combatLeft(100, 100) == 0, "negative combat time treated as 0");
        Gate m = new Gate(Map.of("smp", List.of("smp3", "underworld"), "vanilla", List.of("vanilla", "vanilla_nether")), 15000);
        check("vanilla".equals(m.realm("Vanilla_Nether")) && "smp".equals(m.realm("underworld")) && m.realm("spawn_void") == null, "realms");
        check(m.inSmp("smp3") && !m.inSmp("vanilla") && m.inRealm("vanilla"), "inSmp only means the SMP");
        check(m.blockLeaving("vanilla", "spawn_void", false, false) && m.blockLeaving("vanilla", "smp3", false, false)
            && m.blockLeaving("smp3", "vanilla", false, false), "can't teleport out of vanilla or between realms");
        check(!m.blockLeaving("vanilla", "vanilla_nether", false, false) && !m.blockLeaving("vanilla", "smp3", true, false), "portals inside vanilla and /smp itself allowed");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
