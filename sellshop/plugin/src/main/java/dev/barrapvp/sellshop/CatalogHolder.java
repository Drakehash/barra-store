package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;

/** One open price list. */
final class CatalogHolder extends GuiHolder {
    int page;
    Catalog.Filter filter = Catalog.Filter.ALL;
}
