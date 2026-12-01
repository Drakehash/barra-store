package dev.barrapvp.cosmetics.core;

import java.util.*;

/** Every cosmetic. Ids are identical to the store catalogue; the LuckPerms permission is barracosmetics.&lt;id&gt;. */
public final class Catalog {
    /** rgb stops for gradients (NAME), or a single colour for a TAG; tagText is only for TAG. */
    public record Cosmetic(String id, String name, Type type, String tagText, int[] colors) {
        public String permission() { return "barracosmetics." + id; }
    }
    public static final Map<String, Cosmetic> ALL = new LinkedHashMap<>();
    private static void add(String id, String name, Type t, String tag, int... colors) { ALL.put(id, new Cosmetic(id, name, t, tag, colors)); }

    static {
        add("lightning_strike", "Lightning Strike", Type.KILL, null);
        add("crimson_burst", "Crimson Burst", Type.KILL, null);
        add("firework_finale", "Firework Finale", Type.KILL, null);
        add("soul_harvest", "Soul Harvest", Type.KILL, null);
        add("void_implosion", "Void Implosion", Type.KILL, null);

        add("flame_trail", "Flame Trail", Type.TRAIL, null);
        add("heart_trail", "Heart Trail", Type.TRAIL, null);
        add("enchant_glyphs", "Enchant Glyphs", Type.TRAIL, null);
        add("arrow_comet", "Arrow Comet", Type.TRAIL, null);
        add("ender_warp", "Ender Warp", Type.TRAIL, null);
        add("rainbow_dust", "Rainbow Dust", Type.TRAIL, null);

        add("tag_gg", "[GG] Tag", Type.TAG, "[GG]", 0x55FF55);
        add("tag_barracuda", "[Barracuda] Tag", Type.TAG, "[Barracuda]", 0x55AAFF);
        add("tag_reaper", "[Reaper] Tag", Type.TAG, "[Reaper]", 0xFF3333);
        add("tag_sweat", "[Sweat] Tag", Type.TAG, "[Sweat]", 0xFFFF55);
        add("tag_legend", "[Legend] Tag", Type.TAG, "[Legend]", 0xFFAA00);

        add("name_aqua", "Aqua Gradient Name", Type.NAME, null, 0x00FFFF, 0x0066FF);
        add("name_sunset", "Sunset Gradient Name", Type.NAME, null, 0xFF8C00, 0xFF3C9E);
        add("name_gold", "Gold Shimmer Name", Type.NAME, null, 0xFFAA00, 0xFFF070, 0xFFAA00);
        add("name_rainbow", "Rainbow Name", Type.NAME, null);   // no stops: hue wheel
    }
    private Catalog() {}

    public static List<Cosmetic> ofType(Type t) {
        List<Cosmetic> out = new ArrayList<>();
        for (Cosmetic c : ALL.values()) if (c.type() == t) out.add(c);
        return out;
    }
}
