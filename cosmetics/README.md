# BarraCosmetics – kill effects, trails, chat tags, name styles

Players buy on the store → the store grants `barracosmetics.<id>` → the player equips it with `/cosmetics`.

- `/cosmetics` or `/cosmetics list` – everything, marked [equipped] / [owned] / [locked]
- `/cosmetics <id>` – equip (one per type: kill effect, trail, tag, name)
- `/cosmetics off [kill|trail|tag|name]` – unequip one type, or everything with no type
- Aliases: `/cos`. Ops (`barracosmetics.admin`) can use everything.

| Type | Ids | What it does |
|---|---|---|
| Kill effect | lightning_strike, crimson_burst, firework_finale, soul_harvest, void_implosion | Plays at the victim when you kill a player (mobs optional in config). Lightning and fireworks are harmless. |
| Trail | flame_trail, heart_trail, enchant_glyphs, ender_warp, rainbow_dust | Particles behind you while you move. |
| Trail (arrows) | arrow_comet | Your arrows leave a comet streak. |
| Chat tag | tag_gg, tag_barracuda, tag_reaper, tag_sweat, tag_legend | Coloured tag before your name in chat and tab. |
| Name style | name_aqua, name_sunset, name_gold, name_rainbow | Gradient name in chat and tab. |

Tags and names work through the player's display name, so they show up in the default chat format. A chat plugin that
ignores display names (some prefix plugins) may not show them.

## Install
GitHub → Actions → latest run → artifact **BarraCosmetics** → unzip → put `BarraCosmetics.jar` in `plugins/`, restart. Needs Java 21.
Selections are saved in `plugins/BarraCosmetics/players.yml`.

## Test it
`/lp user YourName permission set barracosmetics.flame_trail true`, then `/cosmetics flame_trail` and walk around.

## What is and isn't verified
Tested here: catalogue, equip/unequip/ownership rules, gradient maths, and that every store cosmetic is handled by exactly one plugin.
Compiled against real Paper by GitHub Actions. **Not run on a live server**: how each particle effect looks and feels is untested,
so expect to tune particle counts. Trails are drawn every 3 ticks (config `trail-interval-ticks`).
