package dev.barrapvp.skins;

import java.util.*;
import java.util.stream.Collectors;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class SkinsPlugin extends JavaPlugin implements TabExecutor, Listener {
    private NamespacedKey keySkin, keyOrigModel, keyOrigDefault;

    @Override public void onEnable() {
        saveDefaultConfig();
        keySkin = new NamespacedKey(this, "skin");
        keyOrigModel = new NamespacedKey(this, "orig_model");
        keyOrigDefault = new NamespacedKey(this, "orig_default");
        getCommand("skin").setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    // ---- resource pack on join (optional) ----
    @EventHandler public void onJoin(PlayerJoinEvent e) {
        String url = getConfig().getString("resource-pack.url", "").trim();
        if (url.isEmpty()) return;
        String sha1 = getConfig().getString("resource-pack.sha1", "").trim();
        boolean force = getConfig().getBoolean("resource-pack.force", false);
        byte[] hash = sha1.matches("(?i)[0-9a-f]{40}") ? hex(sha1) : null;
        if (hash == null) { e.getPlayer().setResourcePack(url, new byte[0], force); return; }
        e.getPlayer().setResourcePack(url, hash, force);
    }
    static byte[] hex(String s) {
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    // ---- command ----
    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("list")) { list(p); return true; }
        String a = args[0].toLowerCase(Locale.ROOT);
        boolean worn = args.length > 1 && args[1].equalsIgnoreCase("worn");
        if (a.equals("reset")) {
            int n = worn ? forWorn(p, null) : (reset(p.getInventory().getItemInMainHand()) ? 1 : 0);
            p.sendMessage(n > 0 ? "Skin removed." : "That item has no skin on it.");
            return true;
        }
        Skins.Skin skin = Skins.ALL.get(a);
        if (skin == null) { p.sendMessage("Unknown skin. Try /skin list."); return true; }
        if (!owns(p, skin)) { p.sendMessage("You don't own " + skin.name() + " yet - get it on the store."); return true; }
        if (worn) {
            if (skin.kind() != Skins.Kind.ARMOR) { p.sendMessage("'worn' only works for armour skins."); return true; }
            int n = forWorn(p, skin);
            p.sendMessage(n > 0 ? "Applied " + skin.name() + " to " + n + " piece(s)." : "You aren't wearing any armour.");
            return true;
        }
        ItemStack held = p.getInventory().getItemInMainHand();
        String why = apply(held, skin);
        p.sendMessage(why == null ? "Applied " + skin.name() + "." : why);
        return true;
    }

    private boolean owns(Player p, Skins.Skin s) { return p.hasPermission(s.permission()) || p.hasPermission("barraskins.admin"); }

    private void list(Player p) {
        p.sendMessage("Your skins (hold an item, then /skin <id>):");
        for (Skins.Skin s : Skins.ALL.values())
            p.sendMessage((owns(p, s) ? "[owned] " : "[locked] ") + s.id() + " - " + s.name());
        p.sendMessage("Remove with /skin reset. Armour: add 'worn' to skin every piece you wear.");
    }

    /** Applies a skin to every worn armour piece, or (skin == null) resets them. Returns how many changed. */
    private int forWorn(Player p, Skins.Skin skin) {
        ItemStack[] pieces = p.getInventory().getArmorContents();
        int n = 0;
        for (int i = 0; i < pieces.length; i++) {
            ItemStack it = pieces[i];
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
        meta.setItemModel(new NamespacedKey(Skins.NAMESPACE, model));
        if (skin.kind() == Skins.Kind.ARMOR) {
            boolean had = meta.hasEquippable();
            EquippableComponent eq = meta.getEquippable();
            if (!already) {   // remember how to undo it
                pdc.set(keyOrigDefault, PersistentDataType.BYTE, (byte) (had ? 1 : 0));
                if (had && eq.getModel() != null) pdc.set(keyOrigModel, PersistentDataType.STRING, eq.getModel().toString());
            }
            eq.setSlot(slotFor(Skins.armorPiece(mat)));
            eq.setModel(new NamespacedKey(Skins.NAMESPACE, skin.id()));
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

    @Override public List<String> onTabComplete(CommandSender s, Command c, String l, String[] args) {
        if (args.length == 1) {
            List<String> o = new ArrayList<>(Skins.ALL.keySet()); o.add("list"); o.add("reset");
            return o.stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (args.length == 2 && "worn".startsWith(args[1].toLowerCase(Locale.ROOT))) return List.of("worn");
        return List.of();
    }
}
