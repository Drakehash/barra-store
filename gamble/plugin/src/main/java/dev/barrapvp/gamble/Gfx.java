package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Money;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The things on the table: cards, chips, the coin, the revolver. With the resource pack each one is a picture (an item model of this plugin);
 * without it each is a plain item that still tells you what it is (the suit is the colour, the rank is the number on the stack).
 * The pack is used for a player when the config says so, or, on "auto", when that player's client reported loading a pack.
 */
final class Gfx {
    static final String NS = "gamble";

    private final GamblePlugin plugin;
    private final Map<UUID, Boolean> packLoaded = new HashMap<>();
    private final Map<UUID, Boolean> override = new HashMap<>();

    Gfx(GamblePlugin plugin) { this.plugin = plugin; }

    // ------------------------------------------------------------------ does this player see the pack?

    void packStatus(UUID id, boolean loaded) { packLoaded.put(id, loaded); }

    void forget(UUID id) { packLoaded.remove(id); override.remove(id); }

    /** /gamble models on|off|auto for one player: null goes back to what the config says. */
    void override(UUID id, Boolean value) { if (value == null) override.remove(id); else override.put(id, value); }

    Boolean overrideOf(UUID id) { return override.get(id); }

    boolean custom(Player p) {
        Boolean o = override.get(p.getUniqueId());
        if (o != null) return o;
        return switch (plugin.settings().customModels) {
            case "true" -> true;
            case "false" -> false;
            default -> packLoaded.getOrDefault(p.getUniqueId(), false);
        };
    }

    // ------------------------------------------------------------------ building items

    static NamespacedKey model(String name) { return new NamespacedKey(NS, name); }

    /** An item for this viewer: the picture {@code model} when they see the pack, else {@code plain} (with {@code plainAmount} on the stack). */
    ItemStack make(Player viewer, Material plain, int plainAmount, String model, Component name, List<Component> lore) {
        boolean pack = model != null && custom(viewer);
        ItemStack it = new ItemStack(plain, pack ? 1 : Math.max(1, Math.min(64, plainAmount)));
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name);
        if (lore != null && !lore.isEmpty()) meta.lore(lore);
        if (pack) meta.setItemModel(model(model));
        it.setItemMeta(meta);
        return it;
    }

    ItemStack plain(Material m, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name);
        if (lore != null && !lore.isEmpty()) meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    /** The empty pane that fills the table. */
    ItemStack pane(Material m) { return plain(m, Component.text(" "), null); }

    private static final Material[] SUIT_ITEM = {Material.GREEN_DYE, Material.BLUE_DYE, Material.RED_DYE, Material.BLACK_DYE};

    /** A card face up, as this viewer sees it. */
    ItemStack card(Player viewer, Card c) {
        TextColor color = c.red() ? NamedTextColor.RED : NamedTextColor.WHITE;
        Component name = Component.text(c.rankLabel() + c.suitSymbol(), color).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false);
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(c.fullName(), NamedTextColor.GRAY).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        return make(viewer, SUIT_ITEM[c.suit()], c.rank(), c.modelName(), name, lore);
    }

    /** A card face down. */
    ItemStack back(Player viewer, Component name) { return make(viewer, Material.PAPER, 1, "card_back", name, null); }

    private static final Material[] CHIP_ITEM = {Material.WHITE_DYE, Material.RED_DYE, Material.BLUE_DYE, Material.GREEN_DYE, Material.BLACK_DYE, Material.PURPLE_DYE, Material.ORANGE_DYE};

    /** A chip of the given size (index 0..6 in the list of chip sizes). */
    ItemStack chip(Player viewer, int index, int amount, Component name, List<Component> lore) {
        int i = Math.max(0, Math.min(CHIP_ITEM.length - 1, index));
        return make(viewer, CHIP_ITEM[i], amount, "chip_" + i, name, lore);
    }

    /** A player's head (their skin shows when the server can look it up). */
    ItemStack head(Player owner, int seat, Component name, List<Component> lore) {
        ItemStack it = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = it.getItemMeta();
        if (owner != null && meta instanceof org.bukkit.inventory.meta.SkullMeta sk) {
            try { sk.setOwningPlayer(owner); } catch (RuntimeException ignored) { }
        }
        meta.displayName(name);
        if (lore != null && !lore.isEmpty()) meta.lore(lore);
        it.setItemMeta(meta);
        return it;
    }

    String money(long cents) { return Money.format(cents, plugin.symbol()); }
}
