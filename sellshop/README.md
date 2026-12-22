# SellShop

`/sell` opens a double chest. Put woods and ores in it, close it (or click **SELL**) and you are paid. **The more of one item you sell
at once, the less each one pays** (see *Bulk price*).
`/sell list` is a price list of **every item in the game**: each one says **Sellable** and its price, or **Not sellable**.
`/shop` is the **buy shop**: cobwebs, name tags and potion ingredients, bought with server money.

**Download:** [SellShop.jar](download/SellShop.jar) · [IntelliJ project (zip)](download/SellShop-IntelliJ-project.zip)

## Install

1. Put `SellShop.jar` in `plugins/`.
2. You need **Vault** and an economy plugin (EssentialsX works). Paper 1.21+, Java 21.
3. Restart the server.
4. If CmdLock is installed, let players use both commands once: `/cmdlock add sell` and `/cmdlock add shop`.

SellShop loads before SimpleShop / BarraShop / ShopGUIPlus / ChestShop, so `/shop` is always SellShop's when one of them is installed.
Their own command keeps working with the plugin name in front (`/simpleshop:shop` and so on). If some other plugin that loads earlier
already owns `/shop` or `/sell` (EssentialsX has its own `/sell`), SellShop takes it over too (`/essentials:sell` still works);
set `takeover-command: false` in `config.yml` to stop that.

`/sell` only opens in the worlds listed under `settings.worlds` (`[]` means every world); anywhere else it says the shop isn't open there.
`/shop` follows the same list, unless you give it its own under `shop.worlds`.

**Command conflicts (1.1.1):** `/sell` and `/shop` always open SellShop, even with EssentialsX, an old shop plugin or a `sell:` alias in
`commands.yml`. SellShop claims both commands again once the server has fully started (and once more 10 seconds later), and if something
still grabs them, a typed `/sell` or `/shop` is sent to `/sellshop:sell` / `/sellshop:shop`. The other plugin's version still works with its
prefix, e.g. `/essentials:sell`. If you use CmdLock, block EssentialsX's selling with `essentials:sell` in `always-blocked` (not plain `sell`).

**Updating from 1.0.0:** `/shop` used to open the sell chest. It now opens the buy shop, and the sell chest is `/sell`. Your old
`config.yml` keeps working: the new `shop:` and `dynamic-pricing:` sections and their texts are taken from the jar until you add them to
your own file. To change the shop or the bulk price, copy those sections from the jar's `config.yml` (or delete your file and let the plugin
write a new one) and edit them. The old file's `usage` message still says `/shop`; replace it with the new one to see the new help text.

## Commands

| Command | What it does |
| --- | --- |
| `/sell` | Opens the sell chest. (`/sellshop` also works.) |
| `/sell list [page] [sellable\|not]` | The price list (every item, 45 to a page). |
| `/sell price [item]` | The price of the item in your hand, or of an item by name (`/sell price nacre`). |
| `/sell reload` | Reloads `config.yml` (needs `sellshop.admin`, ops have it). Reloads the shop too. |
| `/shop` | Opens the buy shop. |

`/shop sell`, `/sell shop`, `/shop list` and the others also work, so nobody gets an error for typing the wrong one.

Permissions: `sellshop.use` (`/sell`, everyone), `sellshop.buy` (`/shop`, everyone) and `sellshop.admin` (ops).

## The shop (`/shop`)

A purple double chest: cobwebs and name tags in the middle, a divider, and the potion ingredients under it. Your money is shown at the top.
**Left-click buys 1, right-click buys 8, shift-click buys 64** (a stack, or fewer for items that stack to less). Nothing can be taken out
of it; a click just buys.

| Item | Price |
| --- | --- |
| Cobweb | $15.00 |
| Name tag | $60.00 |
| Nether wart / blaze powder / glass bottle / brewing stand | $6 / $18 / $3 / $45 |
| Sugar / glistering melon slice / golden carrot | $2 / $14 / $12 |
| Spider eye / fermented spider eye / magma cream | $5 / $9 / $20 |
| Rabbit foot / ghast tear | $40 / $120 |
| Redstone / glowstone dust | $3 / $6 |

* If you can't afford all of what a click asks for, you get what you can pay for and are told. If your inventory can't hold it all, you
  get what fits. Nothing is taken for items you don't get.
* Add, remove or reprice things in `shop.items` in `config.yml` (a `material`, a `price` and a `slot` each; the file lists the slots that
  are free), then `/sell reload`. The title, colours, click amounts and every text are in the `shop:` section too.
* **The shop can't print money.** If an item costs the same as or less than it sells for in `/sell` (for example after you raise
  `price-multiplier`), it is left out and the console says so.
* It follows `settings.worlds`, or `shop.worlds` if you set one.

## How selling works

* The chest has 45 item slots. The bottom row has **Price List**, **SELL** and **Close**.
* The SELL button shows what is inside, what you get, and the biggest lines.
* Closing the chest sells everything inside (`sell-on-close: true`). With `false`, closing gives the items back and only the SELL button sells.
* Only **plain** items sell: a log with a custom name, lore or any special data is refused, so a custom item made from netherite or amethyst
  (like the Abyssal Shotgun or Chorus Dust) can never be sold as the real thing.
* Nothing is lost: if the economy can't pay, the items go back to the player. If the inventory is full, they drop at the player's feet.
* Creative players can't sell (`allow-creative: false`), and `/sell` only works in the worlds listed under `worlds`
  (smp3, smp3_nether, smp3_the_end, underworld, the_depths; `[]` means every world).

## Bulk price

Selling a huge pile of one thing at once pays less per item. With the shipped numbers (`dynamic-pricing:` in `config.yml`):

* The first **64** of an item pay the full price.
* After that the price slides down: every further 64 items take another **10%** off the normal price, until it reaches **40%**. It
  never goes below that.
* Every kind of item is counted by itself, in every slot of the chest together. Diamonds don't change the price of logs, and one player's
  sales don't change another's.
* What you sold **comes back at 8 items a minute** for each kind, so selling in small bits does not get round it: 64 logs sold now and 64
  more a minute later still pay a little less for the second 64. Wait 8 minutes per 64 and every sale pays full price again. It is
  remembered over restarts (`plugins/SellShop/sold.yml`).
* The SELL button shows it before you sell: "Bulk price: 97% of normal" and the normal total.

| Selling one oak log ($1.00) type of item | Pays |
| --- | --- |
| 64 | $64.00 |
| 128 at once | $124.44 |
| 200 at once | $184.78 |
| 2,880 at once (a full chest) | $1,303.44 |
| 64, then 64 straight after | $64.00, then $60.44 |

Change the numbers (`full-price-amount`, `step-size`, `drop-percent-per-step`, `minimum-percent`, `recover-per-minute`) or set
`dynamic-pricing.enabled: false` to turn it off. Prices are always rounded down per item, and an item with a price never pays less than
one cent.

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

To change prices, edit `prices:` in `config.yml` and run `/sell reload`. `settings.price-multiplier` scales every price at once
(`0.5` halves them, `2.0` doubles them). Prices are rounded down to the cent.

## The server's own resources

Custom resources are listed under `custom-items:` in `config.yml`. Each one is recognised by the tag its plugin writes on the item
(`match-key` / `match-value`), so a plain nautilus shell is never Nacre. To add one, copy an entry and set its `material`, `match-key`,
`match-value` and `price`. It then shows up in `/sell list` with the **Server resource** label.

## What the plugin can't do

* The price lines are in the price list (`/sell list`), the sell chest button and `/sell price`. Showing them on every item in everyone's
  inventory would need a packet library such as ProtocolLib, which this plugin deliberately doesn't depend on.

## Building

`mvn package` in `plugin/` makes `target/SellShop.jar`. The rules (prices, click handling, money maths) are plain Java in
`plugin/src/main/java/dev/barrapvp/sellshop/core`, tested by `plugin/core-test/SellHarness.java` (`npm test` runs it). That includes the bulk-price curve, the recovery and the checks on the shipped
`config.yml` (every shop price is above its sell price, every slot is valid and unused).
