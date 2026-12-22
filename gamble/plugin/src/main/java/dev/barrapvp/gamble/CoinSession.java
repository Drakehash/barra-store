package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Coin;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * A coin flip: the player who was asked calls heads or tails, the coin spins in the air, and whoever called right takes the pot. Nobody can change
 * how the coin lands. Walking away before the call gives both stakes back; once the coin is in the air it lands whatever anybody does.
 */
final class CoinSession extends Session {
    private enum Phase { CALLING, FLIPPING, DONE }

    static final int SIZE = 27, POT = 4, HEAD0 = 11, COIN = 13, HEAD1 = 15, BTN_HEADS = 20, CLOCK = 22, BTN_TAILS = 24, CLOSE = 26;
    private static final int[] GAPS = {2, 2, 2, 2, 2, 3, 3, 3, 4, 4, 5, 6, 7, 9};
    private static final int CALLER = 1;     // the player who was asked calls it

    private Phase phase = Phase.CALLING;
    private boolean callHeads;
    private boolean landedHeads;
    private int winner = -1;
    private int frame;

    CoinSession(GamblePlugin plugin, Player a, Player b, long stake) { super(plugin, Settings.Game.COINFLIP, a, b, stake); }

    /** What the coin landed on, once it has been called (for tests). */
    boolean landedHeads() { return landedHeads; }

    /** The seat that won, or -1 while the coin is not down (for tests). */
    int winnerSeat() { return phase == Phase.DONE ? winner : -1; }

    @Override int size() { return SIZE; }

    @Override Component title(int seat) { return plugin.comp(plugin.text("gui.coin-title"), "a", names[0], "b", names[1], "amount", money(stake)); }

    @Override
    void begin() {
        refreshProfiles();
        startTurn(CALLER, plugin.settings().rules(game).turnSeconds());
        for (int s = 0; s < 2; s++) { render(s); open(s); }
        each(p -> Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f));
        each(p -> { if (p.getUniqueId().equals(ids[CALLER])) plugin.msg(p, "coin-call-now"); else plugin.msg(p, "coin-waiting-call", "player", names[CALLER]); });
    }

    // ------------------------------------------------------------------ drawing

    private ItemStack coinFace(Player v, int step) {
        // one full turn of the coin in four pictures: heads, edge, tails, edge
        int k = Math.floorMod(step, 4);
        return switch (k) {
            case 0 -> face(v, true);
            case 2 -> face(v, false);
            default -> plugin.gfx().make(v, Material.STICK, 1, "coin_edge", plugin.comp(plugin.text("gui.coin-spin")), null);
        };
    }

    private ItemStack face(Player v, boolean heads) {
        return heads ? plugin.gfx().make(v, Material.GOLD_NUGGET, 1, "coin_heads", plugin.comp(plugin.text("gui.coin-heads")), null)
            : plugin.gfx().make(v, Material.IRON_NUGGET, 1, "coin_tails", plugin.comp(plugin.text("gui.coin-tails")), null);
    }

    @Override
    void render(int seat) {
        Player v = player(seat);
        if (v == null) return;
        Gfx g = plugin.gfx();
        org.bukkit.inventory.Inventory in = inv[seat];
        Material border = phase == Phase.DONE ? (winner == seat ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE) : Material.YELLOW_STAINED_GLASS_PANE;
        for (int i = 0; i < SIZE; i++) in.setItem(i, g.pane(i < 9 || i >= 18 || i % 9 == 0 || i % 9 == 8 ? border : Material.GREEN_STAINED_GLASS_PANE));
        in.setItem(POT, g.chip(v, 3, 1, plugin.comp(plugin.text("gui.coin-pot"), "amount", money(pot())), plugin.lines("gui.coin-pot-lore", "stake", money(stake))));
        in.setItem(HEAD0, head(seat, 0));
        in.setItem(HEAD1, head(seat, 1));
        if (phase == Phase.CALLING) in.setItem(COIN, face(v, true));
        else if (phase == Phase.FLIPPING) in.setItem(COIN, coinFace(v, frame));
        else in.setItem(COIN, face(v, landedHeads));
        if (phase == Phase.CALLING && seat == CALLER) {
            in.setItem(BTN_HEADS, g.plain(Material.GOLD_BLOCK, plugin.comp(plugin.text("gui.coin-button-heads")), plugin.lines("gui.coin-button-lore")));
            in.setItem(BTN_TAILS, g.plain(Material.IRON_BLOCK, plugin.comp(plugin.text("gui.coin-button-tails")), plugin.lines("gui.coin-button-lore")));
        }
        in.setItem(CLOCK, clock(seat));
        if (phase == Phase.DONE) in.setItem(CLOSE, g.plain(Material.BARRIER, plugin.comp(plugin.text("gui.close")), null));
    }

    private ItemStack clock(int seat) {
        Gfx g = plugin.gfx();
        return switch (phase) {
            case CALLING -> seat == CALLER ? g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.coin-calling"), "seconds", String.valueOf(Math.max(0, turnLeft))), null)
                : g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.coin-waiting"), "player", names[CALLER]), null);
            case FLIPPING -> g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.coin-flipping")), null);
            case DONE -> g.plain(winner == seat ? Material.EMERALD : Material.REDSTONE,
                plugin.comp(plugin.text(winner == seat ? "gui.coin-won" : "gui.coin-lost"), "result", landedHeads ? plugin.text("gui.coin-word-heads") : plugin.text("gui.coin-word-tails")), null);
        };
    }

    private ItemStack head(int viewer, int who) {
        String call = phase == Phase.CALLING ? "" : (who == CALLER ? callHeads : !callHeads) ? plugin.text("gui.coin-word-heads") : plugin.text("gui.coin-word-tails");
        List<Component> lore = phase == Phase.CALLING ? plugin.lines("gui.coin-head-lore-waiting", "stake", money(stake)) : plugin.lines("gui.coin-head-lore", "stake", money(stake), "call", call);
        Player owner = player(who);
        return plugin.gfx().head(owner, who, plugin.comp(plugin.text("gui.coin-head"), "player", names[who]), lore);
    }

    // ------------------------------------------------------------------ play

    @Override
    void click(int seat, int slot, ClickType type) {
        if (phase == Phase.DONE) { if (slot == CLOSE) closeFor(seat); return; }
        if (phase != Phase.CALLING || seat != CALLER) return;
        if (slot == BTN_HEADS) call(true);
        else if (slot == BTN_TAILS) call(false);
    }

    private void closeFor(int seat) { Player p = player(seat); if (p != null) p.closeInventory(); }

    @Override
    void onTimeout(int seat) {
        each(p -> plugin.msg(p, "coin-timeout", "player", names[CALLER]));
        call(plugin.rng().nextBoolean());
    }

    @Override
    void onSecond() {
        if (phase == Phase.CALLING) for (int s = 0; s < 2; s++) { Player p = player(s); if (p != null) inv[s].setItem(CLOCK, clock(s)); }
    }

    private void call(boolean heads) {
        stopTurn();
        callHeads = heads;
        landedHeads = Coin.heads(plugin.rng());
        winner = landedHeads == callHeads ? CALLER : 1 - CALLER;
        phase = Phase.FLIPPING;
        busy = true;
        each(p -> plugin.msg(p, "coin-called", "player", names[CALLER], "side", heads ? plugin.text("gui.coin-word-heads") : plugin.text("gui.coin-word-tails")));
        each(p -> Fx.sound(p, Sound.ENTITY_ARROW_SHOOT, 0.8f, 1.6f));
        frame = 0;
        for (int s = 0; s < 2; s++) render(s);
        spin(0);
    }

    /** One picture of the spinning coin, then the next after a longer pause, until it lands. */
    private void spin(int n) {
        if (n >= GAPS.length) { land(); return; }
        after(GAPS[n], () -> {
            frame++;
            int last = GAPS.length - 1;
            if (n == last - 1) frame = landedHeads ? 4 : 6;       // the last pictures settle on the face it lands on
            for (int s = 0; s < 2; s++) {
                Player v = player(s);
                if (v != null) inv[s].setItem(COIN, n >= last ? face(v, landedHeads) : coinFace(v, frame));
            }
            each(p -> Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_HAT, 0.7f, 0.8f + 0.05f * n));
            spin(n + 1);
        });
    }

    private void land() {
        busy = false;
        phase = Phase.DONE;
        over = true;
        plugin.ended(this);
        payWinner(winner);
        for (int s = 0; s < 2; s++) render(s);
        each(p -> Fx.sound(p, Sound.ENTITY_ITEM_PICKUP, 1f, 0.7f));
        announce(winner, plugin.text("messages.coin-landed").replace("<side>", landedHeads ? plugin.text("gui.coin-word-heads") : plugin.text("gui.coin-word-tails")));
        for (int s = 0; s < 2; s++) { Player p = player(s); if (p != null) Fx.burst(p, winner == s ? Particle.HAPPY_VILLAGER : Particle.SMOKE, 20, 0.6, 0.02, 1.4); }
    }

    // ------------------------------------------------------------------ leaving

    @Override
    void leave(int seat, boolean loggedOff) {
        if (over) return;
        if (phase == Phase.CALLING) {
            // nothing has been decided yet: both get their stake back
            over = true;
            plugin.bank().refund(id);
            plugin.ended(this);
            each(p -> plugin.msg(p, "left-before-start", "player", names[seat]));
            each(p -> { if (p.getOpenInventory().getTopInventory().getHolder() instanceof GambleHolder) p.closeInventory(); });
            plugin.logGame(this, names[seat] + " left before the call: stakes returned");
        } else if (!loggedOff) {
            Player p = player(seat);
            if (p != null) plugin.msg(p, "coin-in-the-air");
        }
    }
}
