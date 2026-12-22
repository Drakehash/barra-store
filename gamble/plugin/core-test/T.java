import java.util.List;
import java.util.Objects;

/** The smallest possible test helper: counts checks, remembers failures, prints them at the end. */
final class T {
    private T() {}

    static int passed, failed;
    static final java.util.List<String> failures = new java.util.ArrayList<>();
    static String section = "";

    static void section(String s) { section = s; }

    static void check(String what, boolean ok) {
        if (ok) { passed++; return; }
        failed++;
        failures.add("[" + section + "] " + what);
    }

    static void eq(String what, Object actual, Object expected) {
        boolean ok = Objects.equals(actual, expected);
        if (ok) { passed++; return; }
        failed++;
        failures.add("[" + section + "] " + what + ": got " + actual + ", expected " + expected);
    }

    static void throwsIt(String what, Runnable r) {
        try { r.run(); } catch (RuntimeException e) { passed++; return; }
        failed++;
        failures.add("[" + section + "] " + what + ": nothing was thrown");
    }

    static List<String> cards(String s) { return List.of(s.trim().split("\\s+")); }
}
