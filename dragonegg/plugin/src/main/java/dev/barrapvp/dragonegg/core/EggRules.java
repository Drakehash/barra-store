package dev.barrapvp.dragonegg.core;

/** Plain rules with no Bukkit types, so they can be tested without a server. */
public final class EggRules {
    private EggRules() {}

    /**
     * Should an inventory click be cancelled?
     *
     * @param action       InventoryAction name, e.g. PLACE_ALL, MOVE_TO_OTHER_INVENTORY, HOTBAR_SWAP
     * @param clickedTop   the clicked slot is in the top (container) inventory
     * @param topIsOwn     the top inventory is the player's own crafting/creative grid, not a container
     * @param cursorEgg    the item on the cursor is a dragon egg
     * @param currentEgg   the item in the clicked slot is a dragon egg
     * @param swapEgg      the hotbar/offhand item used by a number-key or F swap is a dragon egg
     * @param cursorBundle the item on the cursor is a bundle
     * @param currentBundle the item in the clicked slot is a bundle
     */
    public static boolean blocksClick(String action, boolean clickedTop, boolean topIsOwn,
                                      boolean cursorEgg, boolean currentEgg, boolean swapEgg,
                                      boolean cursorBundle, boolean currentBundle) {
        // Bundles are containers that live in the player's own inventory.
        if ((cursorEgg && currentBundle) || (currentEgg && cursorBundle)) return true;
        if (topIsOwn) return false;
        String a = action == null ? "" : action;
        if (clickedTop) {
            if (cursorEgg && (a.startsWith("PLACE_") || a.equals("SWAP_WITH_CURSOR"))) return true;
            if (swapEgg && a.equals("HOTBAR_SWAP")) return true;
            return false;
        }
        // Shift-click from the player's inventory into the container.
        return currentEgg && a.equals("MOVE_TO_OTHER_INVENTORY");
    }

    /** Does a drag put an egg into the container? rawSlots below topSize are container slots. */
    public static boolean blocksDrag(boolean egg, boolean topIsOwn, int topSize, Iterable<Integer> rawSlots) {
        if (!egg || topIsOwn) return false;
        for (int s : rawSlots) if (s < topSize) return true;
        return false;
    }

    /** Amount for a MULTIPLY_SCALAR_1 modifier so max health becomes base x multiplier. */
    public static double modifierAmount(double multiplier) {
        return multiplier <= 1.0 ? 0.0 : multiplier - 1.0;
    }
}
