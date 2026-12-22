package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Ledger;
import dev.barrapvp.gamble.core.Money;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * All the money. A stake is taken from a player when a game starts and written to the ledger file at once; when the game ends what each player is
 * due is written as OWED and then paid through Vault, and only a payment the economy confirmed is crossed off. So a crash, a refused payment or a
 * broken economy plugin never loses a stake: it is paid back as soon as the economy works (every half minute, when the player joins, and at startup).
 */
final class Bank {
    /** Why holding the stakes did not work. */
    enum Fail { NONE, NO_ECONOMY, POOR, ERROR }

    record Held(Fail fail, int seat) {
        boolean ok() { return fail == Fail.NONE; }
    }

    private final GamblePlugin plugin;
    private final Ledger ledger;
    private final Path file;
    private long taxTaken;
    /** Players whose payment has already been written up in the console, and players who have already been told in the chat (once per debt, not every retry). */
    private final java.util.Set<UUID> warned = new java.util.HashSet<>(), told = new java.util.HashSet<>();

    Bank(GamblePlugin plugin, Path file) {
        this.plugin = plugin;
        this.file = file;
        List<String> lines = new ArrayList<>();
        try {
            if (Files.exists(file)) lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + file.getFileName() + ": money held for unfinished games may still be owed (" + e + ")");
        }
        int[] skipped = new int[1];
        Ledger l = Ledger.fromLines(lines, skipped);
        if (skipped[0] > 0) plugin.getLogger().warning(file.getFileName() + " had " + skipped[0] + " line(s) that make no sense: they were ignored.");
        long moved = l.recover();
        if (moved > 0) plugin.getLogger().warning("The server stopped in the middle of a game: " + Money.format(moved, plugin.symbol()) + " of stakes is paid back to the players.");
        this.ledger = l;
        save();
    }

    Ledger ledger() { return ledger; }

    private void save() {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, ledger.toLines(), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + file.getFileName() + " (" + e + "). Money in games right now is not protected against a crash.");
        }
    }

    // ------------------------------------------------------------------ taking stakes

    /** Takes the same stake from both players, or from neither. */
    Held holdBoth(String game, OfflinePlayer a, OfflinePlayer b, long cents) {
        VaultEco eco = plugin.economy();
        if (eco == null) return new Held(Fail.NO_ECONOMY, -1);
        OfflinePlayer[] who = {a, b};
        boolean[] taken = new boolean[2];
        for (int i = 0; i < 2; i++) {
            try {
                if (Money.cents(eco.balance(who[i])) < cents) { undo(game, who, taken, cents); return new Held(Fail.POOR, i); }
                if (!eco.withdraw(who[i], Money.dollars(cents))) { undo(game, who, taken, cents); return new Held(Fail.POOR, i); }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Taking the stake from " + who[i].getName() + " failed.", e);
                undo(game, who, taken, cents);
                return new Held(Fail.ERROR, i);
            }
            taken[i] = true;
            ledger.hold(game, who[i].getUniqueId(), cents);
            save();
        }
        return new Held(Fail.NONE, -1);
    }

    private void undo(String game, OfflinePlayer[] who, boolean[] taken, long cents) {
        ledger.release(game);
        for (int i = 0; i < 2; i++) if (taken[i]) ledger.owe(who[i].getUniqueId(), cents);
        save();
        for (int i = 0; i < 2; i++) if (taken[i]) pay(who[i].getUniqueId());
    }

    // ------------------------------------------------------------------ paying out

    /** The game is over: turns what was held into what each player is paid. {@code payouts} may add up to less than what was held (a tax), never more. */
    void settle(String game, Map<UUID, Long> payouts) {
        long held = ledger.heldTotal(game);
        long sum = 0;
        for (long v : payouts.values()) sum += v;
        if (sum > held) throw new IllegalStateException("payouts of " + sum + " are more than the " + held + " held for " + game);
        ledger.release(game);
        for (Map.Entry<UUID, Long> e : payouts.entrySet()) ledger.owe(e.getKey(), e.getValue());
        taxTaken += held - sum;
        save();
        for (UUID id : payouts.keySet()) pay(id);
    }

    /** The game was cancelled: every player gets back exactly what was taken. */
    void refund(String game) {
        Map<UUID, Long> stakes = new LinkedHashMap<>(ledger.release(game));
        for (Map.Entry<UUID, Long> e : stakes.entrySet()) ledger.owe(e.getKey(), e.getValue());
        save();
        for (UUID id : stakes.keySet()) pay(id);
    }

    /** What the tax has taken so far this run (for the log). */
    long taxTaken() { return taxTaken; }

    /** Whether this player has been told in the chat that a payment is delayed (so a later payment is announced too). */
    boolean wasTold(UUID id) { return told.contains(id); }

    /** Pays what is owed to this player. Returns true when nothing is owed any more. */
    boolean pay(UUID id) {
        long due = ledger.owedTo(id);
        if (due <= 0) return true;
        boolean ok = false;
        String problem = null;
        RuntimeException thrown = null;
        VaultEco eco = plugin.economy();
        if (eco == null) problem = "there is no economy plugin right now";
        else {
            try {
                ok = eco.deposit(Bukkit.getOfflinePlayer(id), Money.dollars(due));
                if (!ok) problem = "the economy plugin refused the payment";
            } catch (RuntimeException e) {
                thrown = e;
                problem = "the economy plugin threw an error";
            }
        }
        if (!ok) {
            // written up once per debt (the retry every half minute stays quiet), and the player is told once
            if (warned.add(id)) {
                String what = "Could not pay " + Money.format(due, plugin.symbol()) + " to " + id + ": " + problem + ". It stays owed and is tried again every 30 seconds, when the player joins and when the server starts.";
                if (thrown != null) plugin.getLogger().log(Level.SEVERE, what, thrown);
                else plugin.getLogger().warning(what);
            }
            Player p = Bukkit.getPlayer(id);
            if (p != null && told.add(id)) plugin.msg(p, "owed-delayed", "amount", Money.format(due, plugin.symbol()));
            return false;
        }
        ledger.paid(id, due);
        save();
        warned.remove(id);
        if (told.remove(id)) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) plugin.msg(p, "paid-owed", "amount", Money.format(due, plugin.symbol()));
        }
        return true;
    }

    /** Tries everything that is owed. Returns how many players are still waiting. */
    int payAll() {
        int waiting = 0;
        for (UUID id : new ArrayList<>(ledger.owedAll().keySet())) if (!pay(id)) waiting++;
        return waiting;
    }

    boolean owes() { return !ledger.owedAll().isEmpty(); }
}
