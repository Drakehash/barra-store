import dev.barrapvp.cmdlock.core.Lock;
import java.util.*;

public class LockHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        Lock l = new Lock(List.of("ah", "/MSG", "smp"), List.of("sell", "esell"));
        check(l.canRun("/ah", false) && l.canRun("/ah sell 100", false) && l.canRun("/vortexah:ah", false), "allowed command works for players");
        check(l.canRun("/msg Bob hi", false) && l.canRun("/essentials:msg Bob", false), "allowed with any prefix");
        check(!l.canRun("/gamemode creative", false) && !l.canRun("/tpa Bob", false) && !l.canRun("/minecraft:give @s diamond", false), "everything else blocked for players");
        check(l.canRun("/gamemode creative", true) && l.canRun("/tpa Bob", true), "ops can run anything...");
        check(!l.canRun("/sell hand", true) && !l.canRun("/essentials:esell", true) && !l.canRun("/SELL", false), "...except sell, for everyone");
        check(l.canRun("", false) && l.canRun("/", false), "empty input harmless");
        check(Lock.clean("/Essentials:TPA") .equals("tpa") && Lock.clean(" sell ").equals("sell"), "clean names");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
