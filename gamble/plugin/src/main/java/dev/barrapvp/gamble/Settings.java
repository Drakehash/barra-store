package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Stake;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything the server owner can change, read once from config.yml. Every value is checked: a number that makes no sense is replaced by the
 * default and named in {@link #problems}, so a typo in the config never breaks a game or hands out free money.
 */
final class Settings {
    /** The four games, by the name the config and the commands use. */
    enum Game { BLACKJACK, COINFLIP, POKER, ROULETTE }

    record GameRules(boolean enabled, long minStake, long maxStake, int turnSeconds) {}

    final List<String> problems = new ArrayList<>();

    String symbol = "$";
    List<String> worlds = List.of();
    double requestDistance = 10;
    int requestSeconds = 30;
    double taxPercent = 0;
    boolean logGames = true;

    final GameRules[] rules = new GameRules[Game.values().length];
    int pokerBlindDivisor = 20;           // the big blind is one twentieth of the buy-in
    int pokerMaxHands = 8;
    int pokerPauseSeconds = 6;
    int rouletteBullets = 1;
    boolean rouletteLethal = false;
    double rouletteDamage = 8.0;

    boolean impairmentOn = true;
    double maxFumble = 0.35, maxMisread = 0.60, maxTimeLoss = 0.65;
    int minSeconds = 8;
    double refuseScore = 1.8;

    String customModels = "auto";         // true, false or auto
    int dealTicks = 8;
    List<Long> chips = List.of();

    GameRules rules(Game g) { return rules[g.ordinal()]; }

    static Settings read(ConfigurationSection c) {
        Settings s = new Settings();
        s.symbol = c.getString("settings.currency-symbol", "$");
        s.worlds = c.getStringList("settings.worlds");
        s.requestDistance = num(c, s, "settings.request-distance", 10, 1, 200);
        s.requestSeconds = (int) num(c, s, "settings.request-seconds", 30, 5, 600);
        s.taxPercent = num(c, s, "settings.tax-percent", 0, 0, 50);
        s.logGames = c.getBoolean("settings.log-games", true);

        int[] defaultTurn = {30, 15, 45, 20};
        for (Game g : Game.values()) {
            String p = "games." + g.name().toLowerCase(Locale.ROOT);
            long min = money(c, s, p + ".min-stake", 1_000);
            long max = money(c, s, p + ".max-stake", 10_000_000);
            if (max < min) { s.problems.add(p + ".max-stake is below min-stake: both reset to the defaults"); min = 1_000; max = 10_000_000; }
            int turn = (int) num(c, s, p + ".turn-seconds", defaultTurn[g.ordinal()], 5, 300);
            s.rules[g.ordinal()] = new GameRules(c.getBoolean(p + ".enabled", true), min, max, turn);
        }
        s.pokerBlindDivisor = (int) num(c, s, "games.poker.blind-divisor", 20, 4, 200);
        s.pokerMaxHands = (int) num(c, s, "games.poker.max-hands", 8, 0, 200);
        s.pokerPauseSeconds = (int) num(c, s, "games.poker.pause-seconds", 6, 2, 60);
        s.rouletteBullets = (int) num(c, s, "games.roulette.bullets", 1, 1, 5);
        s.rouletteLethal = c.getBoolean("games.roulette.lethal", false);
        s.rouletteDamage = num(c, s, "games.roulette.shot-damage", 8.0, 0, 1000);

        s.impairmentOn = c.getBoolean("impairment.enabled", true);
        s.maxFumble = num(c, s, "impairment.max-fumble-chance", 0.35, 0, 1);
        s.maxMisread = num(c, s, "impairment.max-misread-chance", 0.60, 0, 1);
        s.maxTimeLoss = num(c, s, "impairment.max-time-loss", 0.65, 0, 0.95);
        s.minSeconds = (int) num(c, s, "impairment.min-seconds", 8, 3, 120);
        s.refuseScore = num(c, s, "impairment.refuse-score", 1.8, 0, 3);

        String models = String.valueOf(c.get("visuals.custom-models", "auto")).trim().toLowerCase(Locale.ROOT);
        if (!models.equals("true") && !models.equals("false") && !models.equals("auto")) {
            s.problems.add("visuals.custom-models must be true, false or auto (got \"" + models + "\"): using auto");
            models = "auto";
        }
        s.customModels = models;
        s.dealTicks = (int) num(c, s, "visuals.deal-ticks", 8, 1, 40);
        List<Long> chips = new ArrayList<>();
        for (Object o : c.getList("visuals.chips", List.of())) {
            long v = Stake.parse(String.valueOf(o));
            if (v > 0 && !chips.contains(v)) chips.add(v);
            else s.problems.add("visuals.chips: \"" + o + "\" is not a usable amount (skipped)");
            if (chips.size() >= 7) break;
        }
        if (chips.isEmpty()) chips = List.of(1_000L, 5_000L, 10_000L, 50_000L, 100_000L, 500_000L, 1_000_000L);
        chips.sort(Long::compare);
        s.chips = List.copyOf(chips);
        return s;
    }

    /** A plain number, kept between lo and hi; a missing value is the default and a value that is not a number is the default with a note. */
    private static double num(ConfigurationSection c, Settings s, String path, double def, double lo, double hi) {
        if (!c.contains(path)) return def;
        Object o = c.get(path);
        double v;
        if (o instanceof Number n) v = n.doubleValue();
        else {
            try { v = Double.parseDouble(String.valueOf(o).trim()); } catch (NumberFormatException e) { s.problems.add(path + " is not a number (\"" + o + "\"): using " + def); return def; }
        }
        if (Double.isNaN(v) || Double.isInfinite(v)) { s.problems.add(path + " is not a usable number: using " + def); return def; }
        if (v < lo || v > hi) { s.problems.add(path + " = " + v + " is outside " + lo + ".." + hi + ": using " + Math.max(lo, Math.min(hi, v))); }
        return Math.max(lo, Math.min(hi, v));
    }

    /** An amount of money in the config (dollars: 500, "1.5k") in cents. */
    private static long money(ConfigurationSection c, Settings s, String path, long defCents) {
        if (!c.contains(path)) return defCents;
        long v = Stake.parse(String.valueOf(c.get(path)));
        if (v <= 0) { s.problems.add(path + " is not an amount (\"" + c.get(path) + "\"): using " + defCents / 100); return defCents; }
        return v;
    }
}
