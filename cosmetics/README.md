# BarraCosmetics - one plugin for everything you sell

Weapon and armour skins, kill effects, trails, chat tags and name styles. Players buy on the store, the store grants
`barracosmetics.<id>`, and the player equips it in game.

## Commands
- `/cosmetics` (or `/cos`) - everything, marked [equipped] / [owned] / [locked]
- `/cosmetics <id>` - equip a kill effect, trail, tag or name style (one per type). Skin ids work here too.
- `/cosmetics off [kill|trail|tag|name]` - unequip one type, or everything with no type
- `/skin <id>` - put a skin on the item you hold. Armour: `/skin <id> worn` skins every piece you are wearing.
- `/skin reset` (or `/skin reset worn`) - take the skin off. `/skin list` shows what you own.
- `/cosmetics reload` - admin: reload config and re-check the resource pack
- `/cosmetics board [size]` - admin: stands the cosmetics poster in front of you as a big picture (size 1-24, default 4 = 4 blocks wide, 8 tall). `/cosmetics board remove` removes the nearest one.
- `/cosmetics broadcast [preview | url <link> | on | off]` - admin: the repeating shop message (see below)
- `/cosmetics debug [player]` - admin: shows which plugins handle chat, what this plugin saw on the last chat message, and a player's equipped tag/style

Ops (`barracosmetics.admin`) can use everything without owning it.

| Type | Ids | What it does |
|---|---|---|
| Weapon skin | sword_frostbite, sword_inferno, sword_void, sword_dragon | New look for any sword (cosmetic only) |
| Armour skin | armor_aqua, armor_crimson, armor_obsidian, armor_royal | New look for helmet, chestplate, leggings, boots |
| Kill effect | lightning_strike, crimson_burst, firework_finale, soul_harvest, void_implosion | Plays at the victim when you kill a player (mobs optional). Lightning and fireworks are harmless. |
| Trail | flame_trail, heart_trail, enchant_glyphs, ender_warp, rainbow_dust | Particles behind you while you move |
| Trail (arrows) | arrow_comet | Your arrows leave a comet streak |
| Chat tag | tag_gg, tag_barracuda, tag_reaper, tag_sweat, tag_legend | Coloured tag before your name in chat |
| Name style | name_aqua, name_sunset, name_gold, name_rainbow | Gradient name in chat |

## Giving cosmetics (admins)

```
/cosmetics give <player> <id | bundle_starter | bundle_legend | all>
/cosmetics take <player> <id | bundle_starter | bundle_legend | all>
/givecosmetic <player> <id>      (same thing, alias /cosgive)
/takecosmetic <player> <id>      (alias /costake)
```

Works from the console too. It runs `lp user <player> permission set barracosmetics.<id> true` (or `unset`), the same
permission the store gives, so LuckPerms must be installed. The player must have joined the server at least once.
`take` also unequips anything they no longer own.

## Chat tags and name styles
For players who have a tag or name style equipped, the plugin draws the chat line itself: `<[Legend] CromHaz> message`
(the name is clickable for `/tell`, like normal chat). Players with nothing equipped are never touched. It runs after every other
plugin on the chat event, so it does not matter how the rest of the server's chat is set up. It only changes how the line looks,
never what is said or who receives it. Config (`plugins/BarraCosmetics/config.yml`, all optional):

```yaml
chat:
  mode: replace              # replace | wrap | off
  format: "<{name}> {message}"
```

- `replace` (default): this plugin writes the line using `format`. `{name}` is the tag plus the styled name. With only a tag, the
  name keeps whatever colour the server already gives it.
- `wrap`: keep another chat plugin's layout (rank prefixes etc.) and only swap the name in it. The name becomes tag + styled name.
  Only works if that plugin uses Paper's chat renderer.
- `off`: do nothing in chat.

If tags still don't show, run `/cosmetics debug`, chat once, then run it again. It lists every plugin listening to chat in the order
they run, and says whether the last message reached this plugin. "cancelled by another plugin" means another plugin is cancelling
chat and sending its own line; that plugin's own chat format is what needs changing.

**Tab list and name tags above heads:** if TAB is installed, TAB draws those and this plugin leaves them alone. Without TAB, the tab list
shows tag and style.

## The cosmetics board (big in-game poster)
`/cosmetics board 5` places a picture of every cosmetic, its price and how to equip it, 5 blocks wide and 10 tall, a few blocks in
front of you, facing you. It is a display entity using the pack's `barra:poster` model, so it needs the skins resource pack
(players without it, and Bedrock players, see a blank sheet of paper). It reads correctly from both sides. Stand where you want it
and look the way you want it to face. Walk up close to read the small text; make it bigger for a bigger crowd.
If it looks backwards or off, `/cosmetics board remove` and place it again.

To change prices or items: edit `catalog.json`, run `python3 skins/tools/build_pack.py` (redraws the poster and the pack), commit,
then put the new pack where players download it and update the hash. The poster itself is drawn by `skins/tools/poster.py`.

## Shop broadcast (repeating chat message with a clickable link)
Every 10 minutes everyone online gets a short message with a clickable link to the shop:

```
BarraPVP Cosmetics
Weapon and armour skins, kill effects, trails, chat tags and name styles.
[ Click here to open the shop ]      <- opens the shop in their browser
```
Nothing is sent until you give it the shop address. In game: `/cosmetics broadcast url https://your-shop-address` (saves it and starts the timer).
`/cosmetics broadcast` shows you a preview that only you see, `/cosmetics broadcast off` / `on` pauses it. The wording, link text and
`interval-minutes` are in the `broadcast:` section of `config.yml` (`&` colour codes work); `/cosmetics reload` applies edits.
It skips the send when nobody is online. Only http(s) links are accepted.

## Install
1. GitHub -> Actions -> latest run -> artifact **BarraCosmetics** -> unzip -> put `BarraCosmetics.jar` in `plugins/`.
2. If you had the separate **BarraSkins** plugin, delete `BarraSkins.jar` (and the `plugins/BarraSkins` folder). This plugin replaces it,
   and skins already applied to items keep working and can still be reset.
3. Restart. Needs Java 21. The skins resource pack is sent to players on join automatically (see `config.yml`).
   If you set a pack in Akliz's server.properties yourself, set `resource-pack.enabled: false` here.

## Test it
`/lp user YourName permission set barracosmetics.flame_trail true`, then `/cosmetics flame_trail` and walk around.
For a skin: `/lp user YourName permission set barracosmetics.sword_void true`, hold a sword, `/skin sword_void`.

## What is and isn't verified
Tested here: catalogue, equip/unequip/ownership rules, gradient maths, how tags and styled names are built, chat format parsing, the skin apply/reset/worn logic (against stand-ins for the
Bukkit API), pack hash helpers, and that every store cosmetic is handled by exactly one part. GitHub Actions compiles it against the real Paper API.
**Not run on a live server**: how each particle effect looks and feels is untested, so expect to tune counts. Trails are drawn every
3 ticks (`trail-interval-ticks`). Putting a skin on armour replaces the item's equippable component (slot + look); the equip sound may
become the generic one, and `/skin reset` restores it.
