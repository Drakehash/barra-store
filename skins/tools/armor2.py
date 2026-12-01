"""High-detail armour layers (128x64, i.e. 2x vanilla) for the four Barra armour sets."""
import numpy as np
from PIL import Image

S = 2
W, H = 64 * S, 32 * S

SETS = {
 "aqua": dict(
    ramp=[(5,26,46),(12,66,108),(26,122,174),(50,174,216),(118,222,242),(228,253,255)],
    trim=[(24,78,118),(92,168,205),(200,238,250)], gem=((255,255,255),(90,235,255)), glow=(110,245,255), pat="scales", seed=3),
 "crimson": dict(
    ramp=[(22,2,8),(78,8,20),(148,18,30),(205,36,40),(240,98,76),(255,180,145)],
    trim=[(110,62,8),(222,162,32),(255,233,125)], gem=((255,225,120),(255,140,30)), glow=(255,150,40), pat="chevron", seed=5),
 "obsidian": dict(
    ramp=[(4,2,10),(16,7,32),(36,17,64),(66,36,112),(118,68,182),(192,132,252)],
    trim=[(28,18,48),(78,56,120),(160,128,215)], gem=((240,200,255),(190,110,255)), glow=(205,125,255), pat="crack", seed=11),
 "royal": dict(
    ramp=[(68,38,0),(148,92,4),(225,160,14),(250,206,52),(255,237,125),(255,253,208)],
    trim=[(12,22,86),(34,60,170),(96,136,244)], gem=((255,215,215),(255,60,70)), glow=(255,120,120), pat="filigree", seed=17),
}

FACES = {   # unit rects (x,y,w,h) in the 64x32 layout
 "head": dict(top=(8,0,8,8), bottom=(16,0,8,8), right=(0,8,8,8), front=(8,8,8,8), left=(16,8,8,8), back=(24,8,8,8)),
 "body": dict(top=(20,16,8,4), bottom=(28,16,8,4), right=(16,20,4,12), front=(20,20,8,12), left=(28,20,4,12), back=(32,20,8,12)),
 "arm":  dict(top=(44,16,4,4), bottom=(48,16,4,4), right=(40,20,4,12), front=(44,20,4,12), left=(48,20,4,12), back=(52,20,4,12)),
 "leg":  dict(top=(4,16,4,4), bottom=(8,16,4,4), right=(0,20,4,12), front=(4,20,4,12), left=(8,20,4,12), back=(12,20,4,12)),
}
LIGHT = dict(top=.9, front=0.0, right=.3, left=-.3, back=-.45, bottom=-1.3)

def hash2(x, y, seed):
    h = (x * 374761393 + y * 668265263 + seed * 2246822519) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    return (h ^ (h >> 16)) / 0xFFFFFFFF

class Canvas:
    def __init__(s, name):
        s.name = name; s.P = SETS[name]; s.a = np.zeros((H, W, 4), np.uint8)
        rnd = np.random.RandomState(s.P["seed"])
        s.seeds = rnd.rand(90, 2) * [W, H]; s.flag = rnd.rand(90)
    def ramp(s, v):
        r = s.P["ramp"]; v = max(0.0, min(5.0, v)); i = int(v); f = v - i
        if i >= 5: return r[5]
        return tuple(int(r[i][k] * (1 - f) + r[i + 1][k] * f) for k in range(3))
    def put(s, x, y, col):
        if 0 <= x < W and 0 <= y < H: s.a[y, x] = tuple(col) + (255,)

    # ---- material: returns (shade delta, special colour or None) ----
    def material(s, X, Y):
        pat = s.P["pat"]; n = hash2(X, Y, s.P["seed"])
        if pat == "scales":
            r = Y // 6; xo = (X + (r % 2) * 4) % 8; yo = Y % 6
            d = 0.0
            if yo == 0 or xo == 0: d = -1.0
            elif yo == 1 and 1 <= xo <= 6: d = .7
            elif yo >= 4: d = -.35
            return d + (n - .5) * .15, None
        if pat == "chevron":
            c = (abs(X % 16 - 8) + Y) % 8
            d = -.9 if c == 0 else (.5 if c == 1 else 0)
            return d + (n - .5) * .25, None
        if pat == "crack":
            pts = s.seeds; dx = pts[:, 0] - X; dy = (pts[:, 1] - Y) * 1.0
            dist = np.sqrt(dx * dx + dy * dy); idx = np.argsort(dist)[:2]
            d1, d2 = dist[idx[0]], dist[idx[1]]
            facet = (s.flag[idx[0]] - .5) * 1.5
            if d2 - d1 < 1.15:
                if (s.flag[idx[0]] + s.flag[idx[1]]) % 1 < .38: return 0, s.P["glow"]
                return -1.2, None
            return facet + (n - .5) * .2, None
        if pat == "filigree":
            d = 0.0
            if (X + Y) % 8 == 0 or (X - Y) % 8 == 0: d = .55
            if (X % 8 == 4 and Y % 8 == 4): d = .9
            return d + (n - .5) * .18, None

    # ---- faces ----
    def face(s, part, which, rows=None):
        x, y, w, h = FACES[part][which]
        return Face(s, part, which, x * S, y * S, w * S, h * S, rows)

class Face:
    def __init__(f, c, part, which, x, y, w, h, rows):
        f.c, f.part, f.which, f.x, f.y, f.w, f.h = c, part, which, x, y, w, h
        f.maxy = h if rows is None else int(rows * S)     # only rows above this are painted
        f.minyp = 0
    def paintable(f, lx, ly): return 0 <= lx < f.w and f.minyp <= ly < min(f.h, f.maxy)
    def px(f, lx, ly, col):
        if f.paintable(lx, ly): f.c.put(f.x + lx, f.y + ly, col)
    def rect(f, u0, v0, u1, v1, col):
        for ly in range(int(round(v0 * S)), int(round(v1 * S))):
            for lx in range(int(round(u0 * S)), int(round(u1 * S))): f.px(lx, ly, col)
    def base(f, edge=True):
        c = f.c; L = LIGHT[f.which]
        for ly in range(f.h):
            if not f.paintable(0, ly): continue
            for lx in range(f.w):
                X, Y = f.x + lx, f.y + ly
                delta, special = c.material(X, Y)
                v = 3 + L + (0.5 - ly / f.h) * .9 + delta
                col = special or c.ramp(v)
                c.put(X, Y, col)
        if edge: f.edges()
    def edges(f):
        c = f.c; last = min(f.h, f.maxy) - 1
        for lx in range(f.w):
            f.px(lx, 0, c.ramp(0.2)); f.px(lx, 1, c.ramp(4.3) if f.which != "bottom" else c.ramp(1))
            f.px(lx, last, c.ramp(0.2)); f.px(lx, last - 1, c.ramp(1.4))
        for ly in range(f.h):
            f.px(0, ly, c.ramp(0.2)); f.px(1, ly, c.ramp(4.0))
            f.px(f.w - 1, ly, c.ramp(0.2)); f.px(f.w - 2, ly, c.ramp(1.6))
    # ---- decoration primitives (unit coordinates inside the face) ----
    def trim(f, u0, v0, u1, v1, rivets=False):
        T = f.c.P["trim"]; f.rect(u0, v0, u1, v1, T[1])
        x0, y0, x1, y1 = [int(round(a * S)) for a in (u0, v0, u1, v1)]
        for lx in range(x0, x1): f.px(lx, y0, T[2]); f.px(lx, y1 - 1, T[0])
        for ly in range(y0, y1): f.px(x0, ly, T[2]); f.px(x1 - 1, ly, T[0])
        if rivets and (x1 - x0) >= 6:
            for lx in range(x0 + 2, x1 - 2, 6): f.px(lx, (y0 + y1) // 2, T[2]); f.px(lx, (y0 + y1) // 2 + 1, T[0])
    def line(f, u0, v0, u1, v1, col):
        x0, y0, x1, y1 = [int(round(a * S)) for a in (u0, v0, u1, v1)]
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1): f.px(x0 + (x1 - x0) * i // n, y0 + (y1 - y0) * i // n, col)
    def seam(f, u0, v0, u1, v1):
        c = f.c; f.line(u0, v0, u1, v1, c.ramp(.3)); f.line(u0 + .5, v0 + .5, u1 + .5, v1 + .5, c.ramp(4.2))
    def gem(f, cu, cv, r=1.0, glow=True):
        core, gl = f.c.P["gem"]; cx, cy = int(round(cu * S)), int(round(cv * S)); R = int(round(r * S))
        for dy in range(-R - 1, R + 2):
            for dx in range(-R - 1, R + 2):
                dist = abs(dx) + abs(dy)
                if dist <= R: f.px(cx + dx, cy + dy, core if dist <= R // 2 else gl)
                elif glow and dist == R + 1: f.px(cx + dx, cy + dy, tuple(int(v * .55 + 20) for v in gl))
    def rivet(f, u, v):
        T = f.c.P["trim"]; x, y = int(round(u * S)), int(round(v * S)); f.px(x, y, T[2]); f.px(x + 1, y, T[1]); f.px(x, y + 1, T[1]); f.px(x + 1, y + 1, T[0])
    def glowline(f, u0, v0, u1, v1):
        g = f.c.P["glow"]; f.line(u0, v0, u1, v1, g)
        x0, y0 = int(round(u0 * S)), int(round(v0 * S))
    def lamellae(f, v0, v1, step=1.5):
        v = v0
        while v < v1: f.seam(.5, v, f.w / S - .5, v); v += step

# ------------------------------------------------------------------ layer 1: helmet, chestplate, boots
def layer1(name):
    c = Canvas(name); T = c.P["trim"]; G = c.P["glow"]; royal = name == "royal"
    # ---- helmet
    for wh in ("top", "bottom", "right", "front", "left", "back"): c.face("head", wh).base()
    f = c.face("head", "front")
    f.trim(0, 0, 8, 1.6, rivets=True)                                   # brow band
    f.rect(1, 3, 7, 5, c.ramp(0))                                      # visor slit
    if royal:
        f.line(1, 3, 7, 3, T[2]); f.line(1, 5, 7, 5, T[2])
        for gx in (1.8, 4, 6.2): f.gem(gx, .8, .55)
    else:
        f.line(1.2, 4, 6.8, 4, G); f.rect(1.2, 4.0, 6.8, 4.5, G)
        f.line(1.2, 3.5, 6.8, 3.5, tuple(int(v * .5) for v in G))
    f.trim(3.5, 1.6, 4.5, 3, False); f.trim(3.5, 5, 4.5, 7.3)           # nose guard
    f.trim(0, 6.6, 8, 8); f.seam(4, 6.6, 4, 8)
    for side in ("right", "left"):
        f = c.face("head", side)
        f.trim(0, 0, 8, 1.6)
        fx0, fx1 = (6.2, 8) if side == "right" else (0, 1.8)           # edge next to the face
        f.trim(fx0, 1.6, fx1, 8)
        f.seam(1, 5.5, 7, 3.5) if side == "right" else f.seam(1, 3.5, 7, 5.5)
        f.rivet(3.5, 4.5); f.rect(2, 2.5, 4, 3.5, c.ramp(1))
    f = c.face("head", "back"); f.trim(0, 0, 8, 1.6); f.trim(3.4, 1.6, 4.6, 8)
    for v in (4.5, 5.5, 6.5, 7.4): f.seam(0.6, v, 3.4, v); f.seam(4.6, v, 7.4, v)
    f = c.face("head", "top"); f.trim(3, 0, 5, 8, rivets=False)
    if name == "aqua":
        for v in (1, 3, 5, 7): f.gem(4, v, .5, False)
    elif name == "crimson":
        for v in range(0, 8): f.line(3, v + .5, 4, v, T[2]); f.line(4, v, 5, v + .5, T[2])
    elif name == "obsidian":
        for v in (1.5, 4.5): f.rect(3.5, v, 4.5, v + 2, c.ramp(5)); f.rect(3.8, v + .3, 4.2, v + 1.7, (240, 215, 255))
    else:
        for v in (1.2, 4, 6.8): f.gem(4, v, .6, False)
    # ---- chestplate (body + arms)
    for wh in ("top", "bottom", "right", "front", "left", "back"): c.face("body", wh).base()
    f = c.face("body", "front")
    f.trim(1, 0, 7, 1.4)                                                 # collar
    f.trim(3.5, 1.4, 4.5, 9.2)                                           # centre ridge
    f.seam(0.5, 1.4, 3.5, 1.4)
    for sx in (0.5, 4.5): f.rect(sx + .2, 1.8, sx + 3, 2.2, c.ramp(4.6))   # chest highlights
    f.seam(0.4, 5.6, 3.5, 6.4); f.seam(7.6, 5.6, 4.5, 6.4)              # lower edge of pec plates
    f.seam(0.6, 7.4, 3.4, 7.4); f.seam(7.4, 7.4, 4.6, 7.4)
    f.gem(4, 3.3, 1.1)
    f.trim(0, 9.2, 8, 10.8, rivets=True); f.gem(4, 10, .5, False)       # belt + buckle
    f.rect(.5, 10.8, 7.5, 11.2, c.ramp(1.5))
    f = c.face("body", "back")
    f.trim(1, 0, 7, 1.4); f.trim(3.4, 1.4, 4.6, 9.2)
    f.seam(.5, 2.5, 3.4, 4); f.seam(7.5, 2.5, 4.6, 4)                   # shoulder-blade plates
    f.seam(0.6, 6.2, 3.4, 6.2); f.seam(7.4, 6.2, 4.6, 6.2)
    f.trim(0, 9.2, 8, 10.8, rivets=True)
    for side in ("right", "left"):
        f = c.face("body", side)
        f.trim(0, 0, 4, 1.4); f.trim(0, 9.2, 4, 10.8, rivets=True)
        f.seam(.5, 3, 3.5, 3); f.seam(.5, 5.5, 3.5, 5.5); f.rivet(1.8, 2); f.rivet(1.8, 7.5)
    c.face("body", "top").trim(1, 0, 7, 4)
    # arms: pauldron (rows 0-4), bracer (rows 5.5-8.5); rows 8.5+ left bare
    for wh in ("top", "right", "front", "left", "back"):
        f = c.face("arm", wh, rows=8.6); f.base()
        if wh == "top":
            f.trim(0, 0, 4, 4); f.gem(2, 2, .6, False); continue
        f.trim(0, 0, 4, 1.2)
        f.seam(.3, 2.2, 3.7, 2.2)
        f.trim(0, 3.2, 4, 4.2, rivets=False)
        f.trim(0, 5.6, 4, 6.4); f.trim(0, 7.7, 4, 8.6, rivets=False)
        if wh == "front": f.gem(2, 1.9, .55, False)
        f.rivet(1.8, 6.9)
    # ---- boots (legs rows 8-12 only)
    for wh in ("right", "front", "left", "back"):
        f = c.face("leg", wh); f.minyp = 8 * S; f.base(edge=False)
        f.trim(0, 8, 4, 9.4, rivets=False)                                # cuff
        f.rect(0, 9.4, 4, 10.3, c.ramp(1.2))
        f.edges()
        if wh == "front":
            f.trim(.4, 10.3, 3.6, 11.6); f.gem(2, 8.7, .35, False)
        else:
            f.seam(.5, 10.5, 3.5, 10.5)
        f.rect(0, 11.6, 4, 12, c.ramp(.3))                               # sole
    f = c.face("leg", "bottom"); f.base(); f.rect(0, 0, 4, 4, c.ramp(.8))
    for yy in (1, 2, 3):
        f.line(.5, yy, 3.5, yy, c.ramp(.2))
    return Image.fromarray(c.a, "RGBA")

# ------------------------------------------------------------------ layer 2: leggings
def layer2(name):
    c = Canvas(name); T = c.P["trim"]; royal = name == "royal"
    for wh in ("top", "bottom", "right", "front", "left", "back"):
        f = c.face("body", wh); f.minyp = 8 * S; f.base(edge=False)      # waist only (rows 8-12)
        f.trim(0, 8, f.w / S, 9.3, rivets=True)
        f.rect(0, 9.3, f.w / S, 9.8, c.ramp(1.2)); f.edges()
        if wh == "front":
            f.gem(4, 8.65, .55, False)
            for sx in (0, 4):                                              # tasset plates
                f.seam(sx + 2, 9.8, sx + 2, 12); f.trim(sx + .4, 10, sx + 3.6, 10.8)
            f.gem(4, 11.2, .6)
        elif wh == "back":
            f.seam(4, 9.8, 4, 12); f.trim(.4, 10, 7.6, 10.8)
        else:
            f.trim(.4, 10, f.w / S - .4, 10.8)
    for wh in ("top", "right", "front", "left", "back"):
        f = c.face("leg", wh, rows=8.4); f.base(edge=False)
        if wh == "top": f.edges(); continue
        f.trim(0, 0, 4, .9)
        f.edges()
        if wh == "front":
            f.seam(2, 1, 2, 4.6)                                            # thigh plate split
            f.rect(.5, 1.2, 1.6, 1.6, c.ramp(4.7)); f.rect(2.4, 1.2, 3.5, 1.6, c.ramp(4.7))
            f.trim(.3, 4.6, 3.7, 7.2, rivets=False)                         # knee cap
            f.gem(2, 5.9, .8)
            f.trim(0, 7.4, 4, 8.4)
        elif wh == "back":
            f.seam(.4, 3.0, 3.6, 3.0); f.seam(.4, 5.0, 3.6, 5.0); f.trim(.3, 6.8, 3.7, 7.6)
        else:
            f.seam(.5, 2.5, 3.5, 2.5); f.rivet(1.8, 1.4); f.trim(.3, 5, 3.7, 6.8); f.trim(0, 7.4, 4, 8.4)
    return Image.fromarray(c.a, "RGBA")

def layers(name): return layer1(name), layer2(name)

if __name__ == "__main__":
    import sys; sys.path.insert(0, ".")
    import render3d
    out = None
    for n in SETS:
        a, b = layers(n)
        sh = render3d.sheet(a, b)
        if out is None: out = Image.new("RGBA", (sh.width, sh.height * len(SETS)))
        out.paste(sh, (0, list(SETS).index(n) * sh.height))
    out.save("/tmp/armor3d.png")
    for n in ("obsidian",): layers(n)[0].resize((512, 256), Image.NEAREST).save("/tmp/l1.png")
