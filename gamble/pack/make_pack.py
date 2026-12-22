#!/usr/bin/env python3
"""Draws every picture the Gamble plugin uses (cards, chips, coin, revolver, dealer button) and writes the resource pack.
Everything is drawn 8 times too big and shrunk, so edges are smooth. usage: make_pack.py <output folder>"""
import json, math, os, shutil, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

S, K = 32, 8                      # final size, drawing scale
BOLD = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
SERIF = '/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf'
CONDENSED = '/usr/share/fonts/truetype/dejavu/DejaVuSansCondensed-Bold.ttf'

def canvas():
    return Image.new('RGBA', (S * K, S * K), (0, 0, 0, 0))

def fin(img):
    return img.resize((S, S), Image.LANCZOS)

def px(v):
    return v * K

def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))

def rrect(d, box, r, fill=None, outline=None, width=1):
    x0, y0, x1, y1 = box
    d.rounded_rectangle((px(x0), px(y0), px(x1), px(y1)), radius=px(r), fill=fill, outline=outline, width=int(px(width)))

def circle(d, cx, cy, r, fill=None, outline=None, width=1):
    d.ellipse((px(cx - r), px(cy - r), px(cx + r), px(cy + r)), fill=fill, outline=outline, width=int(px(width)))

def poly(d, pts, fill=None, outline=None):
    d.polygon([(px(x), px(y)) for x, y in pts], fill=fill, outline=outline)

def font(path, size_px):
    return ImageFont.truetype(path, int(px(size_px)))

def text_c(d, cx, cy, s, f, fill):
    d.text((px(cx), px(cy)), s, font=f, fill=fill, anchor='mm')

def shadow(img, strength=90, blur=1.2, dx=0.8, dy=1.0):
    """A soft drop shadow under whatever is drawn."""
    a = img.split()[3]
    sh = Image.new('RGBA', img.size, (0, 0, 0, 0))
    sh.putalpha(a.point(lambda v: int(v * strength / 255)))
    sh = sh.filter(ImageFilter.GaussianBlur(px(blur)))
    out = Image.new('RGBA', img.size, (0, 0, 0, 0))
    out.alpha_composite(sh, (int(px(dx)), int(px(dy))))
    out.alpha_composite(img)
    return out

# ------------------------------------------------------------------ suits

RED = (196, 24, 40)
BLACK = (22, 24, 30)
SUIT_COLOR = [BLACK, RED, RED, BLACK]          # clubs, diamonds, hearts, spades (the plugin's order)
SUIT_NAME = ['clubs', 'diamonds', 'hearts', 'spades']

def pip(d, suit, cx, cy, s, col, flip=False):
    """One suit sign about s pixels tall, centred on (cx, cy)."""
    u = s / 2.0
    def Y(y):
        return cy - y * u if flip else cy + y * u
    if suit == 1:                                           # diamond
        poly(d, [(cx, Y(-1.0)), (cx + 0.72 * u, cy), (cx, Y(1.0)), (cx - 0.72 * u, cy)], fill=col)
    elif suit == 2:                                         # heart
        r = 0.52 * u
        circle(d, cx - 0.5 * u, Y(-0.35), r, fill=col)
        circle(d, cx + 0.5 * u, Y(-0.35), r, fill=col)
        poly(d, [(cx - 1.0 * u, Y(-0.18)), (cx + 1.0 * u, Y(-0.18)), (cx, Y(1.0))], fill=col)
    elif suit == 3:                                         # spade
        r = 0.52 * u
        circle(d, cx - 0.5 * u, Y(0.12), r, fill=col)
        circle(d, cx + 0.5 * u, Y(0.12), r, fill=col)
        poly(d, [(cx - 1.0 * u, Y(0.0)), (cx + 1.0 * u, Y(0.0)), (cx, Y(-1.0))], fill=col)
        poly(d, [(cx, Y(0.3)), (cx - 0.42 * u, Y(1.0)), (cx + 0.42 * u, Y(1.0))], fill=col)
    else:                                                   # club
        r = 0.46 * u
        circle(d, cx, Y(-0.5), r, fill=col)
        circle(d, cx - 0.52 * u, Y(0.18), r, fill=col)
        circle(d, cx + 0.52 * u, Y(0.18), r, fill=col)
        poly(d, [(cx, Y(-0.1)), (cx - 0.4 * u, Y(1.0)), (cx + 0.4 * u, Y(1.0))], fill=col)

# ------------------------------------------------------------------ cards

CARD = (5.0, 1.0, 27.0, 31.0)      # x0, y0, x1, y1 of the card on the 32 x 32 picture
PAPER = (251, 249, 242)
EDGE = (36, 38, 48)

def card_base(d, fill=PAPER):
    rrect(d, CARD, 2.6, fill=EDGE)
    rrect(d, (CARD[0] + 0.7, CARD[1] + 0.7, CARD[2] - 0.7, CARD[3] - 0.7), 2.1, fill=fill)

RANK_LABEL = {11: 'J', 12: 'Q', 13: 'K', 14: 'A'}
GOLD_ORN = (222, 170, 34)

def crown(d, cx, cy, w, h, col):
    poly(d, [(cx - w / 2, cy + h / 2), (cx - w / 2, cy - h / 2), (cx - w / 4, cy), (cx, cy - h / 2), (cx + w / 4, cy), (cx + w / 2, cy - h / 2), (cx + w / 2, cy + h / 2)], fill=col)

def card_face(rank, suit):
    """A 'jumbo index' card: the rank and a small suit sign top left, one big suit sign lower right.
    Cards are only a few dozen pixels big in an inventory, so every sign has to be big enough to read at a glance."""
    img = canvas()
    d = ImageDraw.Draw(img)
    card_base(d)
    col = SUIT_COLOR[suit]
    label = RANK_LABEL.get(rank, str(rank))
    if len(label) == 2:
        text_c(d, 12.3, 8.4, label, font(CONDENSED, 9.4), col)
    else:
        text_c(d, 11.0, 8.4, label, font(BOLD, 12.6), col)
    pip(d, suit, 10.4, 17.4, 4.8, col)
    if 11 <= rank <= 13:                                      # the court cards get a gold ornament above the big sign
        if rank == 13:                                        # king: a crown
            crown(d, 20.6, 8.2, 7.2, 4.2, GOLD_ORN)
        elif rank == 12:                                      # queen: a round coronet
            d.pieslice((px(17.0), px(5.2), px(24.2), px(12.4)), 180, 360, fill=GOLD_ORN)
            rrect(d, (17.0, 9.0, 24.2, 10.6), 0.5, fill=GOLD_ORN)
            circle(d, 20.6, 4.8, 1.0, fill=GOLD_ORN)
        else:                                                 # jack: a sparkle
            poly(d, [(20.6, 4.4), (21.6, 7.6), (24.4, 8.4), (21.6, 9.2), (20.6, 12.4), (19.6, 9.2), (16.8, 8.4), (19.6, 7.6)], fill=GOLD_ORN)
    pip(d, suit, 19.2, 22.0, 11.0 if rank != 14 else 13.0, col)
    return fin(shadow(img, 70, 0.7, 0.4, 0.7))

def card_back():
    img = canvas()
    d = ImageDraw.Draw(img)
    card_base(d, fill=(246, 242, 232))
    x0, y0, x1, y1 = CARD[0] + 1.8, CARD[1] + 1.8, CARD[2] - 1.8, CARD[3] - 1.8
    rrect(d, (x0, y0, x1, y1), 1.4, fill=(26, 48, 112))
    # a lattice of diamonds
    lat = canvas()
    ld = ImageDraw.Draw(lat)
    step = 3.4
    n = -20
    while n < 40:
        ld.line([(px(x0), px(y0 + n * step / 2)), (px(x1), px(y0 + n * step / 2 + (x1 - x0))) ], fill=(104, 148, 240, 255), width=int(px(0.8)))
        ld.line([(px(x0), px(y1 - n * step / 2)), (px(x1), px(y1 - n * step / 2 - (x1 - x0)))], fill=(104, 148, 240, 255), width=int(px(0.8)))
        n += 1
    mask = Image.new('L', img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((px(x0), px(y0), px(x1), px(y1)), radius=px(1.4), fill=255)
    lat.putalpha(Image.composite(lat.split()[3], Image.new('L', img.size, 0), mask))
    img.alpha_composite(lat)
    d = ImageDraw.Draw(img)
    rrect(d, (x0, y0, x1, y1), 1.4, outline=(212, 175, 55), width=0.7)
    rrect(d, (x0 + 1.5, y0 + 1.5, x1 - 1.5, y1 - 1.5), 0.9, outline=(150, 120, 30), width=0.4)
    circle(d, 16.0, 16.0, 5.4, fill=(26, 48, 112), outline=(212, 175, 55), width=0.8)
    pip(d, 2, 16.0, 16.2, 6.2, (232, 190, 70))
    return fin(shadow(img, 70, 0.7, 0.4, 0.7))

def card_slot():
    img = canvas()
    d = ImageDraw.Draw(img)
    rrect(d, CARD, 2.6, fill=(18, 70, 40, 150))
    rrect(d, (CARD[0] + 1.0, CARD[1] + 1.0, CARD[2] - 1.0, CARD[3] - 1.0), 1.8, outline=(120, 190, 140, 200), width=0.6)
    pip(d, 3, 16.0, 16.0, 7.0, (120, 190, 140, 120))
    return fin(img)

# ------------------------------------------------------------------ chips

CHIPS = [  # base, stripe, ring
    ((236, 236, 240), (70, 74, 90), (190, 192, 204)),      # white
    ((200, 32, 44), (250, 250, 250), (150, 18, 28)),       # red
    ((34, 88, 206), (250, 250, 250), (20, 56, 150)),       # blue
    ((30, 152, 74), (250, 250, 250), (16, 104, 48)),       # green
    ((30, 30, 36), (212, 175, 55), (70, 70, 80)),          # black
    ((132, 52, 172), (250, 250, 250), (90, 30, 120)),      # purple
    ((242, 140, 30), (60, 40, 20), (180, 96, 14)),         # orange
]

def chip(i):
    base, stripe, ring = CHIPS[i]
    img = canvas()
    d = ImageDraw.Draw(img)
    cx, cy, R = 16.0, 15.2, 13.0
    circle(d, cx, cy, R, fill=ring)
    circle(d, cx, cy, R - 0.8, fill=base)
    # eight notches round the rim
    for k in range(8):
        a = k * math.pi / 4 + math.pi / 8
        x, y = cx + math.cos(a) * (R - 2.2), cy + math.sin(a) * (R - 2.2)
        pts = []
        for da, rr in ((-0.20, R - 0.6), (0.20, R - 0.6), (0.20, R - 4.0), (-0.20, R - 4.0)):
            pts.append((cx + math.cos(a + da) * rr, cy + math.sin(a + da) * rr))
        poly(d, pts, fill=stripe)
    circle(d, cx, cy, R - 4.6, fill=lerp(base, (0, 0, 0), 0.18))
    circle(d, cx, cy, R - 5.2, fill=base)
    circle(d, cx, cy, R - 5.2, outline=lerp(base, (255, 255, 255), 0.45), width=0.5)
    pip(d, 1, cx, cy, 6.0, stripe if i != 0 else (70, 74, 90))
    # a glint
    gl = canvas()
    gd = ImageDraw.Draw(gl)
    gd.arc((px(cx - R + 1.2), px(cy - R + 1.2), px(cx + R - 1.2), px(cy + R - 1.2)), 200, 260, fill=(255, 255, 255, 140), width=int(px(1.0)))
    img.alpha_composite(gl)
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

# ------------------------------------------------------------------ the coin

GOLD = ((255, 226, 96), (214, 160, 24), (150, 100, 8))
SILVER = ((238, 242, 250), (168, 174, 190), (104, 110, 128))

def disc(d, cx, cy, R, cols):
    hi, mid, lo = cols
    circle(d, cx, cy, R, fill=lo)
    for k in range(10):
        t = k / 9.0
        circle(d, cx - 0.5 * t, cy - 0.5 * t, R - 0.7 - 2.6 * t, fill=lerp(hi, mid, t))
    circle(d, cx, cy, R - 0.7, outline=lerp(mid, lo, 0.4), width=0.5)

def coin(heads):
    img = canvas()
    d = ImageDraw.Draw(img)
    cols = GOLD if heads else SILVER
    cx, cy, R = 16.0, 15.6, 13.4
    disc(d, cx, cy, R, cols)
    inner = lerp(cols[1], cols[2], 0.55)
    circle(d, cx, cy, R - 3.0, outline=inner, width=0.6)
    for k in range(24):                                      # a ring of beads
        a = k * math.pi / 12
        circle(d, cx + math.cos(a) * (R - 1.6), cy + math.sin(a) * (R - 1.6), 0.38, fill=inner)
    if heads:                                                # a crown
        crown(d, cx, cy - 1.4, 11.0, 6.4, inner)
        rrect(d, (cx - 5.5, cy + 2.4, cx + 5.5, cy + 4.4), 0.6, fill=inner)
        for dx in (-5.5, 0.0, 5.5):
            circle(d, cx + dx, cy - 4.6, 0.9, fill=inner)
    else:                                                    # a star
        pts = []
        for k in range(10):
            a = -math.pi / 2 + k * math.pi / 5
            r = 7.0 if k % 2 == 0 else 3.0
            pts.append((cx + math.cos(a) * r, cy + 0.4 + math.sin(a) * r))
        poly(d, pts, fill=inner)
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

def coin_edge():
    img = canvas()
    d = ImageDraw.Draw(img)
    cx, cy = 16.0, 15.6
    rrect(d, (cx - 3.6, cy - 13.0, cx + 3.6, cy + 13.0), 3.2, fill=GOLD[2])
    rrect(d, (cx - 2.8, cy - 12.6, cx + 2.8, cy + 12.6), 2.6, fill=GOLD[1])
    rrect(d, (cx - 2.8, cy - 12.6, cx - 0.6, cy + 12.6), 2.0, fill=GOLD[0])
    for k in range(13):                                      # the milled edge
        y = cy - 12.0 + k * 2.0
        d.line([(px(cx - 2.8), px(y)), (px(cx + 2.8), px(y))], fill=GOLD[2], width=int(px(0.45)))
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

# ------------------------------------------------------------------ the revolver

STEEL = ((176, 184, 198), (104, 112, 128), (50, 56, 70))
WOOD = ((150, 92, 44), (110, 64, 28), (66, 36, 14))
LINE = (16, 18, 24)

def revolver():
    img = canvas()
    d = ImageDraw.Draw(img)
    # grip (wood), behind the frame
    poly(d, [(7.0, 15.0), (14.0, 15.0), (12.0, 28.5), (5.0, 27.0)], fill=LINE)
    poly(d, [(7.6, 15.8), (13.2, 15.8), (11.4, 27.6), (6.0, 26.4)], fill=WOOD[1])
    poly(d, [(7.6, 15.8), (9.6, 15.8), (8.0, 26.8), (6.0, 26.4)], fill=WOOD[0])
    for k in range(5):                                       # checkering
        y = 18.0 + k * 1.9
        d.line([(px(7.4 - (y - 18) * 0.12), px(y)), (px(12.6 - (y - 18) * 0.16), px(y))], fill=WOOD[2], width=int(px(0.35)))
    # barrel
    rrect(d, (16.0, 8.6, 30.4, 13.6), 0.8, fill=LINE)
    rrect(d, (16.0, 9.2, 30.0, 13.0), 0.6, fill=STEEL[1])
    rrect(d, (16.0, 9.2, 30.0, 10.4), 0.5, fill=STEEL[0])
    poly(d, [(28.6, 7.4), (30.0, 7.4), (30.0, 9.2), (28.6, 9.2)], fill=LINE)          # front sight
    circle(d, 30.2, 11.1, 1.2, fill=LINE)                                           # the muzzle
    # under-lug
    rrect(d, (17.0, 13.0, 25.0, 15.2), 0.5, fill=LINE)
    rrect(d, (17.2, 13.0, 24.8, 14.6), 0.4, fill=STEEL[2])
    # frame
    rrect(d, (8.0, 8.0, 18.0, 16.6), 1.6, fill=LINE)
    rrect(d, (8.6, 8.6, 17.4, 16.0), 1.3, fill=STEEL[1])
    rrect(d, (8.6, 8.6, 17.4, 10.0), 1.0, fill=STEEL[0])
    # cylinder with its flutes
    rrect(d, (10.0, 7.0, 17.0, 15.0), 1.4, fill=LINE)
    rrect(d, (10.5, 7.5, 16.5, 14.5), 1.1, fill=STEEL[2])
    for k in range(3):
        x = 11.7 + k * 1.9
        d.line([(px(x), px(8.0)), (px(x), px(14.0))], fill=STEEL[0], width=int(px(0.5)))
    # hammer
    poly(d, [(4.4, 6.2), (8.4, 8.2), (8.4, 11.0), (6.4, 11.0), (5.8, 8.6), (4.0, 8.2)], fill=LINE)
    poly(d, [(5.0, 7.0), (7.8, 8.6), (7.8, 10.4), (6.8, 10.4), (6.2, 8.2)], fill=STEEL[1])
    # trigger guard and trigger
    d.arc((px(11.5), px(11.5), px(21.0), px(23.0)), 0, 180, fill=LINE, width=int(px(1.1)))
    poly(d, [(14.8, 15.0), (16.0, 15.0), (15.4, 18.8)], fill=LINE)
    # a glint along the barrel
    d.line([(px(17.5), px(9.7)), (px(28.0), px(9.7))], fill=(236, 240, 248, 220), width=int(px(0.4)))
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

def chamber(kind):
    img = canvas()
    d = ImageDraw.Draw(img)
    cx, cy, R = 16.0, 16.0, 13.0
    circle(d, cx, cy, R, fill=LINE)
    for k in range(8):
        t = k / 7.0
        circle(d, cx - 0.4 * t, cy - 0.4 * t, R - 0.8 - 2.2 * t, fill=lerp(STEEL[0], STEEL[1], t))
    circle(d, cx, cy, R - 0.8, outline=STEEL[2], width=0.5)
    hole = 5.6
    if kind == 'closed':
        circle(d, cx, cy, hole + 1.0, fill=STEEL[2])
        circle(d, cx, cy, hole, fill=(26, 28, 36))
        circle(d, cx, cy, hole - 2.0, fill=(46, 50, 62))
        circle(d, cx - 1.2, cy - 1.2, 0.9, fill=(110, 116, 132))
    elif kind == 'hammer':
        circle(d, cx, cy, R - 0.4, outline=(255, 214, 80), width=1.3)
        circle(d, cx, cy, hole + 1.0, fill=STEEL[2])
        circle(d, cx, cy, hole, fill=(26, 28, 36))
        circle(d, cx, cy, hole - 2.0, fill=(46, 50, 62))
        poly(d, [(cx - 3.4, 1.0), (cx + 3.4, 1.0), (cx, 5.0)], fill=(255, 214, 80))
    elif kind == 'empty':
        circle(d, cx, cy, hole + 1.0, fill=STEEL[2])
        circle(d, cx, cy, hole, fill=(8, 8, 12))
        d.line([(px(cx - 2.4), px(cy + 0.4)), (px(cx - 0.6), px(cy + 2.2)), (px(cx + 2.8), px(cy - 2.0))], fill=(120, 220, 140), width=int(px(0.9)))
    else:                                                   # a bang: the chamber that held the bullet
        circle(d, cx, cy, hole + 2.4, fill=(150, 24, 16))
        pts = []
        for k in range(16):
            a = k * math.pi / 8
            r = 12.0 if k % 2 == 0 else 5.6
            pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
        poly(d, pts, fill=(255, 130, 20))
        pts = []
        for k in range(16):
            a = k * math.pi / 8 + math.pi / 16
            r = 8.2 if k % 2 == 0 else 3.8
            pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
        poly(d, pts, fill=(255, 226, 96))
        circle(d, cx, cy, 2.4, fill=(255, 252, 232))
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

def dealer_button():
    img = canvas()
    d = ImageDraw.Draw(img)
    cx, cy, R = 16.0, 15.4, 13.0
    circle(d, cx, cy, R, fill=(150, 108, 14))
    circle(d, cx, cy, R - 0.7, fill=(232, 190, 70))
    circle(d, cx, cy, R - 2.0, fill=(250, 248, 238))
    circle(d, cx, cy, R - 2.0, outline=(214, 168, 40), width=0.5)
    text_c(d, cx, cy + 0.3, 'D', font(SERIF, 17.0), (24, 24, 30))
    return fin(shadow(img, 90, 0.9, 0.5, 1.0))

# ------------------------------------------------------------------ the pack

def textures():
    out = {}
    for suit in range(4):
        for rank in range(2, 15):
            out[f'card_{rank}_{suit}'] = card_face(rank, suit)
    out['card_back'] = card_back()
    out['card_slot'] = card_slot()
    for i in range(7):
        out[f'chip_{i}'] = chip(i)
    out['coin_heads'] = coin(True)
    out['coin_tails'] = coin(False)
    out['coin_edge'] = coin_edge()
    out['revolver'] = revolver()
    for k in ('closed', 'hammer', 'empty', 'bang'):
        out[f'chamber_{k}'] = chamber(k)
    out['dealer_button'] = dealer_button()
    return out

def write(root, tex):
    ns = os.path.join(root, 'assets', 'gamble')
    for sub in ('items', 'models/item', 'textures/item'):
        os.makedirs(os.path.join(ns, sub), exist_ok=True)
    for name, img in tex.items():
        img.save(os.path.join(ns, 'textures/item', name + '.png'))
        with open(os.path.join(ns, 'models/item', name + '.json'), 'w') as f:
            json.dump({'parent': 'minecraft:item/generated', 'textures': {'layer0': 'gamble:item/' + name}}, f, indent=1)
        with open(os.path.join(ns, 'items', name + '.json'), 'w') as f:
            json.dump({'model': {'type': 'minecraft:model', 'model': 'gamble:item/' + name}}, f, indent=1)

def mcmeta(root, text):
    with open(os.path.join(root, 'pack.mcmeta'), 'w') as f:
        json.dump({'pack': {'pack_format': 46, 'supported_formats': {'min_inclusive': 46, 'max_inclusive': 99}, 'description': text}}, f, indent=1)

def icon(root, tex):
    big = tex['card_14_3'].resize((64, 64), Image.NEAREST)
    big.save(os.path.join(root, 'pack.png'))

def sheet(tex, path, scale=5):
    names = list(tex)
    cols = 13
    rows = (len(names) + cols - 1) // cols
    cell = S * scale + 8
    img = Image.new('RGBA', (cols * cell, rows * cell), (30, 90, 56, 255))
    for n, name in enumerate(names):
        t = tex[name].resize((S * scale, S * scale), Image.NEAREST)
        img.alpha_composite(t, ((n % cols) * cell + 4, (n // cols) * cell + 4))
    img.convert('RGB').save(path)

if __name__ == '__main__':
    out = sys.argv[1]
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(out)
    tex = textures()
    write(out, tex)
    mcmeta(out, 'Gamble: cards, chips, coin and revolver for the Aklinz gambling tables')
    icon(out, tex)
    sheet(tex, os.path.join(os.path.dirname(os.path.abspath(out)), 'Gamble_PackPreview.png'))
    print(len(tex), 'pictures written to', out)
