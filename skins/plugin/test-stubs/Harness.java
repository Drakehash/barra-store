package dev.barrapvp.skins;
import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;

public class Harness {
    static int fails = 0;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
    static String last(Player p) { return p.msgs.get(p.msgs.size() - 1); }
    static void run(SkinsPlugin sp, Player p, String... a) { sp.onCommand(p, null, "skin", a); }

    public static void main(String[] x) {
        SkinsPlugin sp = new SkinsPlugin(); sp.onEnable();
        Player p = new Player();

        // not owned
        p.inv.hand = new ItemStack(Material.DIAMOND_SWORD);
        run(sp, p, "sword_void");
        check(last(p).contains("don't own") && p.inv.hand.getItemMeta().getItemModel() == null, "locked skin refused");

        // owned weapon
        p.perms.add("barracosmetics.sword_void");
        run(sp, p, "sword_void");
        check(p.inv.hand.getItemMeta().getItemModel().toString().equals("barra:sword_void"), "weapon skin sets item_model");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().getItemModel() == null, "reset clears item_model");

        // weapon skin on non-sword / air
        p.inv.hand = new ItemStack(Material.DIAMOND_AXE); run(sp, p, "sword_void");
        check(last(p).contains("swords"), "weapon skin refused on axe");
        p.inv.hand = new ItemStack(Material.AIR); run(sp, p, "sword_void");
        check(last(p).contains("Hold"), "refused with empty hand");

        // armour piece, vanilla default equippable
        p.perms.add("barracosmetics.armor_royal");
        p.inv.hand = new ItemStack(Material.NETHERITE_CHESTPLATE);
        run(sp, p, "armor_royal");
        var m = p.inv.hand.getItemMeta();
        check(m.getItemModel().toString().equals("barra:armor_royal_chestplate"), "armour icon model");
        check(m.equippable.model.toString().equals("barra:armor_royal") && m.equippable.slot == EquipmentSlot.CHEST, "armour equippable model + slot");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().equippable == null && p.inv.hand.getItemMeta().getItemModel() == null, "armour reset restores vanilla");

        // armour on a sword refused
        p.inv.hand = new ItemStack(Material.DIAMOND_SWORD); run(sp, p, "armor_royal");
        check(last(p).contains("armour piece"), "armour skin refused on sword");

        // worn
        p.inv.armor = new ItemStack[]{ new ItemStack(Material.NETHERITE_BOOTS), null, new ItemStack(Material.NETHERITE_LEGGINGS), new ItemStack(Material.NETHERITE_HELMET) };
        run(sp, p, "armor_royal", "worn");
        check(last(p).contains("3 piece"), "worn applies to every armour piece");
        check(p.inv.armor[0].getItemMeta().equippable.slot == EquipmentSlot.FEET && p.inv.armor[2].getItemMeta().equippable.slot == EquipmentSlot.LEGS, "worn uses the right slots");
        run(sp, p, "reset", "worn");
        check(p.inv.armor[3].getItemMeta().equippable == null, "reset worn");

        // re-skin keeps original undo info
        p.perms.add("barracosmetics.armor_aqua");
        p.inv.hand = new ItemStack(Material.NETHERITE_HELMET);
        run(sp, p, "armor_royal"); run(sp, p, "armor_aqua");
        check(p.inv.hand.getItemMeta().equippable.model.toString().equals("barra:armor_aqua"), "can switch skins");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().equippable == null, "reset after switching still restores vanilla");

        // admin bypass + unknown id
        Player op = new Player(); op.perms.add("barraskins.admin"); op.inv.hand = new ItemStack(Material.DIAMOND_SWORD);
        run(sp, op, "sword_dragon");
        check(op.inv.hand.getItemMeta().getItemModel() != null, "admin can use any skin");
        run(sp, p, "nonsense"); check(last(p).contains("Unknown"), "unknown skin id");

        // list shows owned/locked
        p.msgs.clear(); run(sp, p, "list");
        check(p.msgs.stream().anyMatch(s -> s.startsWith("[owned] sword_void")) && p.msgs.stream().anyMatch(s -> s.startsWith("[locked] sword_dragon")), "list marks owned and locked");

        // resource pack on join
        JavaPlugin.CONFIG.put("resource-pack.url", "https://example.com/pack.zip");
        JavaPlugin.CONFIG.put("resource-pack.sha1", "d127ccd39d85422afbe9ed74f57e7387783e6509");
        Player j = new Player(); sp.onJoin(new PlayerJoinEvent(j));
        check("https://example.com/pack.zip".equals(j.pack) && j.packHash.length == 20 && (j.packHash[0] & 0xff) == 0xd1, "pack sent with decoded sha1");
        JavaPlugin.CONFIG.put("resource-pack.url", "");
        Player k = new Player(); sp.onJoin(new PlayerJoinEvent(k));
        check(k.pack == null, "no pack sent when url empty");

        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
