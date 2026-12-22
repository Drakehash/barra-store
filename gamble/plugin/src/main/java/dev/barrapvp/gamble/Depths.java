package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Impair;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;

import java.lang.reflect.Method;

/**
 * Asks The Depths how much drink and how many drugs a player has in them. The Depths has a public method {@code double[] intoxication(Player)}
 * (alcohol, cocaine, Glow Spore, Soul Smoke, Chorus Dust, Siren's Kelp). Without The Depths, or with a version that does not have the method yet,
 * the only thing to go on is what a drink or a drug does to the eyes: nausea, blindness and darkness.
 */
final class Depths {
    private final GamblePlugin plugin;
    private boolean warned;

    Depths(GamblePlugin plugin) { this.plugin = plugin; }

    /** The levels, in the order of {@link Impair}'s constants. Never null. */
    double[] levels(Player p) {
        double[] fromDepths = ask(p);
        return fromDepths != null ? fromDepths : fallback(p);
    }

    private double[] ask(Player p) {
        Plugin d = Bukkit.getPluginManager().getPlugin("TheDepths");
        if (d == null || !d.isEnabled()) return null;
        try {
            Method m = d.getClass().getMethod("intoxication", Player.class);
            Object o = m.invoke(d, p);
            if (o instanceof double[] a && a.length >= Impair.KINDS) return a;
            warnOnce("TheDepths answered something unexpected from intoxication(): using potion effects instead.");
        } catch (NoSuchMethodException e) {
            warnOnce("This version of TheDepths cannot tell how drunk or high a player is (no intoxication method): update TheDepths. Using potion effects meanwhile.");
        } catch (ReflectiveOperationException | RuntimeException e) {
            warnOnce("Asking TheDepths how drunk or high a player is failed (" + e + "): using potion effects instead.");
        }
        return null;
    }

    private void warnOnce(String text) {
        if (warned) return;
        warned = true;
        plugin.getLogger().warning(text);
    }

    /** Dizzy or blind from anything: a drink-sized alcohol level for nausea, a Glow Spore-sized blur for blindness and darkness. */
    private static double[] fallback(Player p) {
        double[] l = new double[Impair.KINDS];
        if (p.hasPotionEffect(PotionEffectType.NAUSEA)) l[Impair.ALCOHOL] = 1.0;
        if (p.hasPotionEffect(PotionEffectType.BLINDNESS) || p.hasPotionEffect(PotionEffectType.DARKNESS)) l[Impair.GLOW_SPORE] = 0.5;
        return l;
    }
}
