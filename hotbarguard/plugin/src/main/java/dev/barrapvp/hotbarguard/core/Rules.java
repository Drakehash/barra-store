package dev.barrapvp.hotbarguard.core;

import java.util.*;

/**
 * Decides what to do with an item a creative player just put in their inventory.
 * Pure Java so it can be tested without a server.
 *
 * Items from the creative menu only carry a few kinds of extra data (potion type, enchanted-book
 * enchantments, firework flight...). Items loaded from a saved hotbar can carry anything: names,
 * enchantments, chest contents, entity data. Anything outside the allowed list is treated as
 * coming from a saved hotbar.
 */
public final class Rules {
    public enum Verdict { ALLOW, STRIP, REMOVE }

    /** Data the creative menu's own items use. */
    public static final List<String> DEFAULT_ALLOWED = List.of(
        "minecraft:potion_contents", "minecraft:stored_enchantments", "minecraft:instrument", "minecraft:fireworks",
        "minecraft:suspicious_stew_effects", "minecraft:banner_patterns", "minecraft:item_name",
        "minecraft:tooltip_display", "minecraft:rarity", "minecraft:ominous_bottle_amplifier", "minecraft:block_state",
        "minecraft:painting/variant", "minecraft:bucket_entity_data");

    /** Items no creative player should be able to get. */
    public static final List<String> DEFAULT_BANNED = List.of(
        "minecraft:command_block", "minecraft:chain_command_block", "minecraft:repeating_command_block",
        "minecraft:command_block_minecart", "minecraft:barrier", "minecraft:structure_block", "minecraft:structure_void",
        "minecraft:jigsaw", "minecraft:debug_stick", "minecraft:light", "minecraft:spawner", "minecraft:trial_spawner",
        "minecraft:vault", "minecraft:knowledge_book", "minecraft:test_block", "minecraft:test_instance_block");

    private final Set<String> allowed, banned;
    private final boolean removeInsteadOfStrip;

    public Rules(Collection<String> allowed, Collection<String> banned, boolean removeInsteadOfStrip) {
        this.allowed = normalise(allowed);
        this.banned = normalise(banned);
        this.removeInsteadOfStrip = removeInsteadOfStrip;
    }

    /** "potion_contents" and "minecraft:potion_contents" mean the same thing. */
    public static String key(String k) {
        if (k == null) return "";
        String s = k.trim().toLowerCase(Locale.ROOT);
        return s.contains(":") ? s : "minecraft:" + s;
    }

    private static Set<String> normalise(Collection<String> in) {
        Set<String> o = new HashSet<>();
        if (in != null) for (String s : in) if (s != null && !s.isBlank()) o.add(key(s));
        return o;
    }

    public boolean isBanned(String itemKey) { return banned.contains(key(itemKey)); }

    /** The data on this item that the creative menu would never give. */
    public List<String> foreignData(Collection<String> overriddenData) {
        List<String> o = new ArrayList<>();
        for (String d : overriddenData) if (!allowed.contains(key(d))) o.add(key(d));
        Collections.sort(o);
        return o;
    }

    /**
     * @param itemKey        e.g. minecraft:chest
     * @param overriddenData data types this stack changes compared to a normal one
     * @param overLevel      true if an enchanted book holds an enchantment above its max level
     * @param alreadyHeld    true if the player already had this exact item (moving it around their inventory)
     */
    public Verdict decide(String itemKey, Collection<String> overriddenData, boolean overLevel, boolean alreadyHeld) {
        if (itemKey == null || itemKey.isBlank() || key(itemKey).equals("minecraft:air")) return Verdict.ALLOW;
        if (isBanned(itemKey)) return Verdict.REMOVE;
        if (alreadyHeld) return Verdict.ALLOW;
        if (!overLevel && foreignData(overriddenData).isEmpty()) return Verdict.ALLOW;
        return removeInsteadOfStrip ? Verdict.REMOVE : Verdict.STRIP;
    }

    /** True if the item has data that must never be placed while in creative (chest contents, entity data...). */
    public boolean unsafeToPlace(String itemKey, Collection<String> overriddenData, boolean overLevel) {
        return isBanned(itemKey) || overLevel || !foreignData(overriddenData).isEmpty();
    }
}
