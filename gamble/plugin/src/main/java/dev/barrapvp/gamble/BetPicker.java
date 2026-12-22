package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Money;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;

import java.util.List;
import java.util.UUID;

/**
 * The chip picker: when a request has no amount, the player builds the stake by clicking chips (left click adds one, right click takes one away,
 * shift does five at a time), then confirms. Nothing is taken from anybody here; the money only moves when the other player accepts.
 */
final class BetPicker {
    static final int SLOT_INFO = 4, FIRST_CHIP = 10, SLOT_CANCEL = 18, SLOT_CLEAR = 20, SLOT_TOTAL = 22, SLOT_OK = 24;

    final GamblePlugin plugin;
    final Player owner;
    final UUID target;
    final String targetName;
    final Settings.Game game;
    private final GambleHolder holder;
    private final Inventory inv;
    private long amount;

    BetPicker(GamblePlugin plugin, Player owner, Player target, Settings.Game game) {
        this.plugin = plugin;
        this.owner = owner;
        this.target = target.getUniqueId();
        this.targetName = target.getName();
        this.game = game;
        this.holder = new GambleHolder(this);
        this.inv = Bukkit.createInventory(holder, 27, plugin.comp(plugin.text("gui.picker-title"), "game", plugin.gameName(game), "player", targetName));
        holder.set(inv);
    }

    long amount() { return amount; }

    void open() {
        plugin.pickers.put(owner.getUniqueId(), this);
        render();
        owner.openInventory(inv);
    }

    private Settings.GameRules rules() { return plugin.settings().rules(game); }

    void render() {
        Gfx g = plugin.gfx();
        ItemStackFill.fill(inv, g.pane(Material.BLACK_STAINED_GLASS_PANE));
        inv.setItem(SLOT_INFO, g.plain(Material.PAPER, plugin.comp(plugin.text("gui.picker-info"), "game", plugin.gameName(game), "player", targetName),
            plugin.lines("gui.picker-info-lore", "min", plugin.money(rules().minStake()), "max", plugin.money(rules().maxStake()))));
        List<Long> chips = plugin.settings().chips;
        for (int i = 0; i < chips.size(); i++) {
            inv.setItem(FIRST_CHIP + i, g.chip(owner, i, 1, plugin.comp(plugin.text("gui.picker-chip"), "amount", plugin.money(chips.get(i))), plugin.lines("gui.picker-chip-lore", "amount", plugin.money(chips.get(i)))));
        }
        inv.setItem(SLOT_CANCEL, g.plain(Material.BARRIER, plugin.comp(plugin.text("gui.picker-cancel")), null));
        inv.setItem(SLOT_CLEAR, g.plain(Material.HOPPER, plugin.comp(plugin.text("gui.picker-clear")), null));
        inv.setItem(SLOT_TOTAL, g.plain(Material.GOLD_INGOT, plugin.comp(plugin.text("gui.picker-total"), "amount", plugin.money(amount)), null));
        boolean enough = amount >= rules().minStake();
        inv.setItem(SLOT_OK, g.plain(enough ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
            plugin.comp(plugin.text(enough ? "gui.picker-ok" : "gui.picker-ok-low"), "amount", plugin.money(amount), "min", plugin.money(rules().minStake())), null));
    }

    void click(int slot, ClickType type) {
        List<Long> chips = plugin.settings().chips;
        int i = slot - FIRST_CHIP;
        if (i >= 0 && i < chips.size()) {
            long step = chips.get(i) * (type == ClickType.SHIFT_LEFT || type == ClickType.SHIFT_RIGHT ? 5 : 1);
            boolean add = type == ClickType.LEFT || type == ClickType.SHIFT_LEFT;
            amount = add ? Math.min(rules().maxStake(), amount + step) : Math.max(0, amount - step);
            Fx.sound(owner, org.bukkit.Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, add ? 1.4f : 0.9f);
            render();
        } else if (slot == SLOT_CLEAR) {
            amount = 0;
            render();
        } else if (slot == SLOT_CANCEL) {
            plugin.closePicker(owner);
        } else if (slot == SLOT_OK) {
            if (amount < rules().minStake()) { plugin.msg(owner, "stake-low", "min", plugin.money(rules().minStake())); return; }
            Player to = Bukkit.getPlayer(target);
            plugin.closePicker(owner);
            if (to == null) { plugin.msg(owner, "player-not-found", "player", targetName); return; }
            plugin.sendRequest(owner, to, game, amount);
        }
    }

    /** Small helper so the fill loop is written once. */
    private static final class ItemStackFill {
        static void fill(Inventory inv, org.bukkit.inventory.ItemStack pane) {
            for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane.clone());
        }
    }
}
