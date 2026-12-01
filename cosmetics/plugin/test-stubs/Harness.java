package dev.barrapvp.cosmetics;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Runs the /skin logic against Bukkit stand-ins. */
public class Harness {
    static int fails = 0;
    static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }
    static String last(Player p) { return p.msgs.get(p.msgs.size() - 1); }
    static void run(SkinManager sm, Player p, String... a) { sm.handle(p, a); }

    public static void main(String[] x) {
        SkinManager sp = new SkinManager();
        Player p = new Player();

        p.inv.hand = new ItemStack(Material.DIAMOND_SWORD);
        run(sp, p, "sword_void");
        check(last(p).contains("don't own") && p.inv.hand.getItemMeta().getItemModel() == null, "locked skin refused");

        p.perms.add("barracosmetics.sword_void");
        run(sp, p, "sword_void");
        check(p.inv.hand.getItemMeta().getItemModel().toString().equals("barra:sword_void"), "weapon skin sets item_model");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().getItemModel() == null, "reset clears item_model");

        p.inv.hand = new ItemStack(Material.DIAMOND_AXE); run(sp, p, "sword_void");
        check(last(p).contains("swords"), "weapon skin refused on axe");
        p.inv.hand = new ItemStack(Material.AIR); run(sp, p, "sword_void");
        check(last(p).contains("Hold"), "refused with empty hand");

        p.perms.add("barracosmetics.armor_royal");
        p.inv.hand = new ItemStack(Material.NETHERITE_CHESTPLATE);
        run(sp, p, "armor_royal");
        var m = p.inv.hand.getItemMeta();
        check(m.getItemModel().toString().equals("barra:armor_royal_chestplate"), "armour icon model");
        check(m.equippable.model.toString().equals("barra:armor_royal") && m.equippable.slot == EquipmentSlot.CHEST, "armour equippable model + slot");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().equippable == null && p.inv.hand.getItemMeta().getItemModel() == null, "armour reset restores vanilla");

        p.inv.hand = new ItemStack(Material.DIAMOND_SWORD); run(sp, p, "armor_royal");
        check(last(p).contains("armour piece"), "armour skin refused on sword");

        p.inv.armor = new ItemStack[]{ new ItemStack(Material.NETHERITE_BOOTS), null, new ItemStack(Material.NETHERITE_LEGGINGS), new ItemStack(Material.NETHERITE_HELMET) };
        run(sp, p, "armor_royal", "worn");
        check(last(p).contains("3 piece"), "worn applies to every armour piece");
        check(p.inv.armor[0].getItemMeta().equippable.slot == EquipmentSlot.FEET && p.inv.armor[2].getItemMeta().equippable.slot == EquipmentSlot.LEGS, "worn uses the right slots");
        run(sp, p, "reset", "worn");
        check(p.inv.armor[3].getItemMeta().equippable == null, "reset worn");

        p.perms.add("barracosmetics.armor_aqua");
        p.inv.hand = new ItemStack(Material.NETHERITE_HELMET);
        run(sp, p, "armor_royal"); run(sp, p, "armor_aqua");
        check(p.inv.hand.getItemMeta().equippable.model.toString().equals("barra:armor_aqua"), "can switch skins");
        run(sp, p, "reset");
        check(p.inv.hand.getItemMeta().equippable == null, "reset after switching still restores vanilla");

        Player op = new Player(); op.perms.add("barracosmetics.admin"); op.inv.hand = new ItemStack(Material.DIAMOND_SWORD);
        run(sp, op, "sword_dragon");
        check(op.inv.hand.getItemMeta().getItemModel() != null, "admin can use any skin");
        run(sp, p, "nonsense"); check(last(p).contains("Unknown"), "unknown skin id");

        p.msgs.clear(); run(sp, p, "list");
        check(p.msgs.stream().anyMatch(s -> s.startsWith("[owned] sword_void")) && p.msgs.stream().anyMatch(s -> s.startsWith("[locked] sword_dragon")), "list marks owned and locked");

        check(SkinManager.isSkinId("SWORD_VOID") && !SkinManager.isSkinId("flame_trail"), "isSkinId");
        check(sp.complete(new String[]{"sw"}).equals(java.util.List.of("sword_frostbite", "sword_inferno", "sword_void", "sword_dragon")), "tab completion");

        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED");
        System.exit(fails == 0 ? 0 : 1);
    }
}
