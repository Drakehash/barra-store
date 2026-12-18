package dev.barrapvp.sellshop;

import dev.barrapvp.sellshop.core.Catalog;
import dev.barrapvp.sellshop.core.Money;
import dev.barrapvp.sellshop.core.PriceBook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Everything about prices that needs Minecraft: which items on this server have one, how to tell a plain item from one of the
 * server's own resources, and the price list. Built from config.yml by {@link #load}; a reload builds a new one.
 *
 * <p>Only a plain item sells: no name, no lore, no special data. That is what keeps a custom item that happens to be made of
 * netherite or amethyst (the Abyssal Shotgun, a drug) from being sold as the real thing. The server's own resources are the exception:
 * each is recognised by the tag its plugin writes on it, and has its own price.
 */
final class Prices {

    /** One of the server's own resources (Nacre, an Abyssal ingot...). */
    static final class Custom {
        final String id;
        final String key;
        final String name;
        final TextColor color;
        final Material material;
        final NamespacedKey model;
        final NamespacedKey matchKey;
        final String matchValue;

        Custom(String id, String name, TextColor color, Material material, NamespacedKey model, NamespacedKey matchKey, String matchValue) {
            this.id = id;
            this.key = PriceBook.customKey(id);
            this.name = name;
            this.color = color;
            this.material = material;
            this.model = model;
            this.matchKey = matchKey;
            this.matchValue = matchValue;
        }

        /** The item must be made of the right material, and carry the plugin's tag (or, with no tag configured, its item model). */
        boolean matches(ItemStack s) {
            if (s.getType() != material || !s.hasItemMeta()) return false;
            ItemMeta meta = s.getItemMeta();
            if (matchKey != null) {
                PersistentDataContainer pdc = meta.getPersistentDataContainer();
                return pdc.has(matchKey, PersistentDataType.STRING) && matchValue.equals(pdc.get(matchKey, PersistentDataType.STRING));
            }
            return model != null && meta.hasItemModel() && model.equals(meta.getItemModel());
        }

        /** How it looks in the price list. */
        ItemStack display() {
            ItemStack it = new ItemStack(material);
            ItemMeta meta = it.getItemMeta();
            meta.itemName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
            if (model != null) meta.setItemModel(model);
            it.setItemMeta(meta);
            return it;
        }
    }

    final PriceBook book;
    final List<Custom> customs;
    /** Every item in the game in price-list order. */
    final List<Catalog.Entry> catalog;
    /** Names in the config that aren't items on this server version (usually items added by a newer Minecraft). */
    final List<String> skipped;

    private final Map<Material, String> plain;
    private final Map<String, Material> items;
    private final Map<String, Custom> customByKey;

    private Prices(PriceBook book, List<Custom> customs, List<Catalog.Entry> catalog, List<String> skipped, Map<Material, String> plain,
                   Map<String, Material> items) {
        this.book = book;
        this.customs = customs;
        this.catalog = catalog;
        this.skipped = skipped;
        this.plain = plain;
        this.items = items;
        this.customByKey = new LinkedHashMap<>();
        for (Custom c : customs) customByKey.put(c.key, c);
    }

    static Prices load(ConfigurationSection root, Logger log) {
        double multiplier = root.getDouble("settings.price-multiplier", 1.0);
        if (Double.isNaN(multiplier) || Double.isInfinite(multiplier) || multiplier <= 0) {
            log.warning("settings.price-multiplier must be above 0 (it is " + multiplier + "), using 1.0 instead.");
            multiplier = 1.0;
        }

        Map<String, Long> base = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        Map<Material, String> plain = new EnumMap<>(Material.class);
        List<String> skipped = new ArrayList<>();

        ConfigurationSection prices = root.getConfigurationSection("prices");
        if (prices != null) {
            for (String group : prices.getKeys(false)) {
                ConfigurationSection g = prices.getConfigurationSection(group);
                if (g == null) continue;
                for (String name : g.getKeys(false)) {
                    Material m = Material.matchMaterial(name);
                    if (m == null || m.isLegacy() || m.isAir() || !m.isItem()) {
                        skipped.add(name);
                        continue;
                    }
                    long cents = Money.parse(g.get(name));
                    if (cents <= 0) {
                        log.warning("prices." + group + "." + name + " is not a valid price (" + g.get(name) + "), so it can't be sold.");
                        continue;
                    }
                    if (base.put(m.name(), cents) == null) order.add(m.name());
                    plain.put(m, m.name());
                }
            }
        }

        List<Custom> customs = new ArrayList<>();
        ConfigurationSection cs = root.getConfigurationSection("custom-items");
        if (cs != null) {
            for (String id : cs.getKeys(false)) {
                ConfigurationSection c = cs.getConfigurationSection(id);
                if (c == null) continue;
                Custom custom = readCustom(id, c, log);
                if (custom == null) continue;
                long cents = Money.parse(c.get("price"));
                if (cents <= 0) {
                    log.warning("custom-items." + id + ".price is not a valid price (" + c.get("price") + "), so it can't be sold.");
                    continue;
                }
                base.put(custom.key, cents);
                customs.add(custom);
            }
        }

        PriceBook book = new PriceBook(base, multiplier);

        Map<String, Material> items = new LinkedHashMap<>();
        for (Material m : Material.values()) {
            if (!m.isLegacy() && !m.isAir() && m.isItem()) items.put(m.name(), m);
        }
        List<String> customKeys = new ArrayList<>();
        for (Custom c : customs) customKeys.add(c.key);
        List<Catalog.Entry> catalog = Catalog.build(customKeys, order, items.keySet(), book);
        return new Prices(book, customs, catalog, skipped, plain, items);
    }

    private static Custom readCustom(String id, ConfigurationSection c, Logger log) {
        String where = "custom-items." + id;
        Material material = Material.matchMaterial(c.getString("material", ""));
        if (material == null || material.isLegacy() || material.isAir() || !material.isItem()) {
            log.warning(where + ".material is not an item on this server (" + c.getString("material") + "), so it is skipped.");
            return null;
        }
        NamespacedKey matchKey = null;
        String matchValue = c.getString("match-value", "");
        String rawKey = c.getString("match-key", "");
        if (!rawKey.isEmpty()) {
            matchKey = NamespacedKey.fromString(rawKey.toLowerCase(Locale.ROOT));
            if (matchKey == null || matchValue.isEmpty()) {
                log.warning(where + " needs a valid match-key and a match-value, so it is skipped.");
                return null;
            }
        }
        NamespacedKey model = null;
        String rawModel = c.getString("model", "");
        if (!rawModel.isEmpty()) {
            model = NamespacedKey.fromString(rawModel.toLowerCase(Locale.ROOT));
            if (model == null) {
                log.warning(where + ".model is not a valid key (" + rawModel + "), so it is skipped.");
                return null;
            }
        }
        if (matchKey == null && model == null) {
            log.warning(where + " needs a match-key (or at least a model) to tell it from a plain item, so it is skipped.");
            return null;
        }
        TextColor color = TextColor.fromHexString(c.getString("color", "#FFFFFF"));
        if (color == null) color = TextColor.color(0xFFFFFF);
        return new Custom(id, c.getString("name", id), color, material, model, matchKey, matchValue);
    }

    // ------------------------------------------------------------------------------------------------ looking things up

    /** The price-book key of this stack, or null when it can't be sold. */
    String keyOf(ItemStack s) {
        try {
            if (s == null || s.getType().isAir()) return null;
            String key = null;
            if (s.hasItemMeta()) {
                for (Custom c : customs) {
                    if (c.matches(s)) {
                        key = c.key;
                        break;
                    }
                }
            } else {
                key = plain.get(s.getType());
            }
            return key != null && book.unitCents(key) > 0 ? key : null;
        } catch (RuntimeException e) {
            return null; // anything odd about an item means it doesn't sell
        }
    }

    /** Price of one item of this plain material (0 = not sellable); ignores any special data. */
    long plainCents(Material m) {
        String key = plain.get(m);
        return key == null ? 0 : book.unitCents(key);
    }

    /** True when the material has a price in the config (even if this stack is too special to sell). */
    boolean isPriced(Material m) {
        return plainCents(m) > 0;
    }

    Custom customOf(String key) {
        return customByKey.get(key);
    }

    /** A custom resource by the id used in the config ("nacre"), or null. */
    Custom customById(String id) {
        return customByKey.get(PriceBook.customKey(id));
    }

    /** What the item shows as in the price list (no price lines yet), or null if it isn't known any more (after a reload). */
    ItemStack display(Catalog.Entry e) {
        if (e.custom()) {
            Custom c = customByKey.get(e.key());
            return c == null ? null : c.display();
        }
        Material m = items.get(e.key());
        return m == null ? null : new ItemStack(m);
    }

    /** Text for a message (MiniMessage): the item's name in the player's own language, or the custom resource's name. */
    String nameTag(String key) {
        Custom c = customByKey.get(key);
        if (c != null) return MiniMessage.miniMessage().escapeTags(c.name);
        Material m = items.get(key);
        return m == null ? MiniMessage.miniMessage().escapeTags(key) : "<lang:" + m.translationKey() + ">";
    }

    /** nameTag for a plain material. */
    String nameTag(Material m) {
        return "<lang:" + m.translationKey() + ">";
    }

    /** Lower-case names of everything with a price, for tab completion. */
    List<String> names() {
        List<String> out = new ArrayList<>();
        for (Catalog.Entry e : catalog) {
            if (!e.sellable()) continue;
            out.add(e.custom() ? customByKey.get(e.key()).id.toLowerCase(Locale.ROOT) : e.key().toLowerCase(Locale.ROOT));
        }
        return out;
    }
}
