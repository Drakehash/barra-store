package dev.barrapvp.cosmetics.core;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** SHA-1 helpers for the resource pack hash the Minecraft client wants. */
public final class PackHash {
    private PackHash() {}

    /** "auto" (or empty) means: download the pack and work the hash out ourselves. */
    public static boolean isAuto(String cfg) { return cfg == null || cfg.isBlank() || cfg.trim().equalsIgnoreCase("auto"); }

    public static boolean isSha1Hex(String s) { return s != null && s.trim().matches("(?i)[0-9a-f]{40}"); }

    public static byte[] fromHex(String s) {
        s = s.trim();
        if (!isSha1Hex(s)) throw new IllegalArgumentException("not a 40-character hex SHA-1: " + s);
        byte[] out = new byte[20];
        for (int i = 0; i < 20; i++) out[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return out;
    }

    public static String toHex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    public static byte[] sha1(byte[] data) {
        try { return MessageDigest.getInstance("SHA-1").digest(data); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
