# SellShop

`/shop` opens a double chest. Put woods and ores in it, close it (or click **SELL**) and you are paid.
`/shop list` is a price list of **every item in the game**: each one says **Sellable** and its price, or **Not sellable**.

**Download:** [SellShop.jar](download/SellShop.jar) · [IntelliJ project (zip)](download/SellShop-IntelliJ-project.zip)

## Install

1. Put `SellShop.jar` in `plugins/`.
2. You need **Vault** and an economy plugin (EssentialsX works). Paper 1.21+, Java 21.
3. Restart the server.
4. If CmdLock is installed, let players use the command once: `/cmdlock add shop`.

SellShop loads before SimpleShop / BarraShop / ShopGUIPlus / ChestShop, so `/shop` is always SellShop's when one of them is installed.
Their own command keeps working with the plugin name in front (`/simpleshop:shop` and so on). If some other plugin that loads earlier
already owns `/shop`, SellShop takes it over too; set `takeover-command: false` in `config.yml` to stop that one.

`/shop` only opens in the worlds listed under `settings.worlds` (`[]` means every world); anywhere else it says the shop isn't open there.

## Commands

| Command | What it does |
| --- | --- |
| `/shop` | Opens the sell chest. |
| `/shop list [page] [sellable\|not]` | The price list (every item, 45 to a page). |
| `/shop price [item]` | The price of the item in your hand, or of an item by name (`/shop price nacre`). |
| `/shop reload` | Reloads `config.yml` (needs `sellshop.admin`, ops have it). |

Permissions: `sellshop.use` (everyone, default true) and `sellshop.admin` (ops).

## How selling works

* The chest has 45 item slots. The bottom row has **Price List**, **SELL** and **Close**.
* The SELL button shows what is inside, what you get, and the biggest lines.
* Closing the chest sells everything inside (`sell-on-close: true`). With `false`, closing gives the items back and only the SELL button sells.
* Only **plain** items sell: a log with a custom name, lore or any special data is refused, so a custom item made from netherite or amethyst
  (like the Abyssal Shotgun or Chorus Dust) can never be sold as the real thing.
* Nothing is lost: if the economy can't pay, the items go back to the player. If the inventory is full, they drop at the player's feet.
* Creative players can't sell (`allow-creative: false`), and `/shop` only works in the worlds listed under `worlds`
  (smp3, smp3_nether, smp3_the_end, underworld, the_depths; `[]` means every world).

## Prices

Dollars each, as shipped. Blocks are worth 9 of what they are made from, planks are a quarter of a log, so converting never makes money.

| Group | Price |
| --- | --- |
| Logs, wood, stripped logs and wood (oak, spruce, birch, jungle, acacia, dark oak) | $1.00 (planks $0.25) |
| Mangrove, cherry, pale oak | $1.40 (planks $0.35) |
| Crimson and warped stems and hyphae | $1.20 (planks $0.30) |
| Bamboo block / stripped | $0.60 (planks $0.30) |
| Coal | $2.00 (block $18) |
| Copper ingot / raw copper | $1.00 / $0.80 |
| Iron ingot / raw iron | $3.00 / $2.50 |
| Gold ingot / raw gold | $5.00 / $4.00 |
| Redstone / lapis / quartz / amethyst shard | $0.50 / $0.75 / $1.50 / $1.50 |
| Emerald | $15.00 |
| Diamond | $40.00 (block $360) |
| Ancient debris / netherite scrap / netherite ingot | $95 / $100 / $420 (block $3,780) |
| **Nacre** (The Depths) | $60.00 |
| **Nautilus Stone** (The Depths) | $50.00 |
| **Abyssal Ingot** (UnstableLands) | $5,000.00 |
| **Abyssal Nugget** (UnstableLands) | $555.55 |

Ores sell for what they smelt or drop into (iron ore = raw iron, and so on), and every block is 9 of its item.

To change prices, edit `prices:` in `config.yml` and run `/shop reload`. `settings.price-multiplier` scales every price at once
(`0.5` halves them, `2.0` doubles them). Prices are rounded down to the cent.

## The server's own resources

Custom resources are listed under `custom-items:` in `config.yml`. Each one is recognised by the tag its plugin writes on the item
(`match-key` / `match-value`), so a plain nautilus shell is never Nacre. To add one, copy an entry and set its `material`, `match-key`,
`match-value` and `price`. It then shows up in `/shop list` with the **Server resource** label.

## What the plugin can't do

* The price lines are in the price list (`/shop list`), the sell chest button and `/shop price`. Showing them on every item in everyone's
  inventory would need a packet library such as ProtocolLib, which this plugin deliberately doesn't depend on.

## Building

`mvn package` in `plugin/` makes `target/SellShop.jar`. The rules (prices, click handling, money maths) are plain Java in
`plugin/src/main/java/dev/barrapvp/sellshop/core`, tested by `plugin/core-test/SellHarness.java` (`npm test` runs it).
