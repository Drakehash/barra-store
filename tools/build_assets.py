"""Generates catalog.json and the pixel-art item icons.
Edit the CATALOG below, then run:  python3 tools/build_assets.py
"""
import json, os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# palette: (dark, mid, light, accent)
PAL = {
    "yellow": ((140, 100, 10), (245, 200, 40), (255, 240, 150), (255, 255, 255)),
    "red":    ((110, 14, 24), (214, 40, 52), (255, 120, 120), (255, 200, 200)),
    "orange": ((130, 50, 10), (245, 130, 30), (255, 200, 90), (255, 240, 170)),
    "cyan":   ((14, 90, 110), (40, 190, 214), (150, 240, 250), (230, 255, 255)),
    "purple": ((60, 20, 110), (140, 70, 220), (200, 150, 255), (240, 220, 255)),
    "pink":   ((150, 30, 80), (255, 90, 160), (255, 170, 210), (255, 225, 240)),
    "green":  ((20, 90, 40), (60, 200, 90), (150, 250, 170), (225, 255, 230)),
    "blue":   ((20, 50, 140), (60, 120, 240), (140, 190, 255), (225, 240, 255)),
    "gold":   ((140, 90, 10), (240, 180, 44), (255, 226, 120), (255, 250, 210)),
    "grey":   ((40, 44, 56), (110, 116, 134), (190, 196, 212), (240, 244, 252)),
    "ice":    ((30, 90, 130), (110, 200, 240), (200, 245, 255), (255, 255, 255)),
    "dark":   ((16, 12, 30), (52, 36, 90), (110, 80, 180), (190, 150, 255)),
    "rainbow": ((120, 30, 140), (255, 120, 40), (120, 230, 120), (120, 200, 255)),
}

# id, name, category, price(USD), rarity, blurb, icon shape, palette
CATALOG = [
 # --- Kill effects
 ("lightning_strike", "Lightning Strike", "kill", 3.99, "rare", "A harmless bolt of lightning marks every kill.", "burst", "yellow"),
 ("crimson_burst", "Crimson Burst", "kill", 2.99, "uncommon", "Your victim explodes into a cloud of red dust.", "burst", "red"),
 ("firework_finale", "Firework Finale", "kill", 3.99, "rare", "Colourful fireworks pop over every fallen enemy.", "burst", "orange"),
 ("soul_harvest", "Soul Harvest", "kill", 4.99, "epic", "Souls rise from your victims and drift away.", "burst", "cyan"),
 ("void_implosion", "Void Implosion", "kill", 6.99, "legendary", "A swirl of void energy collapses on each kill.", "burst", "purple"),
 # --- Trails
 ("flame_trail", "Flame Trail", "trail", 2.99, "uncommon", "Leave a trail of fire sparks behind you.", "trail", "orange"),
 ("heart_trail", "Heart Trail", "trail", 1.99, "common", "Little hearts follow every step.", "trail", "pink"),
 ("enchant_glyphs", "Enchant Glyphs", "trail", 2.99, "uncommon", "Ancient glyphs swirl around your feet.", "trail", "blue"),
 ("arrow_comet", "Arrow Comet", "trail", 3.99, "rare", "Your arrows streak through the air like comets.", "trail", "cyan"),
 ("ender_warp", "Ender Warp", "trail", 5.99, "epic", "Purple portal particles trail behind you.", "trail", "purple"),
 ("rainbow_dust", "Rainbow Dust", "trail", 4.99, "epic", "A shimmering rainbow follows you everywhere.", "trail", "rainbow"),
 # --- Chat tags
 ("tag_gg", "[GG] Tag", "tag", 0.99, "common", "Show good sportsmanship next to your name.", "tag", "green"),
 ("tag_barracuda", "[Barracuda] Tag", "tag", 1.99, "common", "The server's own fish, right in chat.", "tag", "blue"),
 ("tag_reaper", "[Reaper] Tag", "tag", 2.99, "uncommon", "For players who never leave survivors.", "tag", "red"),
 ("tag_sweat", "[Sweat] Tag", "tag", 2.99, "uncommon", "Proudly try-hard.", "tag", "yellow"),
 ("tag_legend", "[Legend] Tag", "tag", 4.99, "epic", "A golden tag that stands out in every chat.", "tag", "gold"),
 # --- Name styles
 ("name_aqua", "Aqua Gradient Name", "name", 2.99, "uncommon", "Your name fades from aqua to blue.", "name", "cyan"),
 ("name_sunset", "Sunset Gradient Name", "name", 3.99, "rare", "Orange to pink, like a Barra sunset.", "name", "orange"),
 ("name_gold", "Gold Shimmer Name", "name", 4.99, "epic", "A shining gold name in chat and tab.", "name", "gold"),
 ("name_rainbow", "Rainbow Name", "name", 5.99, "epic", "Every letter a different colour.", "name", "rainbow"),
 # --- Weapon skins
 ("sword_frostbite", "Frostbite Sword", "weapon", 3.99, "rare", "Icy blue skin for your sword. Cosmetic only.", "sword", "ice"),
 ("sword_inferno", "Inferno Blade", "weapon", 3.99, "rare", "Molten red and orange blade skin.", "sword", "orange"),
 ("sword_void", "Void Edge", "weapon", 5.99, "epic", "A dark blade crackling with purple energy.", "sword", "purple"),
 ("sword_dragon", "Golden Dragon Blade", "weapon", 7.99, "legendary", "Our rarest weapon skin. Pure gold.", "sword", "gold"),
 # --- Armour skins
 ("armor_aqua", "Aqua Plate", "armor", 5.99, "rare", "Ocean-blue armour skin. Cosmetic only.", "chest", "cyan"),
 ("armor_crimson", "Crimson Guard", "armor", 5.99, "rare", "Blood-red plate armour skin.", "chest", "red"),
 ("armor_obsidian", "Obsidian Plate", "armor", 6.99, "epic", "Dark purple armour that glows faintly.", "chest", "dark"),
 ("armor_royal", "Royal Gold", "armor", 9.99, "legendary", "A full gold armour skin fit for a king.", "chest", "gold"),
]

BUNDLES = [
 ("bundle_starter", "Starter Bundle", 6.99, "rare",
  "Lightning Strike, Flame Trail and the [Barracuda] tag.", "gift", "blue",
  ["lightning_strike", "flame_trail", "tag_barracuda"]),
 ("bundle_legend", "Legend Bundle", 19.99, "legendary",
  "Void Implosion, Ender Warp, [Legend] tag and the Golden Dragon Blade.", "gift", "gold",
  ["void_implosion", "ender_warp", "tag_legend", "sword_dragon"]),
]

CATEGORIES = [
 {"id": "bundle", "name": "Bundles"},
 {"id": "kill", "name": "Kill Effects"},
 {"id": "trail", "name": "Trails"},
 {"id": "tag", "name": "Chat Tags"},
 {"id": "name", "name": "Name Styles"},
 {"id": "weapon", "name": "Weapon Skins"},
 {"id": "armor", "name": "Armour Skins"},
]

# What the Minecraft server runs when an item is bought. {player} is the buyer.
# Each item grants one permission your cosmetics plugins check. Change freely.
def commands_for(item_id):
    return [f"lp user {{player}} permission set barracosmetics.{item_id} true"]

# ------------------------------------------------------------------ icons
S = 16
def new(): return Image.new("RGBA", (S, S), (0, 0, 0, 0))
def px(d, pts, c):
    for p in pts: d.point(p, fill=c)

def icon_sword(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    for i in range(3, 13):                       # blade along the diagonal
        x, y = 1 + i, 14 - i
        px(d, [(x, y)], md); px(d, [(x - 1, y)], dk); px(d, [(x, y - 1)], lt)
    px(d, [(13, 2), (14, 1), (14, 2), (13, 1)], lt); px(d, [(14, 1)], ac)
    px(d, [(2, 10), (3, 11), (4, 12), (5, 11), (3, 9), (4, 10), (1, 9), (4, 13), (5, 12)], (236, 178, 44))
    px(d, [(3, 11), (4, 10)], (255, 226, 120))
    px(d, [(2, 12), (1, 13)], (120, 78, 40)); px(d, [(1, 14), (0, 15)], (84, 52, 26))
    return im

def icon_chest(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    d.rectangle([3, 3, 12, 14], fill=md)
    d.rectangle([0, 2, 4, 7], fill=md); d.rectangle([11, 2, 15, 7], fill=md)  # shoulders
    d.rectangle([5, 2, 10, 3], fill=(12, 10, 20, 0))                           # neck notch
    d.rectangle([3, 3, 4, 14], fill=lt); d.rectangle([11, 3, 12, 14], fill=dk)
    d.rectangle([3, 13, 12, 14], fill=dk)
    d.rectangle([7, 5, 8, 12], fill=ac)                                        # trim
    d.rectangle([5, 8, 10, 9], fill=ac)
    d.rectangle([0, 2, 1, 7], fill=lt); d.rectangle([14, 2, 15, 7], fill=dk)
    d.rectangle([0, 7, 4, 7], fill=dk); d.rectangle([11, 7, 15, 7], fill=dk)
    return im

def icon_burst(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    c = 8
    for dx, dy in [(0, -1), (0, 1), (-1, 0), (1, 0), (-1, -1), (1, -1), (-1, 1), (1, 1)]:
        for r in range(3, 8):
            col = lt if r < 5 else (md if r < 7 else dk)
            if dx and dy and r > 5: continue
            x, y = c + dx * r, c + dy * r
            if 0 <= x < S and 0 <= y < S: d.point((x, y), fill=col)
    d.rectangle([6, 6, 9, 9], fill=md); d.rectangle([7, 7, 8, 8], fill=ac)
    d.point((6, 6), fill=lt); d.point((9, 9), fill=dk)
    return im

def icon_trail(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    cols = [lt, md, dk] if p != "rainbow" else [(255, 90, 90), (255, 200, 60), (90, 220, 120), (90, 160, 255)]
    pts = [(12, 4), (10, 6), (8, 8), (6, 10), (4, 12), (2, 14)]
    for i, (x, y) in enumerate(pts):
        s = max(0, 3 - i // 2)
        col = cols[min(i // 2 if p != "rainbow" else i % 4, len(cols) - 1)]
        d.rectangle([x - s // 2, y - s // 2, x - s // 2 + s, y - s // 2 + s], fill=col)
    d.rectangle([11, 3, 14, 6], fill=md if p != "rainbow" else (255, 200, 60))
    d.rectangle([12, 4, 13, 5], fill=ac); d.point((11, 3), fill=lt)
    px(d, [(2, 6), (5, 3), (14, 10), (9, 13)], lt if p != "rainbow" else (255, 255, 255))
    return im

def icon_tag(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    d.rectangle([2, 4, 13, 11], fill=md)
    d.rectangle([2, 4, 13, 5], fill=lt); d.rectangle([2, 11, 13, 11], fill=dk)
    d.rectangle([1, 5, 1, 10], fill=dk); d.rectangle([14, 5, 14, 10], fill=dk)
    d.rectangle([2, 3, 13, 3], fill=dk); d.rectangle([2, 12, 13, 12], fill=dk)
    for x in (4, 7, 10): d.rectangle([x, 7, x + 1, 9], fill=ac)               # "text"
    return im

LETTERS = {  # tiny 5x7 glyphs
 "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
 "a": ["00000", "00000", "01110", "00001", "01111", "10001", "01111"],
}
def icon_name(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    grads = [lt, md, dk] if p != "rainbow" else [(255, 90, 90), (255, 200, 60), (90, 220, 120), (90, 160, 255)]
    def glyph(ch, ox, oy):
        for ry, row in enumerate(LETTERS[ch]):
            for rx, v in enumerate(row):
                if v == "1":
                    col = grads[min((rx + ry) * len(grads) // 12, len(grads) - 1)]
                    d.point((ox + rx, oy + ry), fill=col)
    glyph("A", 0, 4); glyph("a", 8, 4)
    d.rectangle([1, 12, 14, 13], fill=dk if p != "rainbow" else (90, 160, 255))
    d.rectangle([1, 12, 7, 12], fill=lt if p != "rainbow" else (255, 200, 60))
    return im

def icon_gift(p):
    dk, md, lt, ac = PAL[p]
    im = new(); d = ImageDraw.Draw(im)
    d.rectangle([2, 7, 13, 14], fill=md); d.rectangle([1, 5, 14, 8], fill=lt)
    d.rectangle([2, 13, 13, 14], fill=dk); d.rectangle([13, 7, 13, 14], fill=dk)
    d.rectangle([7, 5, 8, 14], fill=(236, 70, 70)); d.rectangle([1, 6, 14, 6], fill=(236, 70, 70))
    d.rectangle([4, 2, 7, 4], fill=(236, 70, 70)); d.rectangle([8, 2, 11, 4], fill=(236, 70, 70))
    d.rectangle([5, 3, 6, 3], fill=(12, 10, 20, 0)); d.rectangle([9, 3, 10, 3], fill=(12, 10, 20, 0))
    d.rectangle([7, 4, 8, 4], fill=(255, 120, 120))
    return im

SHAPES = dict(sword=icon_sword, chest=icon_chest, burst=icon_burst, trail=icon_trail,
              tag=icon_tag, name=icon_name, gift=icon_gift)

def save_icon(item_id, shape, pal):
    im = SHAPES[shape](pal)
    # 1px dark outline
    a = im.split()[3]
    from PIL import ImageFilter
    big = a.resize((S, S)).filter(ImageFilter.MaxFilter(3))
    out = Image.new("RGBA", (S, S), (10, 8, 18, 255)); out.putalpha(big)
    out.alpha_composite(im)
    out.resize((128, 128), Image.NEAREST).save(f"{ROOT}/public/icons/{item_id}.png")

# icon library: every shape in every colour, for the admin "add item" picker
os.makedirs(f"{ROOT}/public/icons/lib", exist_ok=True)
for shape in SHAPES:
    for pal in PAL:
        im = SHAPES[shape](pal)
        from PIL import ImageFilter as _IF
        big = im.split()[3].filter(_IF.MaxFilter(3))
        out = Image.new("RGBA", (S, S), (10, 8, 18, 255)); out.putalpha(big); out.alpha_composite(im)
        out.resize((128, 128), Image.NEAREST).save(f"{ROOT}/public/icons/lib/{shape}_{pal}.png")
json.dump({"shapes": list(SHAPES), "palettes": list(PAL)}, open(f"{ROOT}/public/icons/lib/index.json", "w"))

# ------------------------------------------------------------------ write
items = []
for (i, n, cat, price, rar, blurb, shape, pal) in CATALOG:
    items.append({"id": i, "name": n, "category": cat, "price": price, "rarity": rar,
                  "description": blurb, "icon": f"icons/{i}.png", "enabled": True,
                  "commands": commands_for(i)})
    save_icon(i, shape, pal)
for (i, n, price, rar, blurb, shape, pal, includes) in BUNDLES:
    cmds = []
    for inc in includes: cmds += commands_for(inc)
    total = sum(c[3] for c in CATALOG if c[0] in includes)
    items.append({"id": i, "name": n, "category": "bundle", "price": price, "rarity": rar,
                  "description": blurb, "icon": f"icons/{i}.png", "enabled": True, "includes": includes, "commands": []})
    save_icon(i, shape, pal)

catalog = {
    "brand": "BarraPVP", "currency": "usd",
    "categories": CATEGORIES, "items": items,
}
json.dump(catalog, open(f"{ROOT}/catalog.json", "w"), indent=2)
byid = {it["id"]: it for it in items}
def pub(it):
    d = {k: v for k, v in it.items() if k != "commands"}
    if it.get("includes"): d["value"] = round(sum(byid[x]["price"] for x in it["includes"]), 2)
    return d
public = dict(catalog, items=[pub(it) for it in items])
json.dump(public, open(f"{ROOT}/public/catalog.public.json", "w"))
print(len(items), "items,", len(os.listdir(f"{ROOT}/public/icons")), "icons")
