package dev.barrapvp.cosmetics.core;

import java.util.*;
import java.util.regex.Pattern;

/** Works out what /cosmetics give and /cosmetics take hand out, and the LuckPerms commands that do it. */
public final class Grants {
    /** Bundles, matching "includes" in the store catalog.json. */
    public static final Map<String, List<String>> BUNDLES = new LinkedHashMap<>();
    static {
        BUNDLES.put("bundle_starter", List.of("lightning_strike", "flame_trail", "tag_barracuda"));
        BUNDLES.put("bundle_legend", List.of("void_implosion", "ender_warp", "tag_legend", "sword_dragon"));
    }

    /** Java names, plus the "." or "*" prefix Floodgate gives Bedrock players. */
    private static final Pattern NAME = Pattern.compile("[.*]?[A-Za-z0-9_]{1,16}");

    private Grants() {}

    public static boolean isValidName(String name) { return name != null && NAME.matcher(name).matches(); }

    /** Every id you can type after give/take: cosmetics, skins, bundles and "all". */
    public static List<String> choices() {
        List<String> o = new ArrayList<>(Catalog.ALL.keySet());
        o.addAll(Skins.ALL.keySet());
        o.addAll(BUNDLES.keySet());
        o.add("all");
        return o;
    }

    /** The cosmetic and skin ids an argument stands for, or null if it is unknown. */
    public static List<String> resolve(String arg) {
        if (arg == null) return null;
        String a = arg.toLowerCase(Locale.ROOT);
        if (a.equals("all")) { List<String> o = new ArrayList<>(Catalog.ALL.keySet()); o.addAll(Skins.ALL.keySet()); return o; }
        if (BUNDLES.containsKey(a)) return BUNDLES.get(a);
        if (Catalog.ALL.containsKey(a) || Skins.ALL.containsKey(a)) return List.of(a);
        return null;
    }

    /** Display name for an id. */
    public static String nameOf(String id) {
        if (Catalog.ALL.containsKey(id)) return Catalog.ALL.get(id).name();
        if (Skins.ALL.containsKey(id)) return Skins.ALL.get(id).name();
        return id;
    }

    /** LuckPerms console commands: give sets the permission, take unsets it. */
    public static List<String> commands(String player, List<String> ids, boolean give) {
        if (!isValidName(player)) throw new IllegalArgumentException("bad player name");
        List<String> o = new ArrayList<>();
        for (String id : ids)
            o.add("lp user " + player + " permission " + (give ? "set " : "unset ") + "barracosmetics." + id + (give ? " true" : ""));
        return o;
    }
}
