import dev.barrapvp.smplink.core.Links;
import dev.barrapvp.smplink.core.Links.*;
import java.util.*;

public class LinksHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        Links l = new Links("smp2", "world_nether", "world_the_end", true);
        check(l.route("smp2", Dim.NORMAL, Portal.NETHER) == Action.TO_NETHER, "smp2 nether portal -> nether");
        check(l.route("SMP2", Dim.NORMAL, Portal.END) == Action.TO_END, "smp2 end portal -> end (any case)");
        check(l.route("world_nether", Dim.NETHER, Portal.NETHER) == Action.TO_SMP_SCALED, "nether portal back -> smp2");
        check(l.route("other_nether", Dim.NETHER, Portal.NETHER) == Action.TO_SMP_SCALED, "any nether -> smp2");
        check(l.route("world_the_end", Dim.THE_END, Portal.END) == Action.TO_SMP_SPAWN, "end exit -> smp2");
        check(l.route("world", Dim.NORMAL, Portal.NETHER) == Action.NONE, "main world portals untouched");
        check(l.route("practice", Dim.NORMAL, Portal.END) == Action.NONE, "other overworlds untouched");
        check(l.route("world_nether", Dim.NETHER, Portal.END) == Action.NONE, "end portal inside nether left alone");
        check(l.route(null, Dim.NORMAL, Portal.NETHER) == Action.NONE && l.route("smp2", Dim.NORMAL, null) == Action.NONE, "nulls are safe");

        Links only = new Links("smp2", "world_nether", "world_the_end", false);
        check(only.route("other_nether", Dim.NETHER, Portal.NETHER) == Action.NONE, "with all=false other nethers untouched");
        check(only.route("world_nether", Dim.NETHER, Portal.NETHER) == Action.TO_SMP_SCALED, "with all=false the set nether still links");

        check(l.inGroup("smp2", Dim.NORMAL) && l.inGroup("world_nether", Dim.NETHER) && l.inGroup("x_end", Dim.THE_END), "group members");
        check(!l.inGroup("world", Dim.NORMAL) && !l.inGroup("spawn_void", Dim.NORMAL) && !l.inGroup(null, Dim.NORMAL), "non-members");

        check(Links.scale(800, Action.TO_NETHER, 0, 30_000_000) == 100, "overworld /8");
        check(Links.scale(-100, Action.TO_SMP_SCALED, 0, 30_000_000) == -800, "nether *8");
        check(Links.scale(1000, Action.TO_SMP_SCALED, 0, 5000) == 4984, "kept inside border");
        check(Links.scale(-1000, Action.TO_SMP_SCALED, 0, 5000) == -4984, "kept inside border (negative)");
        check(Links.scale(50, Action.TO_SMP_SCALED, 0, 10) == 0, "tiny border -> centre");
        check(Links.clampY(400, -64, 320) == 317 && Links.clampY(300, -64, 320) == 300 && Links.clampY(-100, -64, 320) == -63 && Links.clampY(70.9, 0, 125) == 70, "y clamp");

        check(l.moveRespawn("world_nether", Dim.NETHER, "world", Dim.NORMAL), "nether death, main-world respawn -> move");
        check(l.moveRespawn("world_the_end", Dim.THE_END, "spawn_void", Dim.NORMAL), "end exit to lobby -> move");
        check(!l.moveRespawn("world_nether", Dim.NETHER, "world_nether", Dim.NETHER), "anchor in nether kept");
        check(!l.moveRespawn("world_nether", Dim.NETHER, "smp2", Dim.NORMAL), "bed in smp2 kept");
        check(!l.moveRespawn("smp2", Dim.NORMAL, "spawn_void", Dim.NORMAL), "smp2 deaths left alone");
        check(!l.moveRespawn("duel1", Dim.NORMAL, "world", Dim.NORMAL), "duel deaths left alone");

        List<String> cmds = l.inventoryCommands("smp2group", List.of("other_nether"));
        check(cmds.get(0).equals("mvinv remove-worlds default world_nether,world_the_end,other_nether"), "remove from default: " + cmds.get(0));
        check(cmds.get(1).equals("mvinv create-group smp2group smp2,world_nether,world_the_end,other_nether all"), "create group: " + cmds.get(1));
        check(cmds.get(2).equals("mvinv add-worlds smpgroup".replace("smpgroup", "smp2group") + " smp2,world_nether,world_the_end,other_nether"), "add worlds: " + cmds.get(2));
        check(only.inventoryCommands("g", List.of("other_nether")).get(1).equals("mvinv create-group g smp2,world_nether,world_the_end all"), "all=false leaves other nethers out");
        check(Links.isValidGroupName("smp2group") && !Links.isValidGroupName("a b") && !Links.isValidGroupName("x;op") && !Links.isValidGroupName(""), "group name check");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
