package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Hands;
import dev.barrapvp.gamble.core.Holdem;
import dev.barrapvp.gamble.core.Holdem.Kind;
import dev.barrapvp.gamble.core.Holdem.Legal;
import dev.barrapvp.gamble.core.Holdem.Move;
import dev.barrapvp.gamble.core.Impair;
import dev.barrapvp.gamble.core.PokerMatch;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Heads-up Texas hold'em as a match: both players buy in for the stake, hands are played with blinds until one player has all the chips, the hand
 * limit is reached or somebody leaves, and whatever chips each has at the end is paid out (one chip is one cent). Each player sees their own two
 * cards and the board; the other player's cards stay face down until a showdown. Drink and drugs make a hand slip onto the next button and make
 * cards misread (the "You have" line reads the misread cards too).
 */
final class PokerSession extends Session {
    static final int SIZE = 54;
    static final int OPP_HEAD = 1, OPP_STACK = 2, OPP_BET = 3, POT = 4, HAND_INFO = 6, CLOCK = 7;
    static final int OPP_BUTTON = 11;
    static final int[] OPP_CARD = {12, 14};
    static final int[] BOARD = {20, 21, 22, 23, 24};
    static final int LAST = 31, HINT = 33;
    static final int MY_BUTTON = 38, MY_BET = 42;
    static final int[] MY_CARD = {39, 41};
    static final int MY_HEAD = 45, MY_STACK = 46, FOLD = 47, CALL = 48, RAISE0 = 49, RAISE_SLOTS = 4, CLOSE = 53;

    /** A button the player can press right now. */
    record Act(int slot, Move move, String key) {}

    private PokerMatch match;
    private Holdem hand;
    private int shownBoard;
    private final int[] dealt = new int[2];
    /** False while the board is still being turned over after the last bet: the stacks and the pot are shown as they were before the result. */
    private boolean revealed = true;
    private boolean showdownOpen;
    private boolean waiting;
    private int pause;
    private int lastSeat = -1;
    private String lastKind = "";
    private long lastAmount;
    private String resultText = "";
    private int resultFor = -2;          // the winner of the hand last played: 0, 1, -1 a split, -2 none yet
    private long resultGain;
    private int matchWinner = -2;

    PokerSession(GamblePlugin plugin, Player a, Player b, long stake) { super(plugin, Settings.Game.POKER, a, b, stake); }

    /** The rules engine (for tests). */
    PokerMatch engine() { return match; }

    @Override int size() { return SIZE; }

    @Override Component title(int seat) { return plugin.comp(plugin.text("gui.pk-title"), "a", names[0], "b", names[1], "amount", money(stake)); }

    @Override
    long viewSeed() { return seed + 0x9E3779B97F4A7C15L * (match == null ? 0 : match.handNo()); }

    // ------------------------------------------------------------------ the match and its hands

    @Override
    void begin() {
        refreshProfiles();
        Settings st = plugin.settings();
        long bb = Math.max(2, stake / st.pokerBlindDivisor);
        match = new PokerMatch(stake, stake, bb, st.pokerMaxHands, plugin.rng().nextInt(2), plugin.rng());
        busy = true;
        for (int s = 0; s < 2; s++) { render(s); open(s); }
        each(p -> {
            plugin.msg(p, "pk-start", "amount", money(stake), "sb", money(match.smallBlind()), "bb", money(match.bigBlind()),
                "hands", st.pokerMaxHands > 0 ? String.valueOf(st.pokerMaxHands) : plugin.text("gui.pk-unlimited"));
            Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.0f);
            Fx.sound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 1.0f);
        });
        after(30, this::nextHand);
    }

    private void nextHand() {
        if (match.over()) { finishMatch(); return; }
        hand = match.startHand();
        shownBoard = 0;
        dealt[0] = dealt[1] = 0;
        revealed = false;
        showdownOpen = false;
        waiting = false;
        lastSeat = -1;
        lastKind = "blinds";
        resultFor = -2;
        busy = true;
        stopTurn();
        refreshProfiles();
        int button = hand.button();
        each(p -> plugin.msg(p, "pk-hand-start", "hand", String.valueOf(match.handNo()), "dealer", names[button], "other", names[1 - button],
            "sb", money(match.smallBlind()), "bb", money(match.bigBlind())));
        for (int s = 0; s < 2; s++) render(s);
        // the cards go out one at a time, the big blind first
        int[] order = {1 - button, button, 1 - button, button};
        int gap = plugin.settings().dealTicks;
        for (int i = 0; i < order.length; i++) {
            int seat = order[i];
            after(gap * (i + 1), () -> {
                dealt[seat]++;
                each(p -> { Fx.sound(p, Sound.ITEM_BOOK_PAGE_TURN, 0.9f, 1.3f); Fx.sound(p, Sound.BLOCK_WOOL_PLACE, 0.5f, 1.5f); });
                for (int s = 0; s < 2; s++) render(s);
            });
        }
        after(gap * (order.length + 1), this::proceed);
    }

    /** After anything happened to the hand: turn over the board cards that are not shown yet, then either end the hand or ask the next player. */
    private void proceed() {
        if (hand == null) return;
        if (shownBoard < hand.board().size()) {
            shownBoard++;
            int more = hand.board().size() - shownBoard;
            boolean streetEnds = shownBoard == 3 || shownBoard == 4;
            each(p -> {
                Fx.sound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.9f);
                Fx.sound(p, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 0.8f, 1.2f);
            });
            for (int s = 0; s < 2; s++) render(s);
            // the next street of an all-in run-out comes after a pause for suspense
            int wait = more > 0 && streetEnds ? 24 : plugin.settings().dealTicks;
            after(wait, this::proceed);
            return;
        }
        if (hand.finished()) { endHand(); return; }
        busy = false;
        beginTurn(hand.toAct());
    }

    private void beginTurn(int seat) {
        Legal l = hand.legal(seat);
        if (!l.fold() && !l.check() && !l.call() && !l.raise()) {
            // cannot happen with the rules in Holdem, but a table that cannot move must not hold two players and their money for ever
            plugin.getLogger().severe("Poker table " + id + ": seat " + seat + " has nothing to do. The game is cancelled and the stakes are paid back.");
            cancel();
            return;
        }
        startTurn(seat, plugin.settings().rules(game).turnSeconds());
        for (int s = 0; s < 2; s++) render(s);
        Player p = player(seat);
        if (p != null) {
            plugin.msg(p, "pk-your-turn", "seconds", String.valueOf(turnLeft));
            Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.5f);
        }
        Player o = player(1 - seat);
        if (o != null) plugin.msg(o, "pk-their-turn", "player", names[seat]);
    }

    // ------------------------------------------------------------------ the numbers on the table

    /** The chips a seat has behind. While the board is still being turned over after the last bet this is what they had before the pot was paid. */
    private long behind(int seat) {
        if (hand == null) return match.chips(seat);
        if (hand.finished() && !revealed) return hand.startingStack(seat) - hand.committed(seat);
        return hand.stack(seat);
    }

    private long betNow(int seat) { return hand == null || hand.finished() ? 0 : hand.bet(seat); }

    private long potNow() {
        if (hand == null) return 0;
        if (hand.finished()) return revealed ? 0 : hand.committed(0) + hand.committed(1);
        return hand.pot();
    }

    // ------------------------------------------------------------------ the buttons

    /** What the seat can press now, in the order of the slots. Raise buttons are min, half the pot, the pot and the most it can bet; ones that come to the same amount are one button. */
    List<Act> actions(int seat) {
        List<Act> out = new ArrayList<>();
        if (hand == null || hand.finished() || hand.toAct() != seat) return out;
        Legal l = hand.legal(seat);
        if (l.fold()) out.add(new Act(FOLD, Move.fold(), "fold"));
        if (l.check()) out.add(new Act(CALL, Move.check(), "check"));
        if (l.call()) out.add(new Act(CALL, Move.call(), "call"));
        if (l.raise()) {
            long cur = hand.currentBet(), pot = hand.pot(), toCall = hand.toCall(seat);
            long lo = l.minRaiseTo(), hi = l.maxRaiseTo();
            // later entries win when two come to the same amount, so the biggest bet is always called "max" and the smallest "min"
            long[] to = {cur + (pot + toCall) / 2, cur + pot + toCall, lo, hi};
            String[] key = {"half", "pot", "min", "max"};
            TreeMap<Long, String> amounts = new TreeMap<>();
            for (int i = 0; i < to.length; i++) {
                long t = Math.max(lo, Math.min(hi, to[i]));
                if (t > cur) amounts.put(t, key[i]);
            }
            int slot = RAISE0;
            for (Map.Entry<Long, String> e : amounts.entrySet()) {
                if (slot >= RAISE0 + RAISE_SLOTS) break;
                out.add(new Act(slot++, Move.raiseTo(e.getKey()), e.getValue()));
            }
        }
        return out;
    }

    /** A slipping hand lands on the neighbouring button: index {@code i} of {@code n} becomes the one next to it. */
    static int slip(int i, int n, boolean right) {
        if (n < 2) return i;
        if (i <= 0) return 1;
        if (i >= n - 1) return n - 2;
        return right ? i + 1 : i - 1;
    }

    @Override
    void click(int seat, int slot, ClickType type) {
        if (over) { if (slot == CLOSE) { Player p = player(seat); if (p != null) p.closeInventory(); } return; }
        if (busy || hand == null || hand.finished() || hand.toAct() != seat) return;
        List<Act> acts = actions(seat);
        int pressed = -1;
        for (int i = 0; i < acts.size(); i++) if (acts.get(i).slot() == slot) pressed = i;
        if (pressed < 0) return;
        int did = pressed;
        if (fumbles(seat)) did = slip(pressed, acts.size(), plugin.rng().nextBoolean());
        if (did != pressed) {
            Player p = player(seat);
            if (p != null) {
                plugin.msg(p, "pk-fumble", "meant", plugin.text("gui.pk-word-" + acts.get(pressed).key()), "did", plugin.text("gui.pk-word-" + acts.get(did).key()));
                Fx.sound(p, Sound.ENTITY_PLAYER_BURP, 0.8f, 0.7f);
            }
        }
        apply(seat, acts.get(did).move());
    }

    @Override
    void onTimeout(int seat) {
        each(p -> plugin.msg(p, "pk-timeout", "player", names[seat]));
        if (hand == null || hand.finished() || hand.toAct() != seat) return;
        Legal l = hand.legal(seat);
        apply(seat, l.check() ? Move.check() : Move.fold());
    }

    private void apply(int seat, Move m) {
        Legal l = hand.legal(seat);
        long amount = 0;
        boolean allIn = false;
        switch (m.kind()) {
            case CALL -> { amount = l.callAmount(); allIn = l.callAmount() >= hand.stack(seat); }
            case RAISE -> { amount = m.to(); allIn = m.to() - hand.bet(seat) >= hand.stack(seat); }
            default -> { }
        }
        try {
            hand.act(seat, m);
        } catch (IllegalStateException e) {
            plugin.getLogger().warning("Poker table " + id + ": " + m + " was refused (" + e.getMessage() + ")");
            return;      // nothing changed: the same player is still to act
        }
        stopTurn();
        busy = true;
        match.afterMove();
        lastSeat = seat;
        lastKind = m.kind() == Kind.FOLD ? "fold" : m.kind() == Kind.CHECK ? "check" : allIn ? "allin" : m.kind() == Kind.CALL ? "call" : "raise";
        lastAmount = amount;
        each(p -> {
            switch (m.kind()) {
                case FOLD -> Fx.sound(p, Sound.ITEM_BOOK_PAGE_TURN, 1f, 0.6f);
                case CHECK -> Fx.sound(p, Sound.BLOCK_WOODEN_BUTTON_CLICK_ON, 1f, 0.7f);
                default -> {
                    Fx.sound(p, Sound.BLOCK_CHAIN_PLACE, 1f, 1.2f);
                    Fx.sound(p, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.6f, 1.6f);
                }
            }
        });
        String a = money(amount);
        each(p -> plugin.msg(p, "pk-" + lastKind, "player", names[seat], "amount", a));
        for (int s = 0; s < 2; s++) render(s);
        after(8, this::proceed);
    }

    // ------------------------------------------------------------------ the end of a hand

    private void endHand() {
        stopTurn();
        revealed = true;
        showdownOpen = hand.showdown();
        int w = hand.winner();
        resultFor = w;
        resultGain = w < 0 ? 0 : hand.net(w);
        String strong0 = hand.showdown() ? Hands.describe(hand.strength(0)) : "";
        String strong1 = hand.showdown() ? Hands.describe(hand.strength(1)) : "";
        String[] hands = {strong0, strong1};
        if (w < 0) resultText = plugin.text("gui.pk-result-split-line").replace("<hand>", strong0);
        else if (hand.showdown()) resultText = plugin.text("gui.pk-result-showdown-line").replace("<player>", names[w]).replace("<amount>", money(resultGain)).replace("<hand>", hands[w]);
        else resultText = plugin.text("gui.pk-result-fold-line").replace("<player>", names[w]).replace("<amount>", money(resultGain)).replace("<other>", names[1 - w]);
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            if (p == null) continue;
            if (w < 0) plugin.msg(p, "pk-hand-split", "hand", strong0, "amount", money(hand.committed(0) + hand.committed(1)));
            else if (hand.showdown()) plugin.msg(p, "pk-hand-win", "player", names[w], "amount", money(resultGain), "hand", hands[w], "other", names[1 - w], "otherhand", hands[1 - w]);
            else plugin.msg(p, "pk-hand-fold", "player", names[w], "amount", money(resultGain), "other", names[1 - w]);
            if (w >= 0) {
                Fx.bar(p, plugin.comp(plugin.text(w == s ? "gui.pk-bar-win" : "gui.pk-bar-lose"), "amount", money(resultGain)));
                Fx.sound(p, w == s ? Sound.ENTITY_EXPERIENCE_ORB_PICKUP : Sound.BLOCK_NOTE_BLOCK_BASS, 1f, w == s ? 1.3f : 0.7f);
            } else {
                Fx.sound(p, Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.9f);
            }
        }
        for (int s = 0; s < 2; s++) render(s);
        if (match.over()) { after(50, this::finishMatch); return; }
        waiting = true;
        pause = plugin.settings().pokerPauseSeconds;
    }

    @Override
    void onSecond() {
        if (match == null) return;
        if (waiting) {
            pause--;
            if (pause <= 0) { waiting = false; nextHand(); return; }
        }
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            if (p == null) continue;
            inv[s].setItem(CLOCK, clockItem(p, s));
            if (turnSeat == s && !busy && turnLeft > 0 && turnLeft <= 10) Fx.bar(p, plugin.comp(plugin.text("gui.pk-bar-clock"), "seconds", String.valueOf(turnLeft)));
        }
    }

    // ------------------------------------------------------------------ the end of the match

    private void finishMatch() {
        if (over) return;
        settle(false);
    }

    /** Pays each player the chips in front of them. {@code left}: somebody walked away (their hand in play was already given up). */
    private void settle(boolean left) {
        over = true;
        busy = false;
        waiting = false;
        stopTurn();
        plugin.ended(this);
        long c0 = match.chips(0), c1 = match.chips(1);
        if (c0 + c1 != pot()) {
            plugin.getLogger().severe("Poker table " + id + ": the chips (" + c0 + " + " + c1 + ") do not add up to the pot (" + pot() + "). The stakes are paid back.");
            plugin.bank().refund(id);
            c0 = c1 = stake;
        }
        int winner = c0 > c1 ? 0 : c1 > c0 ? 1 : -1;
        long[] c = {c0, c1};
        long tax = winner < 0 ? 0 : Math.max(0, Math.min(taxOn(pot()), c[winner] - stake));
        Map<UUID, Long> pay = new LinkedHashMap<>();
        for (int s = 0; s < 2; s++) pay.put(ids[s], c[s] - (s == winner ? tax : 0));
        if (plugin.bank().ledger().holding(id)) {
            try {
                plugin.bank().settle(id, pay);
            } catch (RuntimeException e) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Poker table " + id + ": paying out failed, the stakes are paid back.", e);
                plugin.bank().refund(id);
                winner = -1;
                c[0] = c[1] = stake;
                tax = 0;
            }
        }
        matchWinner = winner;
        plugin.logGame(this, "match over: " + names[0] + " " + money(c[0]) + ", " + names[1] + " " + money(c[1]) + (tax > 0 ? " (tax " + money(tax) + ")" : "") + (left ? " (a player left)" : ""));
        revealed = true;
        for (int s = 0; s < 2; s++) render(s);
        long profit = winner < 0 ? 0 : c[winner] - tax - stake;
        long loss = winner < 0 ? 0 : stake - c[1 - winner];
        String detail = plugin.text("messages.pk-match-over").replace("<a>", names[0]).replace("<b>", names[1]).replace("<chips_a>", money(c[0])).replace("<chips_b>", money(c[1]))
            .replace("<hands>", String.valueOf(match.handNo()));
        announce(winner, profit, loss, detail);
    }

    @Override
    void leave(int seat, boolean loggedOff) {
        if (over) return;
        if (match == null) { cancel(); return; }
        // walking away is giving up the hand in play; the chips each player has go home with them
        match.leave(seat);
        revealed = true;
        showdownOpen = false;
        Player stays = player(1 - seat);
        if (stays != null) plugin.msg(stays, "pk-left", "player", names[seat]);
        settle(true);
        Player gone = player(seat);
        if (gone != null && !loggedOff) gone.closeInventory();
    }

    /** The table is being closed for some other reason: a hand in play is void and every chip goes back to the one who had it. */
    @Override
    void cancel() {
        if (over) return;
        if (match == null) { super.cancel(); return; }
        over = true;
        busy = false;
        try {
            match.cancel();
            long c0 = match.chips(0), c1 = match.chips(1);
            if (c0 + c1 != pot()) throw new IllegalStateException("chips " + c0 + " + " + c1 + " are not the pot " + pot());
            Map<UUID, Long> pay = new LinkedHashMap<>();
            pay.put(ids[0], c0);
            pay.put(ids[1], c1);
            plugin.bank().settle(id, pay);
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Poker table " + id + ": cashing out failed, the stakes are paid back.", e);
            plugin.bank().refund(id);
        }
        plugin.ended(this);
        each(p -> plugin.msg(p, "game-cancelled"));
        each(p -> { if (p.getOpenInventory().getTopInventory().getHolder() instanceof GambleHolder) p.closeInventory(); });
    }

    // ------------------------------------------------------------------ drawing

    private ItemStack stackOf(Player v, long cents, Component name, List<Component> lore) {
        Gfx g = plugin.gfx();
        if (cents <= 0) return g.plain(Material.GRAY_DYE, name, lore);
        List<Long> chips = plugin.settings().chips;
        int idx = 0;
        for (int i = 0; i < chips.size(); i++) if (chips.get(i) <= cents) idx = i;
        int count = (int) Math.max(1, Math.min(64, cents / chips.get(idx)));
        return g.chip(v, idx, count, name, lore);
    }

    private Material border(int seat) {
        if (over) return matchWinner == -2 || matchWinner < 0 ? Material.YELLOW_STAINED_GLASS_PANE : matchWinner == seat ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
        if (hand != null && !busy && hand.toAct() == seat) return Material.ORANGE_STAINED_GLASS_PANE;
        return Material.BLACK_STAINED_GLASS_PANE;
    }

    private ItemStack slotPane(Player v) { return plugin.gfx().make(v, Material.GRAY_STAINED_GLASS_PANE, 1, "card_slot", Component.text(" "), null); }

    private ItemStack faceUp(Player v, int viewer, Card real) { return plugin.gfx().card(v, seen(viewer, real)); }

    private List<Component> headLore(int viewer, int who) {
        List<Component> lore = new ArrayList<>();
        lore.add(plugin.comp(plugin.text("gui.pk-head-stack"), "amount", money(behind(who))));
        if (hand != null) {
            if (betNow(who) > 0) lore.add(plugin.comp(plugin.text("gui.pk-head-bet"), "amount", money(betNow(who))));
            lore.add(plugin.comp(plugin.text(hand.button() == who ? "gui.pk-head-dealer" : "gui.pk-head-bb")));
            if (!revealed && hand.folded(who)) lore.add(plugin.comp(plugin.text("gui.pk-head-folded")));
            else if (hand.allIn(who)) lore.add(plugin.comp(plugin.text("gui.pk-head-allin")));
            else if (!over && !busy && hand.toAct() == who) lore.add(plugin.comp(plugin.text("gui.pk-head-turn")));
        }
        if (viewer == who && !prof[who].sober()) {
            lore.add(plugin.comp(plugin.text("gui.impaired-line"), "state", Impair.label(prof[who])));
            String what = Impair.substances(prof[who]);
            if (!what.isEmpty()) lore.add(plugin.comp(plugin.text("gui.impaired-what"), "what", what));
        }
        return lore;
    }

    @Override
    void render(int seat) {
        Player v = player(seat);
        if (v == null || match == null) return;
        Gfx g = plugin.gfx();
        Inventory in = inv[seat];
        int opp = 1 - seat;
        Material edge = border(seat);
        for (int i = 0; i < SIZE; i++) in.setItem(i, g.pane(i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8 ? edge : Material.GREEN_STAINED_GLASS_PANE));
        // the heads and the chips behind them
        in.setItem(OPP_HEAD, g.head(player(opp), opp, plugin.comp(plugin.text("gui.pk-head"), "player", names[opp]), headLore(seat, opp)));
        in.setItem(MY_HEAD, g.head(v, seat, plugin.comp(plugin.text("gui.pk-head"), "player", names[seat]), headLore(seat, seat)));
        in.setItem(OPP_STACK, stackOf(v, behind(opp), plugin.comp(plugin.text("gui.pk-stack"), "amount", money(behind(opp))), plugin.lines("gui.pk-stack-lore", "player", names[opp])));
        in.setItem(MY_STACK, stackOf(v, behind(seat), plugin.comp(plugin.text("gui.pk-stack"), "amount", money(behind(seat))), plugin.lines("gui.pk-stack-lore", "player", names[seat])));
        in.setItem(OPP_BET, betNow(opp) > 0 ? stackOf(v, betNow(opp), plugin.comp(plugin.text("gui.pk-bet"), "amount", money(betNow(opp))), plugin.lines("gui.pk-bet-lore", "player", names[opp])) : g.pane(edge));
        in.setItem(MY_BET, betNow(seat) > 0 ? stackOf(v, betNow(seat), plugin.comp(plugin.text("gui.pk-bet"), "amount", money(betNow(seat))), plugin.lines("gui.pk-bet-lore", "player", names[seat])) : g.pane(Material.GREEN_STAINED_GLASS_PANE));
        // the pot
        long pot = potNow();
        in.setItem(POT, pot > 0 ? stackOf(v, pot, plugin.comp(plugin.text("gui.pk-pot"), "amount", money(pot)), plugin.lines("gui.pk-pot-lore", "amount", money(pot), "stake", money(stake)))
            : g.plain(Material.GRAY_DYE, plugin.comp(plugin.text("gui.pk-pot-empty")), null));
        // the cards
        for (int i = 0; i < 2; i++) {
            in.setItem(MY_CARD[i], hand != null && dealt[seat] > i ? faceUp(v, seat, hand.hole(seat).get(i)) : slotPane(v));
            if (hand != null && dealt[opp] > i) in.setItem(OPP_CARD[i], showdownOpen ? faceUp(v, seat, hand.hole(opp).get(i)) : g.back(v, plugin.comp(plugin.text("gui.pk-hole-back"), "player", names[opp])));
            else in.setItem(OPP_CARD[i], slotPane(v));
        }
        for (int i = 0; i < BOARD.length; i++) in.setItem(BOARD[i], hand != null && i < shownBoard ? faceUp(v, seat, hand.board().get(i)) : slotPane(v));
        if (hand != null) {
            if (hand.button() == opp) in.setItem(OPP_BUTTON, buttonItem(v, opp));
            else in.setItem(MY_BUTTON, buttonItem(v, seat));
        }
        in.setItem(LAST, lastItem(seat));
        in.setItem(HINT, hintItem(seat));
        in.setItem(HAND_INFO, g.plain(Material.PAPER, plugin.comp(plugin.text(match.maxHands() > 0 ? "gui.pk-hand-info" : "gui.pk-hand-info-unlimited"), "hand", String.valueOf(Math.max(1, match.handNo())),
            "max", String.valueOf(match.maxHands())), plugin.lines("gui.pk-hand-info-lore", "sb", money(match.smallBlind()), "bb", money(match.bigBlind()), "stake", money(stake))));
        in.setItem(CLOCK, clockItem(v, seat));
        drawButtons(v, seat);
    }

    private ItemStack buttonItem(Player v, int dealer) {
        return plugin.gfx().make(v, Material.WHITE_CONCRETE, 1, "dealer_button", plugin.comp(plugin.text("gui.pk-button")), plugin.lines("gui.pk-button-lore", "player", names[dealer]));
    }

    private ItemStack clockItem(Player v, int seat) {
        Gfx g = plugin.gfx();
        if (over) return g.plain(Material.NETHER_STAR, plugin.comp(plugin.text("gui.pk-clock-over")), null);
        if (waiting) return g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.pk-clock-next"), "seconds", String.valueOf(Math.max(0, pause))), null);
        if (busy || turnSeat < 0) return g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.pk-clock-deal")), null);
        return turnSeat == seat ? g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.pk-clock"), "seconds", String.valueOf(Math.max(0, turnLeft))), null)
            : g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.pk-clock-wait"), "player", names[turnSeat], "seconds", String.valueOf(Math.max(0, turnLeft))), null);
    }

    private ItemStack lastItem(int seat) {
        Gfx g = plugin.gfx();
        if (resultFor != -2 && revealed && hand != null && hand.finished()) {
            Material m = resultFor < 0 ? Material.GOLD_INGOT : resultFor == seat ? Material.EMERALD : Material.REDSTONE;
            String key = resultFor < 0 ? "gui.pk-result-split" : resultFor == seat ? "gui.pk-result-win" : "gui.pk-result-lose";
            List<Component> lore = new ArrayList<>();
            lore.add(plugin.comp(resultText));
            return g.plain(m, plugin.comp(plugin.text(key), "amount", money(resultGain)), lore);
        }
        if (lastSeat < 0) return g.plain(Material.PAPER, plugin.comp(plugin.text("gui.pk-last-blinds"), "sb", money(match.smallBlind()), "bb", money(match.bigBlind())), null);
        return g.plain(Material.PAPER, plugin.comp(plugin.text("gui.pk-last-" + lastKind), "player", names[lastSeat], "amount", money(lastAmount)), null);
    }

    /** "You have: Pair of Kings", worked out from the cards this player sees. */
    private ItemStack hintItem(int seat) {
        Gfx g = plugin.gfx();
        if (hand == null || dealt[seat] < 2) return g.plain(Material.WRITABLE_BOOK, plugin.comp(plugin.text("gui.pk-hint-none")), null);
        if (!revealed && hand.folded(seat)) return g.plain(Material.WRITABLE_BOOK, plugin.comp(plugin.text("gui.pk-hint-folded")), null);
        List<Card> cards = new ArrayList<>();
        for (Card c : hand.hole(seat)) cards.add(seen(seat, c));
        String text;
        if (shownBoard >= 3) {
            for (int i = 0; i < shownBoard; i++) cards.add(seen(seat, hand.board().get(i)));
            text = Hands.describe(Hands.best(cards));
        } else {
            text = holeHint(cards.get(0), cards.get(1));
        }
        return g.plain(Material.WRITABLE_BOOK, plugin.comp(plugin.text("gui.pk-hint"), "hand", text), null);
    }

    /** The two cards alone, before the flop: "Pair of Sevens", "Ace-King suited", "Queen-Nine offsuit". */
    static String holeHint(Card a, Card b) {
        if (a.rank() == b.rank()) return "Pair of " + Card.rankPlural(a.rank());
        Card hi = a.rank() > b.rank() ? a : b, lo = hi == a ? b : a;
        return Card.rankName(hi.rank()) + "-" + Card.rankName(lo.rank()) + (a.suit() == b.suit() ? " suited" : " offsuit");
    }

    private void drawButtons(Player v, int seat) {
        Gfx g = plugin.gfx();
        Inventory in = inv[seat];
        if (over) { in.setItem(CLOSE, g.plain(Material.BARRIER, plugin.comp(plugin.text("gui.close")), null)); return; }
        for (Act a : actions(seat)) {
            if (busy) break;
            switch (a.move().kind()) {
                case FOLD -> in.setItem(a.slot(), g.plain(Material.RED_CONCRETE, plugin.comp(plugin.text("gui.pk-fold")), plugin.lines("gui.pk-fold-lore")));
                case CHECK -> in.setItem(a.slot(), g.plain(Material.LIGHT_BLUE_CONCRETE, plugin.comp(plugin.text("gui.pk-check")), plugin.lines("gui.pk-check-lore")));
                case CALL -> {
                    long amount = hand.legal(seat).callAmount();
                    boolean all = amount >= hand.stack(seat);
                    in.setItem(a.slot(), g.plain(Material.LIME_CONCRETE, plugin.comp(plugin.text(all ? "gui.pk-call-allin" : "gui.pk-call"), "amount", money(amount)), plugin.lines("gui.pk-call-lore", "amount", money(amount))));
                }
                default -> {
                    long to = a.move().to();
                    long more = to - hand.bet(seat);
                    boolean all = more >= hand.stack(seat);
                    String key = all ? "gui.pk-raise-allin" : "gui.pk-raise-" + a.key();
                    in.setItem(a.slot(), stackOf(v, more, plugin.comp(plugin.text(key), "amount", money(to)), plugin.lines("gui.pk-raise-lore", "amount", money(to), "more", money(more))));
                }
            }
        }
    }
}
