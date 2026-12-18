package dev.barrapvp.sellshop.core;

import java.util.Collection;

/**
 * What a click or a drag in the sell chest may do. The chest has {@code area} item slots (the first ones) and a row of buttons after them.
 * Only an explicit list of actions is allowed; anything else, including actions future versions add, is denied.
 * Action names are the names of Bukkit's InventoryAction.
 */
public final class ClickRules {
    private ClickRules() {}

    public enum Verdict {
        /** Let the game do it. */
        ALLOW,
        /** Cancel it quietly. */
        DENY,
        /** Cancel it and tell the player that item can't be sold. */
        REJECT
    }

    /**
     * @param action       InventoryAction name
     * @param topClicked   the click was in the chest (not in the player's own inventory)
     * @param rawSlot      the slot clicked
     * @param area         how many item slots the chest has before its button row
     * @param cursorOk     the item on the cursor is empty or sellable
     * @param swapOk       the item a number key or the swap-hands key would bring in is empty or sellable
     * @param currentOk    the item in the clicked slot is empty or sellable (matters for shift-clicking out of the player's inventory)
     */
    public static Verdict click(String action, boolean topClicked, int rawSlot, int area, boolean cursorOk, boolean swapOk, boolean currentOk) {
        if (topClicked) {
            if (rawSlot < 0 || rawSlot >= area) return Verdict.DENY; // the buttons are handled by the plugin, nothing may move there
            switch (action) {
                case "PICKUP_ALL":
                case "PICKUP_SOME":
                case "PICKUP_HALF":
                case "PICKUP_ONE":
                case "MOVE_TO_OTHER_INVENTORY": // taking things out
                    return Verdict.ALLOW;
                case "PLACE_ALL":
                case "PLACE_SOME":
                case "PLACE_ONE":
                case "SWAP_WITH_CURSOR": // putting the cursor's item in
                    return cursorOk ? Verdict.ALLOW : Verdict.REJECT;
                case "HOTBAR_SWAP":
                case "HOTBAR_MOVE_AND_READD": // number keys, swap-hands key
                    return swapOk ? Verdict.ALLOW : Verdict.REJECT;
                default: // dropping, cloning, double-click gathering, bundles, anything unknown
                    return Verdict.DENY;
            }
        }
        switch (action) {
            case "COLLECT_TO_CURSOR": // a double-click would gather from the chest too, buttons included
                return Verdict.DENY;
            case "MOVE_TO_OTHER_INVENTORY": // shift-click from the player's inventory into the chest
                return currentOk ? Verdict.ALLOW : Verdict.REJECT;
            case "NOTHING":
            case "PICKUP_ALL":
            case "PICKUP_SOME":
            case "PICKUP_HALF":
            case "PICKUP_ONE":
            case "PLACE_ALL":
            case "PLACE_SOME":
            case "PLACE_ONE":
            case "SWAP_WITH_CURSOR":
            case "DROP_ALL_CURSOR":
            case "DROP_ONE_CURSOR":
            case "DROP_ALL_SLOT":
            case "DROP_ONE_SLOT":
            case "HOTBAR_MOVE_AND_READD":
            case "HOTBAR_SWAP":
            case "CLONE_STACK":
            case "UNKNOWN":
            case "PICKUP_FROM_BUNDLE":
            case "PICKUP_ALL_INTO_BUNDLE":
            case "PICKUP_SOME_INTO_BUNDLE":
            case "PLACE_FROM_BUNDLE":
            case "PLACE_ALL_INTO_BUNDLE":
            case "PLACE_SOME_INTO_BUNDLE": // ordinary things in the player's own inventory
                return Verdict.ALLOW;
            default: // an action this plugin has never heard of: better to do nothing than to guess
                return Verdict.DENY;
        }
    }

    /**
     * Dragging a stack across slots.
     *
     * @param rawSlots the slots the drag covers
     * @param topSize  how many slots the chest has (all of them, buttons too)
     */
    public static Verdict drag(Collection<Integer> rawSlots, int topSize, int area, boolean cursorOk) {
        boolean touchesArea = false;
        for (int raw : rawSlots) {
            if (raw < 0) return Verdict.DENY;
            if (raw < topSize) {
                if (raw >= area) return Verdict.DENY;
                touchesArea = true;
            }
        }
        return touchesArea && !cursorOk ? Verdict.REJECT : Verdict.ALLOW;
    }
}
