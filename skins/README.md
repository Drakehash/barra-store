# Skin art and resource pack

The art for the weapon and armour skins. The `/skin` command lives in the **BarraCosmetics** plugin (see `../cosmetics/README.md`);
this folder is just the pack and the scripts that draw it.

| Skin id | Name | Goes on |
|---|---|---|
| sword_frostbite / sword_inferno / sword_void / sword_dragon | the four sword skins | any sword |
| armor_aqua / armor_crimson / armor_obsidian / armor_royal | the four armour sets | helmet, chestplate, leggings, boots |

`preview.png` shows all of them (item icons, and each armour set on a player model).

## How players get it
BarraCosmetics sends the pack when a player joins. The default link is
`https://raw.githubusercontent.com/Drakehash/barra-store/main/skins/BarraSkins-pack.zip` (the repo must stay public),
and the plugin downloads it once at startup to work out the hash by itself, so there is nothing to paste.

## Changing the art
Everything is drawn by Python scripts in `tools/` (needs Pillow + numpy):

- `swords2.py` - the four 32x32 sword textures
- `icons2.py` - the 32x32 armour icons
- `armor2.py` - the 128x64 armour layers worn on the player (2x vanilla resolution)
- `render3d.py` / `preview.py` - a small renderer that shows the armour on a player body, used to make `preview.png`
- `build_pack.py` - builds `pack/`, `BarraSkins-pack.zip` and prints its SHA-1 (builds are reproducible: same art = same hash)

```
python3 skins/tools/build_pack.py | awk '{print $2}' > skins/BarraSkins-pack.sha1
python3 skins/tools/preview.py skins/preview.png
```
Commit the zip, wait about 5 minutes (GitHub caches raw files), then restart the Minecraft server so the plugin re-reads the hash
(or run `/cosmetics reload`). Players get the new pack the next time they join.

## What is and isn't verified
Pack layout, file sizes and ids are checked by `npm test`. The preview renderer reproduced the flat armour from the first version
exactly, so it is a fair stand-in, but **nobody has seen the new armour in the real game yet** - send a screenshot if anything looks off.
Skins are client-side: players who decline the pack see normal items, and Bedrock players (Geyser) will not see custom skins.
