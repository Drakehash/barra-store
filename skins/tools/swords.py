"""Procedural 16x16 sword skins: one shared silhouette, four hand-tuned palettes + decorations."""
from PIL import Image

def blank(): return [[None]*16 for _ in range(16)]

def sword_base(P, style):
    g = blank()
    # blade runs from lower-left (grip) to upper-right (tip) along x+y=15
    for t in range(5, 15):                       # t = x coordinate along the blade
        x, y = t, 15 - t
        tip = t >= 13
        for d in (-1, 0, 1):
            px, py = x + (d if d > 0 else 0), y + (d if d < 0 else 0)
            # d offsets move perpendicular: +1 -> (x+1,y)... keep a 3-wide diagonal band
        # centre line + two sides
        cx, cy = x, y
        g[cy][cx] = P["mid"]
        if not tip:
            if cx + 1 < 16: g[cy][cx + 1] = P["dark"]          # lower/right edge
            if cy - 1 >= 0: g[cy - 1][cx] = P["light"]         # upper/left edge
    # outline around blade
    out = blank()
    for y in range(16):
        for x in range(16):
            if g[y][x]:
                for dx, dy in ((1,0),(-1,0),(0,1),(0,-1)):
                    nx, ny = x+dx, y+dy
                    if 0 <= nx < 16 and 0 <= ny < 16 and not g[ny][nx]: out[ny][nx] = P["line"]
    for y in range(16):
        for x in range(16):
            if not g[y][x] and out[y][x]: g[y][x] = out[y][x]
    # crossguard: perpendicular band at t=4..5 (direction (1,1))
    gx, gy = 4, 11
    for k in range(-2, 3):
        x, y = gx + k, gy + k
        if 0 <= x < 16 and 0 <= y < 16:
            g[y][x] = P["guard"]
            for dx, dy in ((1,0),(0,1)):
                if 0 <= x+dx < 16 and 0 <= y+dy < 16 and (g[y+dy][x+dx] is None or g[y+dy][x+dx] == P["line"]): g[y+dy][x+dx] = P["guard2"]
    # grip + pommel
    for (x, y) in ((3,12),(2,13)): g[y][x] = P["grip"]
    g[14][1] = P["pommel"]; g[13][1] = P["line"]; g[14][2] = P["line"]; g[15][1] = P["line"]; g[14][0] = P["line"]
    g[13][2] = P["grip"]
    return g

def put(g, pts, col):
    for x, y in pts:
        if 0 <= x < 16 and 0 <= y < 16: g[y][x] = col

PAL = {
  "frostbite": dict(line=(20,40,70), dark=(90,160,220), mid=(160,225,250), light=(235,252,255), guard=(70,110,170), guard2=(40,70,120), grip=(60,90,130), pommel=(150,220,255)),
  "inferno":   dict(line=(60,10,5),  dark=(170,30,10), mid=(245,110,20), light=(255,215,90), guard=(90,40,25), guard2=(50,20,12), grip=(80,35,20), pommel=(255,170,40)),
  "void":      dict(line=(15,5,30),  dark=(50,20,90),  mid=(105,50,170), light=(185,120,255), guard=(40,30,70), guard2=(20,12,40), grip=(35,25,55), pommel=(200,110,255)),
  "dragon":    dict(line=(70,40,0),  dark=(190,130,10), mid=(255,205,50), light=(255,246,170), guard=(215,150,20), guard2=(140,85,5), grip=(110,50,25), pommel=(220,40,40)),
}

def make(name):
    P = PAL[name]
    g = sword_base(P, name)
    if name == "frostbite":
        put(g, [(8,7),(10,5)], (255,255,255))                    # glints
        put(g, [(11,2),(12,3)], (255,255,255))
        put(g, [(7,9),(9,9)], (200,240,255))                     # frost crystals on the blade
        put(g, [(2,12),(3,11)], (120,200,255))                   # icy guard gem
    elif name == "inferno":
        put(g, [(7,8),(9,6),(11,4)], (255,240,150))              # hot core
        put(g, [(8,6),(10,4)], (200,40,10))
        put(g, [(12,1),(13,1),(14,2)], (255,160,30))             # flame licking off the tip
        put(g, [(13,0)], (255,230,120))
        put(g, [(3,11)], (255,200,60))
    elif name == "void":
        put(g, [(6,10),(8,8),(10,6),(12,4)], (20,8,40))          # dark core line
        put(g, [(9,7),(11,5)], (225,170,255))                    # energy
        put(g, [(13,3),(3,7),(10,11),(14,6)], (190,110,255))     # drifting sparks
        put(g, [(14,3)], (255,255,255))
    elif name == "dragon":
        put(g, [(7,8),(9,6),(11,4)], (255,235,110))
        # wing-shaped crossguard
        put(g, [(1,10),(2,9),(0,11)], P["guard"]); put(g, [(5,14),(6,15),(4,15)], P["guard"])
        put(g, [(1,11),(5,13)], P["guard2"])
        put(g, [(3,11)], (225,40,40))                            # ruby
        put(g, [(12,2),(13,2)], (255,255,210))
    img = Image.new("RGBA", (16,16), (0,0,0,0))
    for y in range(16):
        for x in range(16):
            if g[y][x]: img.putpixel((x,y), g[y][x] + (255,))
    return img

if __name__ == "__main__":
    import sys
    sheet = Image.new("RGBA", (4*16*12+5*16, 16*12+32), (58,62,72,255))
    for i, n in enumerate(PAL):
        im = make(n).resize((192,192), Image.NEAREST)
        sheet.alpha_composite(im, (16+i*(192+16), 16))
    sheet.save("/tmp/swords_preview.png")
