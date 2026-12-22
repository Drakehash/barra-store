package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Blackjack;
import dev.barrapvp.gamble.core.Blackjack.Action;
import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Deck;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Blackjack for two: both are dealt two cards, then one after the other each hits or stands, and the hand closest to 21 wins. A player sees their own
 * hand and ONE card of the other's; hits are dealt face down; everything is turned over at the end. Which player goes first is decided by chance.
 * Drink and drugs make the hands slip (hit instead of stand), the cards blur (some are misread) and the time shrink.
 */
final class BlackjackSession extends Session {
    static final int SIZE = 54, POT = 4, OPP_HEAD = 3, OPP_INFO = 5, CLOCK = 22, DECK = 31, MY_HEAD = 45, HIT = 48, INFO = 49, STAND = 50, CLOSE = 53;
    static final int OPP_FIRST = 10, MY_FIRST = 37, ROW = 7;

    private Blackjack bj;
    private final int[] shown = new int[2];       // how many cards of each hand have been dealt onto the table so far
    private boolean revealAll;
    private Blackjack.Result result;

    BlackjackSession(GamblePlugin plugin, Player a, Player b, long stake) { super(plugin, Settings.Game.BLACKJACK, a, b, stake); }

    /** The rules engine (for tests). */
    Blackjack engine() { return bj; }

    @Override int size() { return SIZE; }

    @Override Component title(int seat) { return plugin.comp(plugin.text("gui.bj-title"), "a", names[0], "b", names[1], "amount", money(stake)); }

    // ------------------------------------------------------------------ the deal

    @Override
    void begin() {
        refreshProfiles();
        bj = new Blackjack(new Deck(plugin.rng()), plugin.rng().nextInt(2));
        busy = true;
        for (int s = 0; s < 2; s++) { render(s); open(s); }
        each(p -> plugin.msg(p, "bj-start", "player", names[bj.firstActor()]));
        each(p -> Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.1f));
        // the deal goes seat 0, seat 1, seat 0, seat 1, as the engine dealt it
        int[] order = {0, 1, 0, 1};
        for (int i = 0; i < order.length; i++) {
            int seat = order[i];
            boolean last = i == order.length - 1;
            after(plugin.settings().dealTicks * (i + 1), () -> {
                shown[seat]++;
                dealSound();
                for (int s = 0; s < 2; s++) render(s);
                if (last) afterDeal();
            });
        }
    }

    private void dealSound() {
        each(p -> { Fx.sound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.3f); Fx.sound(p, Sound.BLOCK_WOOL_PLACE, 0.6f, 1.4f); });
    }

    private void afterDeal() {
        if (bj.finished()) { showdown(); return; }
        busy = false;
        beginTurn();
    }

    private void beginTurn() {
        int actor = bj.actor();
        startTurn(actor, plugin.settings().rules(game).turnSeconds());
        for (int s = 0; s < 2; s++) render(s);
        each(p -> plugin.msg(p, p.getUniqueId().equals(ids[actor]) ? "bj-your-turn" : "bj-their-turn", "player", names[actor], "seconds", String.valueOf(turnLeft)));
        Player a = player(actor);
        if (a != null) Fx.sound(a, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
    }

    // ------------------------------------------------------------------ drawing

    private int firstSlot(int viewer, int hand) { return viewer == hand ? MY_FIRST : OPP_FIRST; }

    /** One hand across a row of seven slots: all seven if they fit, else "+n more" and the last six. */
    private void drawHand(int viewer, int hand) {
        Player v = player(viewer);
        if (v == null) return;
        Gfx g = plugin.gfx();
        Inventory in = inv[viewer];
        int base = firstSlot(viewer, hand);
        List<Card> cards = bj.hand(hand);
        int n = Math.min(shown[hand], cards.size());
        for (int i = 0; i < ROW; i++) in.setItem(base + i, g.pane(Material.GREEN_STAINED_GLASS_PANE));
        int from = 0, at = 0;
        if (n > ROW) {
            from = n - (ROW - 1);
            in.setItem(base, g.plain(Material.PAPER, plugin.comp(plugin.text("gui.bj-more"), "count", String.valueOf(from)), null));
            at = 1;
        }
        for (int i = from; i < n; i++, at++) {
            boolean faceUp = viewer == hand || revealAll || i == 0;
            in.setItem(base + at, faceUp ? g.card(v, viewer == hand && !revealAll ? seen(viewer, cards.get(i)) : revealAll ? cards.get(i) : seen(viewer, cards.get(i)))
                : g.back(v, plugin.comp(plugin.text("gui.bj-hidden"))));
        }
    }

    /** The total of the cards on the table in front of this seat, as that seat reads them. */
    private int perceivedTotal(int seat) {
        List<Card> read = new ArrayList<>();
        List<Card> cards = bj.hand(seat);
        for (int i = 0; i < Math.min(shown[seat], cards.size()); i++) read.add(seen(seat, cards.get(i)));
        return Blackjack.total(read);
    }

    @Override
    void render(int seat) {
        Player v = player(seat);
        if (v == null || bj == null) return;
        Gfx g = plugin.gfx();
        Inventory in = inv[seat];
        int opp = 1 - seat;
        Material border = result == null ? Material.BLACK_STAINED_GLASS_PANE : outcomeFor(seat) > 0 ? Material.LIME_STAINED_GLASS_PANE : outcomeFor(seat) < 0 ? Material.RED_STAINED_GLASS_PANE : Material.YELLOW_STAINED_GLASS_PANE;
        for (int i = 0; i < SIZE; i++) in.setItem(i, g.pane(i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8 ? border : Material.GREEN_STAINED_GLASS_PANE));
        in.setItem(POT, g.chip(v, 3, 1, plugin.comp(plugin.text("gui.bj-pot"), "amount", money(pot())), plugin.lines("gui.bj-pot-lore", "stake", money(stake))));
        in.setItem(OPP_HEAD, g.head(player(opp), opp, plugin.comp(plugin.text("gui.bj-opp"), "player", names[opp]), plugin.lines("gui.bj-opp-lore", "cards", String.valueOf(Math.min(shown[opp], bj.cards(opp))))));
        in.setItem(MY_HEAD, g.head(v, seat, plugin.comp(plugin.text("gui.bj-me"), "player", names[seat]), impairLore(seat)));
        drawHand(seat, opp);
        drawHand(seat, seat);
        in.setItem(OPP_INFO, oppInfo(seat, opp));
        in.setItem(INFO, myInfo(seat));
        in.setItem(DECK, g.back(v, plugin.comp(plugin.text("gui.bj-deck"), "left", String.valueOf(52 - 4 - extraDrawn()))));
        drawControls(seat);
    }

    private int extraDrawn() { int n = 0; for (int s = 0; s < 2; s++) n += Math.max(0, bj.cards(s) - 2); return n; }

    private List<Component> impairLore(int seat) {
        List<Component> lore = new ArrayList<>();
        String label = dev.barrapvp.gamble.core.Impair.label(prof[seat]);
        if (!prof[seat].sober()) {
            lore.add(plugin.comp(plugin.text("gui.impaired-line"), "state", label));
            String what = dev.barrapvp.gamble.core.Impair.substances(prof[seat]);
            if (!what.isEmpty()) lore.add(plugin.comp(plugin.text("gui.impaired-what"), "what", what));
        }
        return lore;
    }

    private ItemStack oppInfo(int seat, int opp) {
        Gfx g = plugin.gfx();
        boolean done = bj.stood(opp) && shown[opp] >= bj.cards(opp);
        String status = result != null ? "gui.bj-opp-total" : done ? "gui.bj-opp-done" : bj.actor() == opp ? "gui.bj-opp-playing" : "gui.bj-opp-waiting";
        return g.plain(Material.PAPER, plugin.comp(plugin.text(status), "total", String.valueOf(bj.total(opp)), "player", names[opp]), null);
    }

    private ItemStack myInfo(int seat) {
        Gfx g = plugin.gfx();
        if (result != null) {
            int o = outcomeFor(seat);
            return g.plain(o > 0 ? Material.EMERALD : o < 0 ? Material.REDSTONE : Material.GOLD_INGOT, plugin.comp(plugin.text(o > 0 ? "gui.bj-won" : o < 0 ? "gui.bj-lost" : "gui.bj-push"),
                "mine", String.valueOf(bj.total(seat)), "theirs", String.valueOf(bj.total(1 - seat))), null);
        }
        if (bj.stood(seat) && shown[seat] >= bj.cards(seat)) {
            return g.plain(bj.busted(seat) ? Material.REDSTONE : Material.GOLD_INGOT, plugin.comp(plugin.text(bj.busted(seat) ? "gui.bj-bust" : "gui.bj-standing"), "total", String.valueOf(perceivedTotal(seat))), null);
        }
        boolean soft = false;
        return g.plain(Material.PAPER, plugin.comp(plugin.text("gui.bj-total"), "total", String.valueOf(perceivedTotal(seat))), null);
    }

    private void drawControls(int seat) {
        Gfx g = plugin.gfx();
        Inventory in = inv[seat];
        if (result != null) {
            in.setItem(HIT, g.pane(Material.BLACK_STAINED_GLASS_PANE));
            in.setItem(STAND, g.pane(Material.BLACK_STAINED_GLASS_PANE));
            in.setItem(CLOSE, g.plain(Material.BARRIER, plugin.comp(plugin.text("gui.close")), null));
            in.setItem(CLOCK, g.plain(Material.NETHER_STAR, plugin.comp(plugin.text("gui.bj-showdown"), "a", String.valueOf(bj.total(0)), "b", String.valueOf(bj.total(1)), "nameA", names[0], "nameB", names[1]), null));
            return;
        }
        boolean mine = bj.actor() == seat && !busy;
        if (mine) {
            in.setItem(HIT, g.plain(Material.LIME_CONCRETE, plugin.comp(plugin.text("gui.bj-hit")), plugin.lines("gui.bj-hit-lore")));
            in.setItem(STAND, g.plain(Material.RED_CONCRETE, plugin.comp(plugin.text("gui.bj-stand")), plugin.lines("gui.bj-stand-lore")));
        } else {
            in.setItem(HIT, g.pane(Material.BLACK_STAINED_GLASS_PANE));
            in.setItem(STAND, g.pane(Material.BLACK_STAINED_GLASS_PANE));
        }
        int actor = bj.actor();
        in.setItem(CLOCK, actor < 0 || turnSeat < 0 ? g.pane(Material.GREEN_STAINED_GLASS_PANE)
            : actor == seat ? g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.bj-clock"), "seconds", String.valueOf(Math.max(0, turnLeft))), null)
            : g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.bj-waiting"), "player", names[actor], "seconds", String.valueOf(Math.max(0, turnLeft))), null));
    }

    @Override
    void onSecond() {
        if (bj == null || result != null) return;
        for (int s = 0; s < 2; s++) {
            if (player(s) == null) continue;
            drawControls(s);
            if (turnSeat == s && !busy && turnLeft <= 10 && turnLeft > 0) Fx.bar(player(s), plugin.comp(plugin.text("gui.bj-bar"), "seconds", String.valueOf(turnLeft)));
        }
    }

    // ------------------------------------------------------------------ playing

    @Override
    void click(int seat, int slot, ClickType type) {
        if (result != null || over) { if (slot == CLOSE) { Player p = player(seat); if (p != null) p.closeInventory(); } return; }
        if (busy || bj.actor() != seat) return;
        if (slot != HIT && slot != STAND) return;
        Action meant = slot == HIT ? Action.HIT : Action.STAND;
        Action did = meant;
        if (fumbles(seat)) {
            did = meant == Action.HIT ? Action.STAND : Action.HIT;
            Player p = player(seat);
            if (p != null) {
                plugin.msg(p, "bj-fumble", "meant", plugin.text(meant == Action.HIT ? "gui.bj-word-hit" : "gui.bj-word-stand"), "did", plugin.text(did == Action.HIT ? "gui.bj-word-hit" : "gui.bj-word-stand"));
                Fx.sound(p, Sound.ENTITY_PLAYER_BURP, 0.8f, 0.7f);
            }
        }
        apply(seat, did);
    }

    @Override
    void onTimeout(int seat) {
        each(p -> plugin.msg(p, "bj-timeout", "player", names[seat]));
        apply(seat, Action.STAND);
    }

    private void apply(int seat, Action action) {
        stopTurn();
        busy = true;
        Card drawn = bj.act(seat, action);
        if (action == Action.STAND) {
            each(p -> plugin.msg(p, "bj-stand", "player", names[seat]));
            each(p -> Fx.sound(p, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 1f, 0.8f));
            afterMove(seat);
            return;
        }
        each(p -> plugin.msg(p, "bj-hit", "player", names[seat]));
        after(plugin.settings().dealTicks, () -> {
            shown[seat]++;
            dealSound();
            for (int s = 0; s < 2; s++) render(s);
            Player p = player(seat);
            if (p != null && bj.busted(seat)) { plugin.msg(p, "bj-bust-you"); Fx.sound(p, Sound.ENTITY_VILLAGER_HURT, 1f, 0.7f); }
            afterMove(seat);
        });
    }

    private void afterMove(int seat) {
        after(plugin.settings().dealTicks, () -> {
            if (bj.finished()) { showdown(); return; }
            busy = false;
            if (bj.stood(seat) && bj.actor() != seat) each(p -> { if (!p.getUniqueId().equals(ids[seat])) plugin.msg(p, "bj-opp-done", "player", names[seat]); });
            beginTurn();
        });
    }

    // ------------------------------------------------------------------ the end

    /** +1 when this seat won, -1 when it lost, 0 for a push. */
    private int outcomeFor(int seat) {
        if (result == null || result == Blackjack.Result.PUSH) return 0;
        return (result == Blackjack.Result.WIN0) == (seat == 0) ? 1 : -1;
    }

    private void showdown() {
        busy = true;
        stopTurn();
        each(p -> plugin.msg(p, "bj-showdown"));
        each(p -> Fx.sound(p, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f));
        for (int s = 0; s < 2; s++) { shown[s] = bj.cards(s); }
        revealAll = true;
        for (int s = 0; s < 2; s++) render(s);
        after(30, this::finish);
    }

    private void finish() {
        result = bj.result();
        busy = false;
        over = true;
        plugin.ended(this);
        int winner = result == Blackjack.Result.PUSH ? -1 : result == Blackjack.Result.WIN0 ? 0 : 1;
        if (winner < 0) payPush(); else payWinner(winner);
        for (int s = 0; s < 2; s++) render(s);
        String detail = plugin.text("messages.bj-detail").replace("<a>", names[0] + " " + bj.total(0) + (bj.natural(0) ? " (blackjack)" : bj.busted(0) ? " (bust)" : ""))
            .replace("<b>", names[1] + " " + bj.total(1) + (bj.natural(1) ? " (blackjack)" : bj.busted(1) ? " (bust)" : ""));
        announce(winner, detail);
    }

    @Override
    void leave(int seat, boolean loggedOff) {
        if (over) return;
        if (bj != null && bj.finished()) {
            // the last card is already down: the cards decide who wins, not who walked away (a player who drops off in the second before the showdown still wins a won hand)
            for (int s = 0; s < 2; s++) shown[s] = bj.cards(s);
            revealAll = true;
            finish();
            Player gone = player(seat);
            if (gone != null && !loggedOff) gone.closeInventory();
            return;
        }
        // walking away from the table forfeits the hand
        over = true;
        busy = false;
        result = seat == 0 ? Blackjack.Result.WIN1 : Blackjack.Result.WIN0;
        plugin.ended(this);
        payWinner(1 - seat);
        revealAll = true;
        for (int s = 0; s < 2; s++) { shown[s] = bj.cards(s); if (s != seat) render(s); }
        Player stays = player(1 - seat);
        if (stays != null) {
            plugin.msg(stays, "forfeit-win", "player", names[seat]);
            Fx.title(stays, plugin.comp(plugin.text("messages.title-win")), plugin.comp(plugin.text("messages.subtitle-win"), "amount", money(pot() - taxOn(pot()) - stake)), 5, 60, 15);
            Fx.sound(stays, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
        Player left = player(seat);
        if (left != null && !loggedOff) { plugin.msg(left, "forfeit-lose"); left.closeInventory(); }
    }
}
