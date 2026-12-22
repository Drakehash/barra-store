package dev.barrapvp.gamble.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who is owed what. Money taken for a game that is still being played is HELD (under the game's id); when the game ends, or the server stops, what
 * is due to each player is OWED until the economy has really paid it. It is saved after every change, so a crash never loses a stake: on the next
 * start everything held is owed back. Plain Java; the plugin does the saving and the paying.
 */
public final class Ledger {
    private final Map<String, Map<UUID, Long>> held = new LinkedHashMap<>();
    private final Map<UUID, Long> owed = new LinkedHashMap<>();

    /** Money for a game has been taken from this player. */
    public void hold(String game, UUID who, long cents) {
        if (cents <= 0) throw new IllegalArgumentException("cents " + cents);
        held.computeIfAbsent(game, k -> new LinkedHashMap<>()).merge(who, cents, Math::addExact);
    }

    public long heldFor(String game, UUID who) { return held.getOrDefault(game, Map.of()).getOrDefault(who, 0L); }

    public long heldTotal(String game) { long t = 0; for (long v : held.getOrDefault(game, Map.of()).values()) t += v; return t; }

    public boolean holding(String game) { return held.containsKey(game); }

    /** The game is over: forget what was held for it and return it (so the caller can turn it into what is owed). */
    public Map<UUID, Long> release(String game) {
        Map<UUID, Long> m = held.remove(game);
        return m == null ? Map.of() : m;
    }

    /** The economy still has to pay this. */
    public void owe(UUID who, long cents) {
        if (cents <= 0) return;
        owed.merge(who, cents, Math::addExact);
    }

    public long owedTo(UUID who) { return owed.getOrDefault(who, 0L); }

    public Map<UUID, Long> owedAll() { return new LinkedHashMap<>(owed); }

    /** The economy has paid this much: it is no longer owed. */
    public void paid(UUID who, long cents) {
        long left = owedTo(who) - cents;
        if (left > 0) owed.put(who, left); else owed.remove(who);
    }

    /** After a crash or a stop: nothing is being played any more, so every stake that was held is owed back. Returns the total moved. */
    public long recover() {
        long total = 0;
        for (Map<UUID, Long> m : held.values()) for (Map.Entry<UUID, Long> e : m.entrySet()) { owe(e.getKey(), e.getValue()); total += e.getValue(); }
        held.clear();
        return total;
    }

    public boolean empty() { return held.isEmpty() && owed.isEmpty(); }

    // ------------------------------------------------------------------ saving

    /** One line per entry: {@code H|game|uuid|cents} or {@code O|uuid|cents}. */
    public List<String> toLines() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Map<UUID, Long>> g : held.entrySet())
            for (Map.Entry<UUID, Long> e : g.getValue().entrySet()) out.add("H|" + g.getKey() + "|" + e.getKey() + "|" + e.getValue());
        for (Map.Entry<UUID, Long> e : owed.entrySet()) out.add("O|" + e.getKey() + "|" + e.getValue());
        return out;
    }

    /** Reads what {@link #toLines} wrote. A line that makes no sense is skipped (and counted in {@code skipped[0]} when given). */
    public static Ledger fromLines(List<String> lines, int[] skipped) {
        Ledger l = new Ledger();
        for (String line : lines) {
            if (line == null || line.isBlank()) continue;
            try {
                String[] p = line.split("\\|", -1);
                if (p.length == 4 && p[0].equals("H") && !p[1].isEmpty()) l.hold(p[1], UUID.fromString(p[2]), Long.parseLong(p[3]));
                else if (p.length == 3 && p[0].equals("O")) { long c = Long.parseLong(p[2]); if (c <= 0) throw new IllegalArgumentException(); l.owe(UUID.fromString(p[1]), c); }
                else throw new IllegalArgumentException();
            } catch (RuntimeException e) {
                if (skipped != null && skipped.length > 0) skipped[0]++;
            }
        }
        return l;
    }
}
