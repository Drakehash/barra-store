# Gamble 1.0.0

Blackjack, poker, coin flip and Russian roulette between two players, for server money. Stand near another player, type
`/gamble request <game> <player>`, and when they accept you both play at a table window with cards, chips, a spinning coin or a revolver.
Drink and drugs from **The Depths** make your hands slip, your eyes swim and your time short.

Paper 1.21.x, Java 21. Needs **Vault** and an economy plugin. **TheDepths** is optional (see "Drink and drugs").

## Install

1. Put `Gamble.jar` in `plugins/`. Vault and your economy plugin must be there too.
2. For drink and drugs to count, update **TheDepths** to 1.1.0 (it has the method Gamble reads). Without it, Gamble falls back to nausea and
   blindness potion effects and says so once in the console.
3. Optional: the resource pack (`Gamble_ResourcePack.zip`, or the combined Aklinz pack that already has it) turns the cards, chips, coin and
   revolver into pictures. Without it everything is a plain item that still tells you what it is. See "Pictures" for sending it to players.
4. Start the server. `plugins/Gamble/config.yml` is made. `/gamble reload` applies changes.

## Commands

| Command | What it does |
|---|---|
| `/gamble request <game> <player> [amount]` | Ask a player within 10 blocks. No amount: pick chips in a window. Games: `blackjack`, `coinflip`, `poker`, `roulette` |
| `/gamble accept [player]` / `decline [player]` | Say yes or no. Clickable in the request message |
| `/gamble cancel` | Take your request back |
| `/gamble leave` | Walk away from the table (see each game for what that costs) |
| `/gamble resume` | Open the table window again if you closed it |
| `/gamble models [on\|off\|auto]` | Pictures from the resource pack or plain items, for you only |
| `/gamble reload` | Reload `config.yml` (permission `gamble.admin`, default op) |

Aliases: `/gam`, `/bet`. Permission `gamble.play` (default everybody) is needed by both players. Amounts take `500`, `1500`, `1.5k`, `2m`.

## How a game starts, and the money

* A request lasts 30 seconds. The other player must be in the same world, within `request-distance` blocks, alive, not in a game, and not too drunk or high.
* When they accept, **both stakes are taken at once** through Vault and kept in `plugins/Gamble/ledger.txt` until the game is over. If the second
  player cannot pay, the first is paid back at once. A player with exactly the stake can play; one cent short cannot.
* Winners are paid from the held stakes. A payment is written down as owed **before** it is made and crossed off only after the economy confirms it.
  If the economy refuses or is gone, the money stays owed and is tried again every 30 seconds, when the player joins, and when the server starts. The
  player is told once ("the bank could not pay you...") and again when it arrives. After a crash or restart, held stakes are paid back.
* `settings.tax-percent` (0 to 50, default 0) takes a share of the pot from the winner. A push pays no tax. In poker the tax is never more than the
  winner's profit.
* Every game's start and result is written to the console (`log-games`).

## The games

All four are player against player. There is no house and no dealer: the money you win is the other player's stake.

**Blackjack.** Two cards each: you see your own cards and only the **first** card of your opponent's. A coin toss
decides who acts first. Hit or Stand. Closest to 21 without going over wins; a tie or both busting is a push (both stakes back). A natural 21
(ace and a ten-value card) beats any other 21 and ends the hand at once. Leaving before the last card is down forfeits the pot; once the last card
is down the cards decide the winner, whoever leaves.

**Coin flip.** The player who was asked calls heads or tails, the coin spins, the server flips it fairly. Leaving before the call gives both stakes back;
after the call the result stands.

**Poker.** Heads-up Texas hold'em as a match: both buy in for the stake as chips (one chip is one cent), big blind = stake / 20 (at least 2), the button
switches each hand. Fold, check, call, or raise (minimum, half pot, pot, all-in). The match ends when one player has all the chips or after 8 hands
(`max-hands`); whatever chips you have at the end are paid to you. Leaving cashes out your remaining chips and your opponent takes the rest.

**Russian roulette.** A six-chamber revolver with one bullet (`bullets`, 1 to 5). The players take turns pulling the trigger on themselves. With one
bullet the odds are exactly fifty-fifty whoever starts; with more bullets who starts is decided by chance. The loser's stake goes to the winner.
By default the shot **does not kill**: the loser takes `shot-damage` (8.0, never lethal) and is blinded, sickened and slowed for a moment.
Set `lethal: true` for a real death (they lose their items as usual: your call as the server owner). Leaving the table mid-game is a forfeit.

Each turn has a time limit (blackjack 30 s, coin 15 s, poker 45 s, roulette 20 s). When it runs out: blackjack stands, poker checks (or folds when there is a bet to call), the coin is called at random, and in roulette the trigger is pulled for you.

## Drink and drugs (TheDepths)

TheDepths 1.1.0 has a method other plugins can call: `TheDepths.intoxication(Player)`, which gives six levels: alcohol, cocaine, Glow Spore, Soul Smoke,
Chorus Dust, Siren's Kelp. 1.0 is one fresh dose. Every drink adds to alcohol (a Bottle of Rum is 1.1, a Hearth Ale 0.7) and alcohol halves every two and a
half minutes. Being washed up after the sea took you counts as three drinks.

Gamble turns those levels into three effects, each from 0 to 1:

| Effect | What it does | Worst for |
|---|---|---|
| Clumsy | Blackjack: your click lands on the other button (Hit instead of Stand, or the reverse). Poker: it lands on the button next to the one you meant (a fold instead of a check, a different raise size). Up to `max-fumble-chance` (35%) per click | alcohol, Soul Smoke, Chorus Dust |
| Blurry | A card on **your** screen may show a different rank (one to three away) and sometimes the other suit of the same colour, up to `max-misread-chance` (60%) per card. The game always uses the real cards | Glow Spore, Siren's Kelp, alcohol |
| Rushed | Your time to act in every game shrinks by up to `max-time-loss` (65%), never under `min-seconds` (8) | cocaine, Soul Smoke, Chorus Dust |

Somebody whose combined state reaches `refuse-score` (1.8) is not dealt in at all, and nobody can ask them. The table window tells you how you are
doing (sober, a little off, impaired, very impaired, barely upright) and what is in your blood, so you know why your hands are slipping.
Set `impairment.enabled: false` to turn all of this off.

## Pictures (resource pack)

`Gamble_ResourcePack.zip` holds 70 pictures in the `gamble` namespace: 52 cards (`card_<rank>_<suit>`, ranks 2 to 14, suits clubs 0, diamonds 1,
hearts 2, spades 3), `card_back`, `card_slot`, chips `chip_0` to `chip_6`, `coin_heads`, `coin_tails`, `coin_edge`, `revolver`, `chamber_closed`,
`chamber_hammer`, `chamber_empty`, `chamber_bang`, `dealer_button`. `visuals.custom-models`: `auto` (default) shows the pictures to a player whose
client reported loading a pack from the server, `true` always, `false` never. Players can override it for themselves with `/gamble models`.
Without the pack: suit = colour of the dye item, rank = the number on the stack, face-down = paper.

To send the pack to players, put `Aklinz_ResourcePack_Combined_Gamble_2026-12-23.zip` (your last combined pack plus these pictures) where it has a direct
download link, then set `resource-pack=<that link>` and `resource-pack-sha1=5a44b6fe7b2c8b4dd0a25a2af5dc4c5dca018d08` in `server.properties` and restart.
(`Gamble_ResourcePack.zip` on its own has SHA-1 `3794cb050fd34a3e805fef49a77c3b97515909b6`.) `pack/make_pack.py <folder>` draws all the pictures again (Python 3, Pillow and the DejaVu fonts, whose paths are at the top of the file) and
`pack/build_packs.py` zips them, so the art can be changed.

## Config

Everything is in `config.yml`, with every text in MiniMessage. The main settings:

* `settings`: `worlds` (empty = everywhere), `request-distance`, `request-seconds`, `tax-percent`, `log-games`.
* `games.<game>`: `enabled`, `name`, `min-stake`, `max-stake`, `turn-seconds`; poker has `blind-divisor`, `max-hands`, `pause-seconds`; roulette has
  `bullets`, `lethal`, `shot-damage`.
* `impairment`, `visuals` (`custom-models`, `deal-ticks`, `chips`), `gui` and `messages` (every word the players see).

A number that is not a number, or out of range, is replaced by the default or the nearest allowed value, and a line `config.yml: ...` is written to the
console. `/gamble reload` tells you how many problems it found.

## For plugin authors

`TheDepths` (public class) has `public double[] intoxication(Player)`: six numbers, never null, each from 0 to 6, in the order alcohol, cocaine, Glow Spore,
Soul Smoke, Chorus Dust, Siren's Kelp. Read it by reflection so your plugin works without TheDepths.

## What was tested

* **The rules** (cards, hands, blackjack, hold'em, roulette, the money ledger, the drink-and-drug maths) are plain Java, checked with 2.7 million
  hand-made and generated cases (`plugin/core-test`, no Minecraft needed).
* **The whole plugin** runs in a simulated Paper server (players, clicks, inventories, the clock in virtual time, a Vault economy that can refuse or
  fail) on the 1.21.4 and 1.21.11 APIs: 156 scenarios, 3,859 checks, covering every game, every way to leave, money that goes wrong, reloads, bad
  config values, and drink and drugs. The finished `Gamble.jar` itself was run through the same scenarios, and they were repeated with 80 different sets of
  player ids.
* **A random-player stress test** (bots that press anything, quit, die, disconnect, make the bank fail and crash the server) played about 9,000 games over
  720,000 random actions, and after every single action checked that not one cent had appeared or vanished and that nothing could be carried out of a table window.
* **Planted bugs** (123 of them, one at a time: a winner paid the wrong way round, a timeout that always picks heads, a stake that is not taken back...)
  were used to find tests that were too weak, and every gap found was closed. All 123 are caught now, except two that change nothing anyone could see (each
  is a second copy of a check that is made twice on purpose).

It has **not** been run on a real server: please try each game with two accounts before you open it to everybody.

## Build

`mvn -B -f plugin/pom.xml package` makes `plugin/target/Gamble.jar`. The pure rules are in `plugin/src/main/java/dev/barrapvp/gamble/core` and are
checked by `plugin/core-test/GambleHarness.java` (no Minecraft needed).
