package dev.barrapvp.gamble;

import dev.barrapvp.gamble.core.Roulette;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Russian roulette with a revolver on the table: six chambers in a ring, one bullet (or more, if the server says so), and the players pull the
 * trigger on themselves in turn. The one it goes off for loses the pot. Optionally the shot also hurts, or kills, the loser.
 */
final class RouletteSession extends Session {
    static final int SIZE = 54, POT = 4, HEAD0 = 10, HEAD1 = 16, MARK0 = 19, MARK1 = 25, GUN = 31, CLOCK = 47, PULL = 49, INFO = 51, CLOSE = 53;
    /** The six chambers, clockwise from the top left: a ring around the gun. */
    static final int[] RING = {21, 23, 33, 41, 39, 29};
    private static final int[] SPIN_GAPS = {1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 3, 3, 3, 4, 4, 5, 6, 7, 8};

    private Roulette gun;
    private int pointer;                // the chamber the highlight is on while the cylinder spins
    private boolean spinning;
    private int winner = -1, loser = -1;
    private int pulling = -1;           // the seat whose trigger is being pulled right now (the suspense before the shot), else -1
    private String lastLine = "";

    RouletteSession(GamblePlugin plugin, Player a, Player b, long stake) { super(plugin, Settings.Game.ROULETTE, a, b, stake); }

    /** The rules engine (for tests). */
    Roulette engine() { return gun; }

    @Override int size() { return SIZE; }

    @Override Component title(int seat) { return plugin.comp(plugin.text("gui.rr-title"), "a", names[0], "b", names[1], "amount", money(stake)); }

    // ------------------------------------------------------------------ start: load, spin

    @Override
    void begin() {
        refreshProfiles();
        gun = new Roulette(plugin.settings().rouletteBullets, plugin.rng().nextInt(2), plugin.rng());
        busy = true;
        spinning = true;
        pointer = 0;
        for (int s = 0; s < 2; s++) { render(s); open(s); }
        each(p -> plugin.msg(p, "rr-start", "bullets", String.valueOf(plugin.settings().rouletteBullets), "player", names[gun.actor()]));
        each(p -> Fx.sound(p, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1f, 1.5f));
        spin(0);
    }

    /** The highlight runs round the ring, slower and slower, and stops on the chamber under the hammer. */
    private void spin(int n) {
        if (n >= SPIN_GAPS.length) { stopSpin(); return; }
        after(SPIN_GAPS[n], () -> {
            pointer = (pointer + 1) % Roulette.CHAMBERS;
            // make the last step land exactly on the real chamber
            int remaining = SPIN_GAPS.length - 1 - n;
            if (remaining < Roulette.CHAMBERS) pointer = Math.floorMod(gun.position() - remaining, Roulette.CHAMBERS);
            for (int s = 0; s < 2; s++) drawRing(s);
            each(p -> Fx.sound(p, Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.0f + 0.04f * n));
            spin(n + 1);
        });
    }

    private void stopSpin() {
        spinning = false;
        busy = false;
        each(p -> Fx.sound(p, Sound.ITEM_CROSSBOW_LOADING_END, 1f, 0.8f));
        startTurn(gun.actor(), plugin.settings().rules(game).turnSeconds());      // the clock first, so the window shows it from the start
        for (int s = 0; s < 2; s++) render(s);
        each(p -> plugin.msg(p, p.getUniqueId().equals(ids[gun.actor()]) ? "rr-your-turn" : "rr-their-turn", "player", names[gun.actor()]));
    }

    // ------------------------------------------------------------------ drawing

    private ItemStack chamber(Player v, int i) {
        Gfx g = plugin.gfx();
        if (gun.spent(i)) {
            return gun.wasLoaded(i) ? g.make(v, Material.RED_DYE, 1, "chamber_bang", plugin.comp(plugin.text("gui.rr-chamber-bang")), null)
                : g.make(v, Material.GRAY_DYE, 1, "chamber_empty", plugin.comp(plugin.text("gui.rr-chamber-empty")), null);
        }
        boolean hammer = spinning ? i == pointer : !over && i == gun.position();
        return hammer ? g.make(v, Material.GOLD_NUGGET, 1, "chamber_hammer", plugin.comp(plugin.text("gui.rr-chamber-hammer")), plugin.lines("gui.rr-chamber-hammer-lore"))
            : g.make(v, Material.IRON_NUGGET, 1, "chamber_closed", plugin.comp(plugin.text("gui.rr-chamber-closed")), null);
    }

    private void drawRing(int seat) {
        Player v = player(seat);
        if (v == null) return;
        for (int i = 0; i < RING.length; i++) inv[seat].setItem(RING[i], chamber(v, i));
    }

    @Override
    void render(int seat) {
        Player v = player(seat);
        if (v == null || gun == null) return;
        Gfx g = plugin.gfx();
        org.bukkit.inventory.Inventory in = inv[seat];
        Material border = over ? (winner == seat ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE) : Material.BLACK_STAINED_GLASS_PANE;
        for (int i = 0; i < SIZE; i++) in.setItem(i, g.pane(i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8 ? border : Material.RED_STAINED_GLASS_PANE));
        in.setItem(POT, g.chip(v, 4, 1, plugin.comp(plugin.text("gui.rr-pot"), "amount", money(pot())), plugin.lines("gui.rr-pot-lore", "stake", money(stake))));
        in.setItem(HEAD0, g.head(player(0), 0, plugin.comp(plugin.text("gui.rr-head"), "player", names[0]), plugin.lines("gui.rr-head-lore", "stake", money(stake))));
        in.setItem(HEAD1, g.head(player(1), 1, plugin.comp(plugin.text("gui.rr-head"), "player", names[1]), plugin.lines("gui.rr-head-lore", "stake", money(stake))));
        int actor = over ? -1 : gun.actor();
        in.setItem(MARK0, actor == 0 ? g.plain(Material.ARROW, plugin.comp(plugin.text("gui.rr-turn"), "player", names[0]), null) : g.pane(Material.BLACK_STAINED_GLASS_PANE));
        in.setItem(MARK1, actor == 1 ? g.plain(Material.ARROW, plugin.comp(plugin.text("gui.rr-turn"), "player", names[1]), null) : g.pane(Material.BLACK_STAINED_GLASS_PANE));
        in.setItem(GUN, g.make(v, Material.CROSSBOW, 1, "revolver", plugin.comp(plugin.text("gui.rr-gun")), plugin.lines("gui.rr-gun-lore", "bullets", String.valueOf(plugin.settings().rouletteBullets))));
        drawRing(seat);
        in.setItem(INFO, g.plain(Material.BOOK, plugin.comp(plugin.text("gui.rr-info")), plugin.lines("gui.rr-info-lore", "bullets", String.valueOf(plugin.settings().rouletteBullets),
            "pulls", String.valueOf(gun.pulls()), "left", String.valueOf(gun.bulletsLeft()), "last", lastLine)));
        drawControls(seat);
    }

    private void drawControls(int seat) {
        Gfx g = plugin.gfx();
        org.bukkit.inventory.Inventory in = inv[seat];
        if (over) {
            in.setItem(PULL, g.pane(Material.BLACK_STAINED_GLASS_PANE));
            in.setItem(CLOSE, g.plain(Material.BARRIER, plugin.comp(plugin.text("gui.close")), null));
            in.setItem(CLOCK, g.plain(winner == seat ? Material.EMERALD : Material.REDSTONE, plugin.comp(plugin.text(winner == seat ? "gui.rr-survived" : "gui.rr-shot")), null));
            return;
        }
        boolean mine = gun.actor() == seat && !spinning && !busy;
        if (mine) {
            in.setItem(PULL, g.plain(Material.TRIPWIRE_HOOK, plugin.comp(plugin.text("gui.rr-pull")), plugin.lines("gui.rr-pull-lore")));
        } else {
            // what the button says when it cannot be pressed: the spin, the suspense of a pull, the pause after a click, or whose turn it is
            Component name = spinning ? plugin.comp(plugin.text("gui.rr-spinning"))
                : pulling >= 0 ? plugin.comp(plugin.text("gui.rr-suspense"), "player", names[pulling])
                : busy && !lastLine.isEmpty() ? plugin.comp(lastLine)
                : plugin.comp(plugin.text("gui.rr-waiting"), "player", names[Math.max(0, gun.actor())]);
            in.setItem(PULL, g.plain(Material.GRAY_STAINED_GLASS_PANE, name, null));
        }
        in.setItem(CLOCK, turnSeat >= 0 ? g.plain(Material.CLOCK, plugin.comp(plugin.text("gui.rr-clock"), "seconds", String.valueOf(Math.max(0, turnLeft))), null) : g.pane(Material.BLACK_STAINED_GLASS_PANE));
    }

    @Override
    void onSecond() {
        if (gun == null || spinning) return;
        for (int s = 0; s < 2; s++) if (player(s) != null) drawControls(s);
    }

    // ------------------------------------------------------------------ the trigger

    @Override
    void click(int seat, int slot, ClickType type) {
        if (over) { if (slot == CLOSE) { Player p = player(seat); if (p != null) p.closeInventory(); } return; }
        if (slot != PULL || busy || gun.actor() != seat) return;
        pull(seat, false);
    }

    @Override
    void onTimeout(int seat) {
        each(p -> plugin.msg(p, "rr-timeout", "player", names[seat]));
        pull(seat, true);
    }

    /** The suspense, then the shot (or the click). */
    private void pull(int seat, boolean forced) {
        busy = true;
        pulling = seat;
        stopTurn();
        for (int s = 0; s < 2; s++) if (player(s) != null) drawControls(s);
        Player shooter = player(seat);
        boolean shaky = prof[seat].score() >= 0.5;
        each(p -> plugin.msg(p, shaky ? "rr-raise-shaky" : "rr-raise", "player", names[seat]));
        each(p -> Fx.sound(p, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1f, 1.4f));
        each(p -> Fx.bar(p, plugin.comp(plugin.text("gui.rr-suspense"), "player", names[seat])));
        after(12, () -> each(p -> Fx.sound(p, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1f)));
        after(26, () -> each(p -> Fx.sound(p, Sound.ENTITY_WARDEN_HEARTBEAT, 1f, 1.1f)));
        after(38, () -> shot(seat));
    }

    private void shot(int seat) {
        pulling = -1;
        boolean bang = gun.pull();
        if (!bang) {
            lastLine = plugin.text("gui.rr-last-click").replace("<player>", names[seat]);
            each(p -> { Fx.sound(p, Sound.BLOCK_DISPENSER_FAIL, 1f, 1.5f); Fx.sound(p, Sound.UI_BUTTON_CLICK, 1f, 0.5f); });
            each(p -> plugin.msg(p, "rr-click", "player", names[seat]));
            for (int s = 0; s < 2; s++) render(s);
            after(14, () -> {
                busy = false;
                startTurn(gun.actor(), plugin.settings().rules(game).turnSeconds());
                for (int s = 0; s < 2; s++) render(s);
                Player next = player(gun.actor());
                if (next != null) plugin.msg(next, "rr-your-turn", "player", names[gun.actor()]);
            });
            return;
        }
        // BANG: the game is decided and paid now; the rest is show
        loser = seat;
        winner = 1 - seat;
        over = true;
        busy = false;
        plugin.ended(this);
        lastLine = plugin.text("gui.rr-last-bang").replace("<player>", names[seat]);
        payWinner(winner);
        Player victim = player(seat);
        each(p -> {
            Fx.sound(p, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.7f);
            Fx.sound(p, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 0.8f);
            Fx.title(p, plugin.comp(plugin.text("messages.title-bang")), plugin.comp(plugin.text("messages.subtitle-bang"), "player", names[seat]), 0, 25, 10);
        });
        if (victim != null) {
            Fx.burst(victim, Particle.CRIT, 40, 0.5, 0.4, 1.7);
            Fx.burst(victim, Particle.LARGE_SMOKE, 15, 0.3, 0.02, 1.7);
            Fx.burst(victim, Particle.DAMAGE_INDICATOR, 10, 0.4, 0.1, 1.5);
        }
        for (int s = 0; s < 2; s++) render(s);
        plugin.later(30, () -> announce(winner, plugin.text("messages.rr-bang-detail").replace("<player>", names[seat])));
        if (victim != null) hurt(victim);
    }

    /** What the shot does to the one it went off for: some damage, or death when the server says so. Never more than that. */
    private void hurt(Player p) {
        try {
            Settings s = plugin.settings();
            if (s.rouletteLethal) {
                plugin.shot.add(p.getUniqueId());
                try { p.setHealth(0); } finally { plugin.shot.remove(p.getUniqueId()); }     // the death event has used it by now; if it never came, it must not colour a later death
                return;
            }
            // never below one point of health, and never more health than the player had (a player on half a heart is not healed by the shot)
            double now = p.getHealth();
            p.setHealth(Math.min(now, Math.max(1.0, now - s.rouletteDamage)));
            p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 120, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 1));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("The shot's effect on " + p.getName() + " failed: " + e);
        }
    }

    // ------------------------------------------------------------------ leaving

    @Override
    void leave(int seat, boolean loggedOff) {
        if (over) return;
        // walking away from the table in the middle of the game is a forfeit: the other player takes the pot
        over = true;
        busy = false;
        winner = 1 - seat;
        loser = seat;
        plugin.ended(this);
        payWinner(winner);
        for (int s = 0; s < 2; s++) { if (s != seat) { render(s); } }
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
