package dev.barrapvp.gamble;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Sounds, particles, titles: the show around a game. Every call is wrapped so that a problem with a sound or a particle can never stop a game
 * half way (and leave money in the ledger): the worst that happens is that the effect is missing.
 */
final class Fx {
    private Fx() {}

    static void sound(Player p, Sound s, float volume, float pitch) {
        if (p == null || s == null) return;
        try { p.playSound(p.getLocation(), s, volume, pitch); } catch (RuntimeException ignored) { }
    }

    /** Particles around the player, seen by everybody nearby (the people watching the table too). */
    static void burst(Player p, Particle particle, int count, double spread, double speed, double height) {
        if (p == null || particle == null) return;
        try {
            Location at = p.getLocation().add(0, height, 0);
            p.getWorld().spawnParticle(particle, at, count, spread, spread / 2, spread, speed);
        } catch (RuntimeException ignored) { }
    }

    static void title(Player p, Component title, Component subtitle, int fadeInTicks, int stayTicks, int fadeOutTicks) {
        if (p == null) return;
        try {
            p.showTitle(Title.title(title, subtitle, Title.Times.times(Duration.ofMillis(fadeInTicks * 50L), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(fadeOutTicks * 50L))));
        } catch (RuntimeException ignored) { }
    }

    static void bar(Player p, Component text) {
        if (p == null) return;
        try { p.sendActionBar(text); } catch (RuntimeException ignored) { }
    }
}
