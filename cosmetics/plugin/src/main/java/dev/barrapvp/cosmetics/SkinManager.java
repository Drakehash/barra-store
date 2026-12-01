package dev.barrapvp.cosmetics;

import dev.barrapvp.cosmetics.core.Skins;
import java.util.*;
import java.util.stream.Collectors;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Applies and removes weapon/armour skins on items (the /skin command).
 * The PDC keys keep the "barraskins" namespace the old standalone BarraSkins plugin used,
 * so items skinned back then can still be reset.
 */
public final class SkinManager {
    private final NamespacedKey keySkin = key("barraskins", "skin");
    private final NamespacedKey keyOrigModel = key("barraskins", "orig_model");
    private final NamespacedKey keyOrigDefault = key("barraskins", "orig_default");

    private static NamespacedKey key(String ns, String name) { return Objects.requireNonNull(NamespacedKey.fromString(ns + ":" + name)); }

    public static boolean isSkinId(String s) { return s != null && Skins.ALL.containsKey(s.toLowerCase(Locale.ROOT)); }

    public boolean owns(Player p, Skins.Skin s) { return p.hasPermission(s.permission()) || p.hasPermission("barracosmetics.admin"); }

    /** args as typed after /skin: list | reset [worn] | <skin_id> [worn] */
    public void handle(Player p, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) { list(p); return; }
        String a = args[0].toLowerCase(Locale.ROOT);
        boolean worn = args.length > 1 && args[1].equalsIgnoreCase("worn");
        if (a.equals("reset")) {
            int n = worn ? forWorn(p, null) : (reset(p.getInventory().getItemInMainHand()) ? 1 : 0);
            p.sendMessage(n > 0 ? "Skin removed." : "That item has no skin on it.");
            return;
        }
        Skins.Skin skin = Skins.ALL.get(a);
        if (skin == null) { p.sendMessage("Unknown skin. Try /skin list."); return; }
        if (!owns(p, skin)) { p.sendMessage("You don't own " + skin.name() + " yet - get it on the store."); return; }
        if (worn) {
            if (skin.kind() != Skins.Kind.ARMOR) { p.sendMessage("'worn' only works for armour skins."); return; }
            int n = forWorn(p, skin);
            p.sendMessage(n > 0 ? "Applied " + skin.name() + " to " + n + " piece(s)." : "You aren't wearing any armour.");
            return;
        }
        String why = apply(p.getInventory().getItemInMainHand(), skin);
        p.sendMessage(why == null ? "Applied " + skin.name() + "." : why);
    }

    public void list(Player p) {
        p.sendMessage("-- skins (hold an item, then /skin <id>) --");
        for (Skins.Skin s : Skins.ALL.values())
            p.sendMessage((owns(p, s) ? "[owned] " : "[locked] ") + s.id() + " - " + s.name());
        p.sendMessage("Remove with /skin reset. Armour: add 'worn' to skin every piece you wear.");
    }

    public List<String> complete(String[] args) {
        if (args.length == 1) {
            List<String> o = new ArrayList<>(Skins.ALL.keySet()); o.add("list"); o.add("reset");
            return o.stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (args.length == 2 && "worn".startsWith(args[1].toLowerCase(Locale.ROOT))) return List.of("worn");
        return List.of();
    }

    /** Applies a skin to every worn armour piece, or (skin == null) resets them. Returns how many changed. */
    private int forWorn(Player p, Skins.Skin skin) {
        ItemStack[] pieces = p.getInventory().getArmorContents();
        int n = 0;
        for (ItemStack it : pieces) {
            if (it == null || Skins.armorPiece(it.getType().name()) == null) continue;
            if (skin == null ? reset(it) : apply(it, skin) == null) n++;
        }
        p.getInventory().setArmorContents(pieces);
        return n;
    }

    /** Returns null on success, otherwise a message for the player. Mutates the item in place. */
    String apply(ItemStack item, Skins.Skin skin) {
        if (item == null || item.getType().isAir()) return "Hold the item you want to skin first.";
        String mat = item.getType().name();
        String model = Skins.modelFor(skin, mat);
        if (model == null) return skin.kind() == Skins.Kind.WEAPON ? "Weapon skins go on swords." : "Hold an armour piece (helmet, chestplate, leggings or boots).";
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean already = pdc.has(keySkin, PersistentDataType.STRING);
        meta.setItemModel(key(Skins.NAMESPACE, model));
        if (skin.kind() == Skins.Kind.ARMOR) {
            boolean had = meta.hasEquippable();
            EquippableComponent eq = meta.getEquippable();
            if (!already) {   // remember how to undo it
                pdc.set(keyOrigDefault, PersistentDataType.BYTE, (byte) (had ? 1 : 0));
                if (had && eq.getModel() != null) pdc.set(keyOrigModel, PersistentDataType.STRING, eq.getModel().toString());
            }
            eq.setSlot(slotFor(Skins.armorPiece(mat)));
            eq.setModel(key(Skins.NAMESPACE, skin.id()));
            meta.setEquippable(eq);
        }
        pdc.set(keySkin, PersistentDataType.STRING, skin.id());
        item.setItemMeta(meta);
        return null;
    }

    /** Removes our skin from an item. Returns false if it had none. */
    boolean reset(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(keySkin, PersistentDataType.STRING)) return false;
        meta.setItemModel(null);
        if (Skins.armorPiece(item.getType().name()) != null) {
            Byte had = pdc.get(keyOrigDefault, PersistentDataType.BYTE);
            String orig = pdc.get(keyOrigModel, PersistentDataType.STRING);
            if (had != null && had == 1 && orig != null) {
                EquippableComponent eq = meta.getEquippable();
                eq.setModel(NamespacedKey.fromString(orig));
                meta.setEquippable(eq);
            } else {
                meta.setEquippable(null);   // back to the item's vanilla armour look
            }
        }
        pdc.remove(keySkin); pdc.remove(keyOrigModel); pdc.remove(keyOrigDefault);
        item.setItemMeta(meta);
        return true;
    }

    private static EquipmentSlot slotFor(String piece) {
        return switch (piece) {
            case "helmet" -> EquipmentSlot.HEAD;
            case "chestplate" -> EquipmentSlot.CHEST;
            case "leggings" -> EquipmentSlot.LEGS;
            default -> EquipmentSlot.FEET;
        };
    }
}
