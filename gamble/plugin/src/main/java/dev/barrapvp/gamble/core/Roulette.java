package dev.barrapvp.gamble.core;

import java.util.random.RandomGenerator;

/**
 * Russian roulette: a six-chamber revolver with some bullets, two players take turns pulling the trigger on themselves, and whoever it goes off for
 * loses. The bullets are in random chambers and the cylinder starts at a random chamber, so with one bullet each player has exactly a one in two
 * chance whoever starts. (With more bullets the player who starts is a little worse off, so the table picks who starts by chance.)
 */
public final class Roulette {
    public static final int CHAMBERS = 6;

    private final boolean[] loaded = new boolean[CHAMBERS];
    private final boolean[] spent = new boolean[CHAMBERS];
    private int position;          // the chamber under the hammer
    private int actor;
    private int pulls;
    private int loser = -1;

    /** {@code bullets} 1..5. {@code firstActor} is the seat that pulls first. */
    public Roulette(int bullets, int firstActor, RandomGenerator rng) {
        if (bullets < 1 || bullets > CHAMBERS - 1) throw new IllegalArgumentException("bullets " + bullets);
        if (firstActor != 0 && firstActor != 1) throw new IllegalArgumentException("firstActor " + firstActor);
        int put = 0;
        while (put < bullets) {
            int c = rng.nextInt(CHAMBERS);
            if (!loaded[c]) { loaded[c] = true; put++; }
        }
        position = rng.nextInt(CHAMBERS);
        actor = firstActor;
    }

    /** A game with the bullets exactly where a test wants them. */
    public static Roulette withChambers(boolean[] loaded, int position, int firstActor) {
        Roulette r = new Roulette(1, firstActor, new java.util.Random(0));
        java.util.Arrays.fill(r.loaded, false);
        for (int i = 0; i < CHAMBERS; i++) r.loaded[i] = loaded[i];
        r.position = position;
        return r;
    }

    public int actor() { return loser >= 0 ? -1 : actor; }

    public boolean finished() { return loser >= 0; }

    /** The seat the bullet went off for, or -1. */
    public int loser() { return loser; }

    /** The seat that did not get shot, or -1. */
    public int winner() { return loser < 0 ? -1 : 1 - loser; }

    public int position() { return position; }

    public int pulls() { return pulls; }

    public boolean spent(int chamber) { return spent[chamber]; }

    /** True once the chamber has been fired: only then does the table show what was in it. */
    public boolean wasLoaded(int chamber) { return spent[chamber] && loaded[chamber]; }

    public int bulletsLeft() {
        int n = 0;
        for (int i = 0; i < CHAMBERS; i++) if (loaded[i] && !spent[i]) n++;
        return n;
    }

    /** The actor pulls the trigger. Returns true when the shot went off (the actor lost). */
    public boolean pull() {
        if (finished()) throw new IllegalStateException("the game is over");
        boolean bang = loaded[position];
        spent[position] = true;
        pulls++;
        if (bang) {
            loser = actor;
        } else {
            position = (position + 1) % CHAMBERS;
            actor = 1 - actor;
        }
        return bang;
    }
}
