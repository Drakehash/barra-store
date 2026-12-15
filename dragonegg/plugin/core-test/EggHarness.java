import dev.barrapvp.dragonegg.core.EggRules;
import java.util.*;

public class EggHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    static boolean click(String a, boolean top, boolean own, boolean cur, boolean item, boolean swap) {
        return EggRules.blocksClick(a, top, own, cur, item, swap, false, false);
    }
    public static void main(String[] x) {
        check(click("PLACE_ALL", true, false, true, false, false) && click("PLACE_ONE", true, false, true, false, false)
            && click("SWAP_WITH_CURSOR", true, false, true, false, false), "can't drop the egg into a chest slot");
        check(click("MOVE_TO_OTHER_INVENTORY", false, false, false, true, false), "can't shift-click the egg into a chest");
        check(click("HOTBAR_SWAP", true, false, false, false, true), "can't number-key / F swap the egg into a chest");
        check(!click("PICKUP_ALL", true, false, false, true, false) && !click("MOVE_TO_OTHER_INVENTORY", true, false, false, true, false),
            "can still take an egg out of a chest");
        check(!click("PLACE_ALL", false, false, true, false, false), "can move the egg around your own inventory with a chest open");
        check(!click("PLACE_ALL", true, true, true, false, false) && !click("MOVE_TO_OTHER_INVENTORY", false, true, false, true, false),
            "own inventory (no container open) is fine");
        check(!click("PLACE_ALL", true, false, false, false, false), "other items unaffected");
        check(EggRules.blocksClick("PICKUP_ALL", false, true, false, true, false, true, false)
            && EggRules.blocksClick("PLACE_ALL", false, true, true, false, false, false, true), "egg can't go in a bundle either way");
        check(EggRules.blocksDrag(true, false, 27, List.of(30, 5)) && !EggRules.blocksDrag(true, false, 27, List.of(30, 40))
            && !EggRules.blocksDrag(false, false, 27, List.of(1)) && !EggRules.blocksDrag(true, true, 5, List.of(1)), "drags");
        check(EggRules.modifierAmount(2.0) == 1.0 && EggRules.modifierAmount(1.0) == 0.0 && EggRules.modifierAmount(3.0) == 2.0, "x2 health = +100%");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
