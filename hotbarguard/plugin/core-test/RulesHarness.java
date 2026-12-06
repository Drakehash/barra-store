import dev.barrapvp.hotbarguard.core.Rules;
import dev.barrapvp.hotbarguard.core.Rules.Verdict;
import java.util.*;

public class RulesHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] a) {
        Rules r = new Rules(Rules.DEFAULT_ALLOWED, Rules.DEFAULT_BANNED, false);
        check(r.decide("minecraft:stone", List.of(), false, false) == Verdict.ALLOW, "plain block allowed");
        check(r.decide("minecraft:potion", List.of("minecraft:potion_contents"), false, false) == Verdict.ALLOW, "creative potion allowed");
        check(r.decide("minecraft:enchanted_book", List.of("minecraft:stored_enchantments"), false, false) == Verdict.ALLOW, "creative book allowed");
        check(r.decide("minecraft:enchanted_book", List.of("minecraft:stored_enchantments"), true, false) == Verdict.STRIP, "sharpness 255 book cleaned");
        check(r.decide("minecraft:diamond_sword", List.of("minecraft:custom_name", "minecraft:enchantments"), false, false) == Verdict.STRIP, "named enchanted sword cleaned");
        check(r.decide("minecraft:chest", List.of("minecraft:container"), false, false) == Verdict.STRIP, "chest with items cleaned");
        check(r.decide("minecraft:zombie_spawn_egg", List.of("minecraft:entity_data"), false, false) == Verdict.STRIP, "spawn egg with entity data cleaned");
        check(r.decide("minecraft:stone", List.of("minecraft:attribute_modifiers"), false, false) == Verdict.STRIP, "attribute modifiers cleaned");
        check(r.decide("minecraft:command_block", List.of(), false, false) == Verdict.REMOVE, "command block removed");
        check(r.decide("minecraft:command_block", List.of(), false, true) == Verdict.REMOVE, "command block removed even if held");
        check(r.decide("BARRIER", List.of(), false, false) == Verdict.REMOVE, "banned check ignores case/namespace");
        check(r.decide("minecraft:diamond_sword", List.of("minecraft:enchantments", "minecraft:damage"), false, true) == Verdict.ALLOW, "own enchanted sword can be moved");
        check(r.decide("minecraft:air", List.of("x"), true, false) == Verdict.ALLOW && r.decide(null, List.of(), false, false) == Verdict.ALLOW, "air/null safe");
        check(r.foreignData(List.of("potion_contents", "minecraft:custom_name", "lore")).equals(List.of("minecraft:custom_name", "minecraft:lore")), "foreign data list");
        check(r.unsafeToPlace("minecraft:chest", List.of("minecraft:container"), false) && !r.unsafeToPlace("minecraft:chest", List.of(), false), "unsafe to place");
        Rules rm = new Rules(Rules.DEFAULT_ALLOWED, Rules.DEFAULT_BANNED, true);
        check(rm.decide("minecraft:chest", List.of("minecraft:container"), false, false) == Verdict.REMOVE, "remove mode");
        Rules custom = new Rules(List.of("custom_name"), List.of("minecraft:bedrock"), false);
        check(custom.decide("minecraft:stone", List.of("minecraft:custom_name"), false, false) == Verdict.ALLOW && custom.decide("minecraft:bedrock", List.of(), false, false) == Verdict.REMOVE, "config lists respected");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
