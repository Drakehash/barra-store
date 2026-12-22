/** Runs every rule check of the Gamble core (no Minecraft needed). Usage: GambleHarness [path to config.yml]. */
public final class GambleHarness {
    public static void main(String[] args) {
        long t0 = System.currentTimeMillis();
        CardTests.run();
        BlackjackTests.run();
        HoldemTests.run();
        OtherTests.run();
        System.out.println((T.failed == 0 ? "OK   " : "FAIL ") + "so far: " + T.passed + " checks");
        for (String f : T.failures) System.out.println("  FAILED " + f);
        System.out.println((T.failed == 0 ? "ALL OK: " : "FAILED: ") + T.passed + " passed, " + T.failed + " failed (" + (System.currentTimeMillis() - t0) + " ms)");
        if (T.failed > 0) System.exit(1);
    }
}
