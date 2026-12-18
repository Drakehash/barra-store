package dev.barrapvp.sellshop;

import java.util.UUID;

/** One open sell chest. */
final class SellHolder extends GuiHolder {
    final UUID owner;
    /** Set once the chest has been dealt with (sold or given back), so that happens exactly once. */
    boolean settled;
    boolean refreshQueued;

    SellHolder(UUID owner) {
        this.owner = owner;
    }
}
