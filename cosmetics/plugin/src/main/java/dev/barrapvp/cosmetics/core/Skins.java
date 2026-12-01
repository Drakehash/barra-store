package dev.barrapvp.cosmetics.core;

import java.util.*;

/** The skin catalogue. Ids match the store catalogue; the same id is the LuckPerms permission suffix. */
public final class Skins {
    public enum Kind { WEAPON, ARMOR }
    public record Skin(String id, String name, Kind kind) {
        public String permission() { return "barracosmetics." + id; }
    }

    public static final String NAMESPACE = "barra";
    public static final Map<String, Skin> ALL = new LinkedHashMap<>();
    static {
        add("sword_frostbite", "Frostbite Sword", Kind.WEAPON);
        add("sword_inferno", "Inferno Blade", Kind.WEAPON);
        add("sword_void", "Void Edge", Kind.WEAPON);
        add("sword_dragon", "Golden Dragon Blade", Kind.WEAPON);
        add("armor_aqua", "Aqua Plate", Kind.ARMOR);
        add("armor_crimson", "Crimson Guard", Kind.ARMOR);
        add("armor_obsidian", "Obsidian Plate", Kind.ARMOR);
        add("armor_royal", "Royal Gold", Kind.ARMOR);
    }
    private static void add(String id, String name, Kind k) { ALL.put(id, new Skin(id, name, k)); }

    private Skins() {}

    /** helmet / chestplate / leggings / boots, or null if the material is not an armour piece. */
    public static String armorPiece(String materialName) {
        if (materialName.endsWith("_HELMET")) return "helmet";
        if (materialName.endsWith("_CHESTPLATE")) return "chestplate";
        if (materialName.endsWith("_LEGGINGS")) return "leggings";
        if (materialName.endsWith("_BOOTS")) return "boots";
        return null;
    }

    public static boolean isSword(String materialName) { return materialName.endsWith("_SWORD"); }

    /** Item model id (in the resource pack) for a skin on a given item, or null if the skin doesn't fit it. */
    public static String modelFor(Skin skin, String materialName) {
        if (skin.kind() == Kind.WEAPON) return isSword(materialName) ? skin.id() : null;
        String piece = armorPiece(materialName);
        return piece == null ? null : skin.id() + "_" + piece;
    }
}
