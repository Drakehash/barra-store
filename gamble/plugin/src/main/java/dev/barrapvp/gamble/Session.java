package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Card;
import dev.barrapvp.gamble.core.Impair;
import dev.barrapvp.gamble.core.Money;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * One game between two players, from the moment both stakes are taken until the money is paid out. Each seat has its own window (a player sees
 * their own cards and only some of the other's). The subclasses are the four games.
 */
abstract class Session {
    final GamblePlugin plugin;
    final Settings.Game game;
    final String id;
    final long stake;
    final UUID[] ids = new UUID[2];
    final String[] names = new String[2];
    final Inventory[] inv = new Inventory[2];
    final GambleHolder[] holders = new GambleHolder[2];
    final long seed;
    final Impair.Profile[] prof = {Impair.Profile.SOBER, Impair.Profile.SOBER};
    boolean over;
    boolean started;
    /** While an animation plays (cards being dealt) clicks are ignored and the turn clock waits. */
    boolean busy;
    int turnSeat = -1;
    int turnLeft;

    Session(GamblePlugin plugin, Settings.Game game, Player a, Player b, long stake) {
        this.plugin = plugin;
        this.game = game;
        this.stake = stake;
        this.ids[0] = a.getUniqueId();
        this.ids[1] = b.getUniqueId();
        this.names[0] = a.getName();
        this.names[1] = b.getName();
        this.seed = plugin.rng().nextLong();
        this.id = game.name().toLowerCase() + "-" + Long.toHexString(seed & 0xFFFFFFFFL);
    }

    // ------------------------------------------------------------------ the two seats

    Player player(int seat) {
        Player p = Bukkit.getPlayer(ids[seat]);
        return p != null && p.isOnline() ? p : null;
    }

    int seatOf(UUID who) { return ids[0].equals(who) ? 0 : ids[1].equals(who) ? 1 : -1; }

    void each(Consumer<Player> action) {
        for (int s = 0; s < 2; s++) { Player p = player(s); if (p != null) action.accept(p); }
    }

    String money(long cents) { return Money.format(cents, plugin.symbol()); }

    long pot() { return stake * 2; }

    // ------------------------------------------------------------------ how drunk or high each player is

    /** Reads both players again. Cheap enough to do every second. */
    void refreshProfiles() {
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            prof[s] = p == null ? Impair.Profile.SOBER : plugin.profileOf(p);
        }
    }

    /** Whether a click lands on the wrong button for this seat. Rolled once per click. */
    boolean fumbles(int seat) {
        double chance = Impair.fumbleChance(prof[seat], plugin.settings().maxFumble);
        return chance > 0 && plugin.rng().nextDouble() < chance;
    }

    /** What makes one misreading different from another in the same game (a poker match changes it with every hand). */
    long viewSeed() { return seed; }

    /** The card as this seat sees it (a drunk or high player misreads some). */
    Card seen(int seat, Card real) {
        double chance = Impair.misreadChance(prof[seat], plugin.settings().maxMisread);
        return chance <= 0 ? real : Impair.perceive(real, viewSeed(), ids[seat].getLeastSignificantBits(), real.index(), chance);
    }

    /** The seconds this seat has to decide. */
    int secondsFor(int seat, int base) { return Impair.seconds(base, prof[seat], plugin.settings().maxTimeLoss, plugin.settings().minSeconds); }

    // ------------------------------------------------------------------ the window

    abstract int size();

    abstract Component title(int seat);

    /** Builds both windows (not yet shown). */
    final void build() {
        for (int s = 0; s < 2; s++) {
            GambleHolder h = new GambleHolder(this, s);
            Inventory i = Bukkit.createInventory(h, size(), title(s));
            h.set(i);
            holders[s] = h;
            inv[s] = i;
        }
    }

    final void open(int seat) {
        Player p = player(seat);
        if (p != null) p.openInventory(inv[seat]);
    }

    void fill(int seat, Material m) {
        ItemStack pane = plugin.gfx().pane(m);
        for (int i = 0; i < inv[seat].getSize(); i++) inv[seat].setItem(i, pane.clone());
    }

    // ------------------------------------------------------------------ time

    /** Runs {@code r} after this many ticks, unless the game is over by then. */
    void after(int ticks, Runnable r) {
        plugin.later(ticks, () -> { if (!over) r.run(); });
    }

    /** Starts the clock of a seat's decision. */
    void startTurn(int seat, int baseSeconds) {
        turnSeat = seat;
        turnLeft = secondsFor(seat, baseSeconds);
    }

    void stopTurn() { turnSeat = -1; }

    /** Called once a second by the plugin. */
    final void tick() {
        if (over || !started) return;
        refreshProfiles();
        if (!busy && turnSeat >= 0) {
            turnLeft--;
            if (turnLeft <= 0) {
                int seat = turnSeat;
                turnSeat = -1;
                onTimeout(seat);
                if (over) return;
            }
        }
        onSecond();
    }

    /** The turn clock of this seat ran out. */
    abstract void onTimeout(int seat);

    /** Every second: redraw whatever shows the clock. */
    abstract void onSecond();

    // ------------------------------------------------------------------ what the plugin asks of a game

    abstract void begin();

    /** Draws this seat's window from the game's state. */
    abstract void render(int seat);

    /** A press in this seat's window. {@code slot} is the slot of the table window. */
    abstract void click(int seat, int slot, ClickType type);

    /** A player left (typed /gamble leave, or logged off): whatever the game's rule for walking away is. */
    abstract void leave(int seat, boolean loggedOff);

    /** The server is stopping or the game has to be dropped: give everything back. */
    void cancel() {
        if (over) return;
        over = true;
        plugin.bank().refund(id);
        plugin.ended(this);
        each(p -> plugin.msg(p, "game-cancelled"));
        each(p -> { if (p.getOpenInventory() != null && p.getOpenInventory().getTopInventory().getHolder() instanceof GambleHolder) p.closeInventory(); });
    }

    // ------------------------------------------------------------------ telling the players

    /** Titles, sounds and sparks for the end of a game: {@code winner} is the winning seat or -1 for a push. {@code detail} is a line for the chat. */
    final void announce(int winner, String detail) {
        if (winner < 0) { announce(-1, 0, 0, detail); return; }
        announce(winner, pot() - taxOn(pot()) - stake, stake, detail);
    }

    /** The same with what the winner gained and what the loser lost (a poker match can end with less or more than the stake changing hands). */
    final void announce(int winner, long profit, long loss, String detail) {
        for (int s = 0; s < 2; s++) {
            Player p = player(s);
            if (p == null) continue;
            String[] kv = {"amount", money(profit), "lost", money(loss), "payout", money(profit + stake), "stake", money(stake),
                "player", names[winner < 0 ? 0 : winner], "other", names[1 - s], "game", plugin.gameName(game)};
            if (winner < 0) {
                Fx.title(p, plugin.comp(plugin.text("messages.title-push")), plugin.comp(plugin.text("messages.subtitle-push"), kv), 5, 50, 15);
                Fx.sound(p, org.bukkit.Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.8f);
                plugin.msg(p, "result-push", kv);
            } else if (winner == s) {
                Fx.title(p, plugin.comp(plugin.text("messages.title-win")), plugin.comp(plugin.text("messages.subtitle-win"), kv), 5, 60, 15);
                Fx.sound(p, org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                Fx.sound(p, org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
                Fx.burst(p, org.bukkit.Particle.TOTEM_OF_UNDYING, 40, 0.8, 0.3, 1.2);
                plugin.msg(p, "result-win", kv);
            } else {
                Fx.title(p, plugin.comp(plugin.text("messages.title-lose")), plugin.comp(plugin.text("messages.subtitle-lose"), kv), 5, 60, 15);
                Fx.sound(p, org.bukkit.Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
                plugin.msg(p, "result-lose", kv);
            }
            if (detail != null && !detail.isEmpty()) p.sendMessage(plugin.comp(plugin.text("messages.prefix") + detail));
        }
    }

    // ------------------------------------------------------------------ paying out

    /** The tax on a pot, rounded down to the cent. Whole arithmetic (in hundredths of a percent), so 3.5% of $200 is exactly $7.00, never $6.99. */
    long taxOn(long pot) { return Math.floorDiv(pot * Math.round(plugin.settings().taxPercent * 100), 10_000L); }

    /** The winner takes the pot less the tax. */
    void payWinner(int winner) {
        long pot = pot();
        long tax = taxOn(pot);
        Map<UUID, Long> pay = new LinkedHashMap<>();
        pay.put(ids[winner], pot - tax);
        plugin.bank().settle(id, pay);
        plugin.logGame(this, names[winner] + " won " + money(pot - tax) + (tax > 0 ? " (tax " + money(tax) + ")" : ""));
    }

    /** Nobody won: each gets their stake back. */
    void payPush() {
        Map<UUID, Long> pay = new LinkedHashMap<>();
        pay.put(ids[0], stake);
        pay.put(ids[1], stake);
        plugin.bank().settle(id, pay);
        plugin.logGame(this, "a push: " + money(stake) + " back to each");
    }
}
