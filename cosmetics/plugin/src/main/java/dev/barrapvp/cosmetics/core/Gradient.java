package dev.barrapvp.cosmetics.core;

import java.awt.Color;

public final class Gradient {
    private Gradient() {}

    /** n colours (0xRRGGBB) running through the stops; no stops = rainbow. n==1 gives the first colour. */
    public static int[] colors(int n, int[] stops) {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            double t = n == 1 ? 0 : (double) i / (n - 1);
            if (stops == null || stops.length == 0) {
                out[i] = Color.HSBtoRGB((float) (t * 0.83), 0.85f, 1f) & 0xFFFFFF;   // red -> violet, not a full loop
            } else if (stops.length == 1) {
                out[i] = stops[0];
            } else {
                double pos = t * (stops.length - 1);
                int a = Math.min((int) pos, stops.length - 2);
                out[i] = mix(stops[a], stops[a + 1], pos - a);
            }
        }
        return out;
    }

    static int mix(int c1, int c2, double f) {
        int r = (int) Math.round(((c1 >> 16) & 255) * (1 - f) + ((c2 >> 16) & 255) * f);
        int g = (int) Math.round(((c1 >> 8) & 255) * (1 - f) + ((c2 >> 8) & 255) * f);
        int b = (int) Math.round((c1 & 255) * (1 - f) + (c2 & 255) * f);
        return (r << 16) | (g << 8) | b;
    }
}
