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
        Lock v = new Lock(List.of("ah", "msg", "bounty"), List.of("sell"), List.of("lobby", "hub"));
        check(v.canRun("/lobby", false, true) && v.canRun("/essentials:hub", false, true), "vanilla: /lobby and /hub work");
        check(!v.canRun("/ah", false, true) && !v.canRun("/msg Bob hi", false, true) && !v.canRun("/bounty Bob 5k", false, true), "vanilla: normally allowed commands are blocked");
        check(v.canRun("/ah", false, false) && !v.canRun("/lobby", false, false), "outside vanilla the normal list applies");
        check(v.canRun("/gamemode creative", true, true) && !v.canRun("/sell", true, true), "vanilla: ops keep commands, sell still blocked");
        Lock e = new Lock(List.of("sell", "shop", "ah"), List.of("essentials:sell", "essentials:worth", "esell"));
        check(e.canRun("/sell", false, false, "sellshop") && e.canRun("/sellshop:sell", false, false, null) && e.canRun("/shop", false, false, "sellshop"), "SellShop's /sell and /shop work");
        check(!e.canRun("/essentials:sell hand", true, false, null) && !e.canRun("/sell", true, false, "essentials"), "EssentialsX's /sell blocked, even for ops, even typed bare when Essentials owns it");
        check(!e.canRun("/esell", true, false, null) && e.canRun("/ah", false, false, null), "esell blocked, ah fine");
        check(e.canRun("/sell", false, false, null), "unknown owner: bare /sell allowed (SellShop takes it over)");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
