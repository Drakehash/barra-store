import dev.barrapvp.clientguard.core.Detector;
import java.util.*;

public class DetectorHarness {
    static int fails = 0;
    static void check(boolean ok, String w) { System.out.println((ok ? "PASS " : "FAIL ") + w); if (!ok) fails++; }
    public static void main(String[] x) {
        Detector d = new Detector(List.of("meteor", "wurst", "liquid bounce", ""), List.of("meteor", "wurst", "baritone"));
        check("meteor".equals(d.badBrand("Meteor-Client")) && "wurst".equals(d.badBrand("WURST")) && "liquidbounce".equals(d.badBrand("LiquidBounce")), "cheat brands caught (any case, dashes, spaces)");
        check(d.badBrand("vanilla") == null && d.badBrand("fabric") == null && d.badBrand("Geyser") == null && d.badBrand("lunarclient:v2") == null, "normal clients pass");
        check(d.badBrand(null) == null && d.badBrand("") == null, "no brand passes");
        check("baritone".equals(d.badChannel("baritone:main")) && "wurst".equals(d.badChannel("wurst:zoom")), "cheat mod channels caught");
        check(d.badChannel("minecraft:brand") == null && d.badChannel("voicechat:secret") == null && d.badChannel("fabric:registry/sync") == null, "normal mod channels pass");
        System.out.println(fails == 0 ? "ALL OK" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
    }
}
