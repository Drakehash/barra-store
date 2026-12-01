"""32x32 sword skins: shaded blades, per-theme textures, winged guards, glints."""
import math
import numpy as np
from PIL import Image

R2 = math.sqrt(2)
T = {
 "frostbite": dict(
    blade=[(255,255,255),(178,236,255),(100,184,236),(62,128,204),(36,84,160)], line=(10,28,66), core=(230,252,255),
    guard=[(34,66,120),(80,130,200),(150,205,245)], grip=[(30,44,84),(52,76,130)], gem=((255,255,255),(110,230,255)), pommel=(150,225,255)),
 "inferno": dict(
    blade=[(255,246,170),(255,196,70),(244,116,22),(204,48,12),(134,24,8)], line=(46,6,4),  core=(255,230,120),
    guard=[(60,30,26),(140,76,52),(235,140,70)], grip=[(70,22,14),(118,40,22)], gem=((255,250,190),(255,150,30)), pommel=(255,170,40)),
 "void": dict(
    blade=[(212,150,255),(148,88,222),(84,40,152),(38,16,80),(22,8,50)], line=(6,2,18), core=(214,140,255),
    guard=[(20,14,38),(58,40,96),(120,92,180)], grip=[(22,16,40),(44,30,74)], gem=((246,214,255),(190,110,255)), pommel=(200,115,255)),
 "dragon": dict(
    blade=[(255,252,196),(255,224,86),(244,176,22),(206,124,6),(140,80,0)], line=(58,28,0), core=(255,244,160),
    guard=[(126,70,4),(222,160,24),(255,232,120)], grip=[(96,34,22),(150,60,34)], gem=((255,215,215),(235,35,55)), pommel=(226,40,52)),
}

def make(theme):
    P = T[theme]; img = np.zeros((32, 32, 4), np.uint8)
    L = np.zeros((32, 32), np.int8)            # 0 none, 1 blade, 2 guard, 3 grip, 4 pommel
    col = {}
    def coords(x, y):
        s, t = x + .5, 32 - (y + .5); return (s + t) / R2, (s - t) / R2
    def wblade(a):
        if a < 16 or a > 44.6: return -1
        if a < 37: return 3.05 - 0.3 * max(0, 19 - a) / 3
        return 3.05 * (44.6 - a) / 7.6
    for y in range(32):
        for x in range(32):
            a, p = coords(x, y)
            w = wblade(a)
            if w > 0 and abs(p) <= w:
                u = p / w; L[y, x] = 1
                # shading bands
                if u < -.62: c = P["blade"][0]
                elif u < -.2: c = P["blade"][1]
                elif u < .2: c = P["blade"][3] if abs(p) > .7 else P["core"]
                elif u < .62: c = P["blade"][2]
                else: c = P["blade"][4]
                if -.2 <= u < .2 and abs(p) > .7: c = P["blade"][3]
                col[(x, y)] = c
                continue
            # guard: winged cross-piece
            g = abs(p)
            if g <= 8.3:
                lo = 13.0 + (g - 3.2) * .08 if g > 3.2 else 12.8
                hi = 15.6 + max(0, g - 3.2) * .30
                if g > 3.2: lo = 13.2 + (g - 3.2) * .12
                if lo <= a <= hi:
                    L[y, x] = 2
                    k = 2 if (a - lo) < 1.0 else (1 if (a - lo) < 2.2 else 0)
                    col[(x, y)] = P["guard"][k if p < 0 else max(0, k - 1)]
                    continue
            # grip
            if 6.5 <= a < 13 and abs(p) <= 1.75:
                L[y, x] = 3
                wrap = int((a - 6.5) / 1.35) % 2
                col[(x, y)] = P["grip"][wrap] if p > -.6 else tuple(min(255, v + 28) for v in P["grip"][wrap])
                continue
            # pommel
            if (a - 4.9) ** 2 + p * p <= 2.4 ** 2:
                L[y, x] = 4; col[(x, y)] = P["pommel"] if p < 0.4 else tuple(int(v * .7) for v in P["pommel"])
    # ---- theme textures on blade
    rnd = np.random.RandomState(sum(map(ord, theme)))
    for (x, y), c in list(col.items()):
        if L[y, x] != 1: continue
        a, p = coords(x, y); n = rnd.rand()
        if theme == "frostbite":
            if n < .10: col[(x, y)] = P["blade"][0]
            elif (int(a * 1.7) + int((p + 9) * 1.7)) % 7 == 0: col[(x, y)] = tuple(min(255, v + 25) for v in c)
        elif theme == "inferno":
            band = math.sin(a * .85 + p * .6)
            if band > .55: col[(x, y)] = P["blade"][1] if abs(p) > .7 else P["core"]
            elif band < -.7: col[(x, y)] = P["blade"][3]
            if n < .05: col[(x, y)] = P["blade"][0]
        elif theme == "void":
            if n < .04: col[(x, y)] = P["blade"][0]
            ck = math.sin(a * 1.9 + math.sin(a * .5) * 2) * 1.3
            if abs(p - ck) < .55 and a > 19: col[(x, y)] = P["core"]
            elif abs(p + 1.6 - ck) < .4: col[(x, y)] = P["blade"][4]
        elif theme == "dragon":
            if abs(p) < .5 and 19 < a < 35 and int(a) % 4 in (0, 1): col[(x, y)] = P["line"]   # engraved runes
            if n < .06: col[(x, y)] = P["blade"][0]
    # ---- compose with outline
    def inside(x, y): return 0 <= x < 32 and 0 <= y < 32 and L[y, x] != 0
    for y in range(32):
        for x in range(32):
            if L[y, x]: img[y, x] = col[(x, y)] + (255,)
    for y in range(32):
        for x in range(32):
            if not L[y, x] and any(inside(x + dx, y + dy) for dx, dy in ((1,0),(-1,0),(0,1),(0,-1))):
                img[y, x] = P["line"] + (255,)
    # inner separation line between guard and blade/grip
    for y in range(32):
        for x in range(32):
            if L[y, x] in (2,) and any(0 <= x+dx < 32 and 0 <= y+dy < 32 and L[y+dy, x+dx] in (1, 3, 4) for dx, dy in ((1,0),(-1,0),(0,1),(0,-1))):
                img[y, x] = tuple(int(v * .55) for v in img[y, x][:3]) + (255,)
    def put(x, y, c):
        if 0 <= x < 32 and 0 <= y < 32: img[y, x] = tuple(c) + (255,)
    def blob(x, y, c, r=1):
        for dy in range(-r, r + 1):
            for dx in range(-r, r + 1):
                if abs(dx) + abs(dy) <= r: put(x + dx, y + dy, c)
    # gem on guard + pommel highlight
    cx = int(round(14.5 / R2 * 1)); 
    gx, gy = None, None
    best = 9
    for y in range(32):
        for x in range(32):
            a, p = coords(x, y)
            d = (a - 14.6) ** 2 + p * p
            if d < best: best, gx, gy = d, x, y
    blob(gx, gy, P["gem"][1], 1); put(gx, gy, P["gem"][0])
    # glints / theme effects
    def sparkle(x, y, c=(255, 255, 255), r=2):
        put(x, y, c)
        for k in range(1, r + 1):
            for dx, dy in ((k,0),(-k,0),(0,k),(0,-k)): put(x + dx, y + dy, tuple(int(v * (1 - .3 * k)) for v in c))
    def ap(a, p): return int((a + p) / R2), int(32 - (a - p) / R2)
    if theme == "frostbite":
        sparkle(*ap(33, -6.2), r=2); sparkle(*ap(25, 6.5), r=1); sparkle(*ap(41, -4.8), r=1)
        for (a, p) in ((20, -7), (29, 6), (37, 5), (10, 5), (22, 8)): put(*ap(a, p), (200, 242, 255))
    elif theme == "inferno":
        flames = [(27,3,(255,170,40)),(28,2,(255,210,80)),(26,2,(255,110,20)),(29,5,(255,150,30)),(24,1,(255,130,20)),(30,3,(255,220,110)),(27,1,(255,236,150)),(23,3,(255,100,20))]
        for x, y, c in flames: put(x, y, c)
        for (a, p) in ((20, 6.5), (27, -6), (34, 6), (9, 5)): put(*ap(a, p), (255, 150, 30))
    elif theme == "void":
        for (a, p, c) in ((38,-5.5,(215,150,255)),(30,6.5,(150,90,225)),(22,-6.5,(190,120,255)),(26,7.5,(215,150,255)),(34,-6.5,(150,90,225)),(42,4.5,(190,120,255)),(18,6.5,(150,90,225))): put(*ap(a, p), c)
        sparkle(*ap(31, -6.5), (230, 190, 255), 1); sparkle(*ap(37, 5.5), (200, 140, 255), 1)
    else:
        sparkle(*ap(32, 6.0), (255, 255, 220)); sparkle(*ap(24, -6.5), (255, 255, 230), 1); sparkle(*ap(40, -5), (255, 255, 220), 1)
        for (a, p) in ((20, 7), (28, -7), (36, 6), (9, -4)): put(*ap(a, p), (255, 240, 150))
    return Image.fromarray(img, "RGBA")

if __name__ == "__main__":
    sheet = Image.new("RGBA", (4 * 32 * 8 + 5 * 16, 32 * 8 + 32), (56, 60, 72, 255))
    for i, n in enumerate(T):
        sheet.alpha_composite(make(n).resize((256, 256), Image.NEAREST), (16 + i * 272, 16))
    sheet.save("/tmp/swords32.png")
