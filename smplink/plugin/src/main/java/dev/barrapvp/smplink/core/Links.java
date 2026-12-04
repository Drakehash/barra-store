package dev.barrapvp.smplink.core;

import java.util.*;

/**
 * Decides where a portal sends you. Pure Java so it can be tested without a server.
 * The "SMP group" is the SMP world plus its nether and end worlds.
 */
public final class Links {
    public enum Dim { NORMAL, NETHER, THE_END }
    public enum Portal { NETHER, END }

    /** What should happen to a portal trip. */
    public enum Action {
        NONE,           // leave it to the server
        TO_NETHER,      // SMP world -> nether world, coordinates / 8
        TO_END,         // SMP world -> end world spawn platform
        TO_SMP_SCALED,  // any nether -> SMP world, coordinates * 8
        TO_SMP_SPAWN    // any end -> SMP world (bed, otherwise world spawn)
    }

    /** Where the vanilla end spawn platform is. */
    public static final double END_X = 100.5, END_Y = 49, END_Z = 0.5;
    public static final float END_YAW = 90f;

    private final String smp, nether, end;
    private final boolean allNetherAndEnd;

    public Links(String smpWorld, String netherWorld, String endWorld, boolean allNetherAndEnd) {
        this.smp = Objects.requireNonNull(smpWorld);
        this.nether = Objects.requireNonNull(netherWorld);
        this.end = Objects.requireNonNull(endWorld);
        this.allNetherAndEnd = allNetherAndEnd;
    }

    public String smpWorld() { return smp; }
    public String netherWorld() { return nether; }
    public String endWorld() { return end; }

    /** True if this world is the SMP world, or a nether/end that belongs to it. */
    public boolean inGroup(String world, Dim dim) {
        if (world == null) return false;
        if (world.equalsIgnoreCase(smp) || world.equalsIgnoreCase(nether) || world.equalsIgnoreCase(end)) return true;
        return allNetherAndEnd && (dim == Dim.NETHER || dim == Dim.THE_END);
    }

    /** Where a portal from this world should go. */
    public Action route(String fromWorld, Dim fromDim, Portal portal) {
        if (fromWorld == null || portal == null) return Action.NONE;
        if (fromWorld.equalsIgnoreCase(smp)) return portal == Portal.NETHER ? Action.TO_NETHER : Action.TO_END;
        if (!inGroup(fromWorld, fromDim)) return Action.NONE;
        if (fromDim == Dim.NETHER && portal == Portal.NETHER) return Action.TO_SMP_SCALED;
        if (fromDim == Dim.THE_END && portal == Portal.END) return Action.TO_SMP_SPAWN;
        return Action.NONE;   // e.g. an end portal frame inside a nether world: let the server decide
    }

    /** Overworld -> nether is /8, nether -> overworld is *8, then kept inside the border. */
    public static double scale(double coord, Action a, double borderCentre, double borderRadius) {
        double v = a == Action.TO_NETHER ? coord / 8.0 : a == Action.TO_SMP_SCALED ? coord * 8.0 : coord;
        double min = borderCentre - borderRadius + 16, max = borderCentre + borderRadius - 16;
        if (min > max) return borderCentre;
        return Math.max(min, Math.min(max, v));
    }

    /** Keep a height inside the world so the portal search has somewhere to look. */
    public static int clampY(double y, int minHeight, int maxHeight) {
        int lo = minHeight + 1, hi = maxHeight - 3;
        if (lo > hi) return minHeight;
        return (int) Math.max(lo, Math.min(hi, Math.floor(y)));
    }

    /**
     * Should a respawn (after dying, or leaving the end) be moved to the SMP world?
     * Only when it happened in the SMP group's nether or end and the server picked a world outside the group.
     * Deaths in the SMP world itself are left alone, so your normal respawn setup still works there.
     */
    public boolean moveRespawn(String fromWorld, Dim fromDim, String respawnWorld, Dim respawnDim) {
        return fromDim != Dim.NORMAL && inGroup(fromWorld, fromDim) && !inGroup(respawnWorld, respawnDim);
    }

    /** The Multiverse-Inventories commands that put the SMP world, nether and end in one group sharing everything. */
    public List<String> inventoryCommands(String group, List<String> otherNetherEnd) {
        LinkedHashSet<String> worlds = new LinkedHashSet<>(List.of(smp, nether, end));
        if (allNetherAndEnd) worlds.addAll(otherNetherEnd);
        String list = String.join(",", worlds);
        LinkedHashSet<String> fromDefault = new LinkedHashSet<>(worlds);
        fromDefault.remove(smp);
        return List.of(
            "mvinv remove-worlds default " + String.join(",", fromDefault),
            "mvinv create-group " + group + " " + list + " all",
            "mvinv add-worlds " + group + " " + list,
            "mvinv check-group-conflict");
    }

    public static boolean isValidGroupName(String g) { return g != null && g.matches("[A-Za-z0-9_-]{1,32}"); }
}
