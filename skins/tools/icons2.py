"""32x32 armour icons drawn from silhouettes with automatic bevels, set materials and decorations."""
import numpy as np
from PIL import Image, ImageDraw
import armor2

def poly_mask(polys):
    im = Image.new("L", (32, 32), 0); d = ImageDraw.Draw(im)
    for p in polys: d.polygon(p, fill=255)
    return np.array(im) > 0

def mirror(pts): return [(32 - x, y) for x, y in pts]

SHAPES = {
 "helmet": [[(6,27),(6,13),(9,7),(14,4),(18,4),(23,7),(26,13),(26,27),(20,27),(20,23),(12,23),(12,27)]],
 "chestplate": [[(3,9),(9,5),(13,6),(14,8),(18,8),(19,6),(23,5),(29,9),(29,17),(25,18),(25,28),(7,28),(7,18),(3,17)]],
 "leggings": [[(7,4),(25,4),(26,17),(25,28),(18,28),(16,15),(14,28),(7,28),(6,17)]],
 "boots": [[(6,8),(14,8),(14,28),(2,28),(2,23),(6,20)], mirror([(6,8),(14,8),(14,28),(2,28),(2,23),(6,20)])],
}

def icon(piece, name):
    c = armor2.Canvas(name); P = c.P; T = P["trim"]
    mask = poly_mask(SHAPES[piece]); img = np.zeros((32, 32, 4), np.uint8)
    def bg(x, y): return not (0 <= x < 32 and 0 <= y < 32) or not mask[y, x]
    # base: material + soft top-left light
    for y in range(32):
        for x in range(32):
            if not mask[y, x]: continue
            delta, special = c.material(x * 2 + 3, y * 2 + 5)
            v = 3.1 + (0.5 - (x + y) / 64) * 1.2 + delta * .8
            img[y, x] = (special or c.ramp(v)) + (255,)
    # bevels
    for y in range(32):
        for x in range(32):
            if not mask[y, x]: continue
            if any(bg(x + dx, y + dy) for dx, dy in ((1,0),(-1,0),(0,1),(0,-1))):
                img[y, x] = c.ramp(.2) + (255,); continue
            lit = bg(x - 2, y) or bg(x, y - 2) or bg(x - 1, y - 1)
            dark = bg(x + 2, y) or bg(x, y + 2) or bg(x + 1, y + 1)
            if lit and not dark: img[y, x] = c.ramp(4.4) + (255,)
            elif dark and not lit: img[y, x] = c.ramp(1.5) + (255,)
    def put(x, y, col):
        if 0 <= x < 32 and 0 <= y < 32 and mask[y, x]: img[y, x] = tuple(col) + (255,)
    def rect(x0, y0, x1, y1, col):
        for yy in range(y0, y1):
            for xx in range(x0, x1): put(xx, yy, col)
    def band(x0, y0, x1, y1):
        rect(x0, y0, x1, y1, T[1]); 
        for xx in range(x0, x1): put(xx, y0, T[2]); put(xx, y1 - 1, T[0])
    def gem(cx, cy, r=2):
        core, gl = P["gem"]
        for dy in range(-r - 1, r + 2):
            for dx in range(-r - 1, r + 2):
                d = abs(dx) + abs(dy)
                if d <= r: put(cx + dx, cy + dy, core if d <= r // 2 else gl)
                elif d == r + 1: put(cx + dx, cy + dy, tuple(int(v * .5 + 18) for v in gl))
    def line(x0, y0, x1, y1, col):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1): put(x0 + (x1 - x0) * i // n, y0 + (y1 - y0) * i // n, col)
    dk, glow = c.ramp(0), P["glow"]
    if piece == "helmet":
        band(6, 11, 26, 13)
        rect(9, 14, 23, 19, dk)
        if name == "royal":
            line(9, 14, 22, 14, T[2]); line(9, 18, 22, 18, T[2])
        else:
            rect(10, 16, 22, 18, glow); rect(10, 15, 22, 16, tuple(int(v * .5) for v in glow))
        band(15, 4, 17, 11); band(15, 19, 17, 23)
        gem(16, 12, 1)
        if name == "royal":
            for gx in (10, 22): gem(gx, 12, 1)
    elif piece == "chestplate":
        band(14, 8, 18, 24); band(6, 22, 26, 25); gem(16, 14, 2)
        line(8, 18, 14, 20, c.ramp(.3)); line(24, 18, 18, 20, c.ramp(.3))
        line(7, 18, 7, 27, c.ramp(.3)); line(25, 18, 25, 27, c.ramp(.3))
        band(3, 9, 9, 11); band(23, 9, 29, 11); band(3, 14, 8, 16); band(24, 14, 29, 16)
        gem(16, 23, 0)
    elif piece == "leggings":
        band(7, 4, 25, 8); gem(16, 6, 1)
        line(16, 8, 16, 15, c.ramp(.3))
        for kx in (10, 22): band(kx - 3, 17, kx + 3, 22); gem(kx, 19, 1)
        band(7, 25, 14, 27); band(18, 25, 25, 27)
    else:
        for side in (0, 1):
            ox = (lambda x: x) if side == 0 else (lambda x: 32 - x)
            def bx(x0, y0, x1, y1):
                a, b = sorted((ox(x0), ox(x1))); band(a, y0, b, y1)
            bx(6, 8, 14, 12); bx(2, 23, 10, 27)
            rect(min(ox(2), ox(14)), 27, max(ox(2), ox(14)), 28, c.ramp(.3))
            gx = ox(10); gem(gx, 10, 0)
            line(ox(10), 13, ox(10), 20, c.ramp(.4))
    return Image.fromarray(img, "RGBA")

if __name__ == "__main__":
    sheet = Image.new("RGBA", (4 * 32 * 5 + 5 * 12, 4 * 32 * 5 + 5 * 12), (56, 60, 72, 255))
    for j, n in enumerate(armor2.SETS):
        for i, p in enumerate(SHAPES):
            sheet.alpha_composite(icon(p, n).resize((160, 160), Image.NEAREST), (12 + i * 172, 12 + j * 172))
    sheet.save("/tmp/icons32.png")
