import dev.barrapvp.gearsets.core.Rules;
import java.util.*;

public class RulesHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        check("nodebuff".equals(Rules.cleanName("NoDebuff")) && "sword-1".equals(Rules.cleanName(" sword-1 ")), "names cleaned");
        check(Rules.cleanName("a b") == null && Rules.cleanName("x;op") == null && Rules.cleanName("") == null && Rules.cleanName(null) == null
            && Rules.cleanName("a".repeat(33)) == null, "bad names rejected");
        check(Rules.reserved("save") && Rules.reserved("list") && !Rules.reserved("mace"), "reserved words");
        Rules r = new Rules(List.of("ffa", "FFA2"), 3000);
        check(r.canLoadIn("FFA") && r.canLoadIn("ffa2") && !r.canLoadIn("smp3") && !r.canLoadIn(null), "only ffa worlds");
        check(r.cooldownLeft(0, 5000) == 0 && r.cooldownLeft(1000, 2000) == 2000 && r.cooldownLeft(1000, 9000) == 0, "cooldown");
        check(Rules.secondsUp(1) == 1 && Rules.secondsUp(2000) == 2 && Rules.secondsUp(0) == 0, "seconds round up");
        check(new Rules(List.of("ffa"), -1).cooldownLeft(10, 10) == 0, "negative cooldown = none");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
