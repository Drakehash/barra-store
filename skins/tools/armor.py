"""Armour icons (16x16) and equipment layers (64x32) for four palettes."""
from PIL import Image
import random

PAL = {
 "aqua":     dict(O=(10,35,60),  H=(150,235,255), M=(40,160,215), D=(20,95,160),  A=(255,255,255)),
 "crimson":  dict(O=(50,5,10),   H=(245,110,100), M=(190,30,40),  D=(110,10,25),  A=(255,205,90)),
 "obsidian": dict(O=(10,4,20),   H=(120,70,190),  M=(55,28,100),  D=(28,12,55),   A=(215,140,255)),
 "royal":    dict(O=(80,45,0),   H=(255,245,160), M=(250,200,45), D=(180,120,10), A=(220,35,50)),
}

T = {
"helmet": [
"................",
"................",
"....OOOOOOOO....",
"...OHHHHMMMMO...",
"..OHHMMMMMMDDO..",
"..OHMMMMMMMMDO..",
"..OHMMMAAMMMDO..",
"..OHMMMAAMMMDO..",
"..OHMMMMMMMMDO..",
"..OHMMO..OMMDO..",
"..OMMDO..ODDDO..",
"..OODDO..OOOOO..",
"...OOO..........",
"................",
"................",
"................"],
"chestplate": [
"................",
"..OOOO....OOOO..",
".OHHMMO..OMMDDO.",
".OHMMMOOOOMMMDO.",
".OHMMMMMMMMMMDO.",
"..OOMMMAAMMMOO..",
"...OMMMAAMMMDO..",
"...OMMMMMMMMDO..",
"...OHMMMMMMMDO..",
"...OHMMMMMMMDO..",
"...OMMMMMMMDDO..",
"...OMMMMMMMDDO..",
"...ODDDDDDDDDO..",
"....OOOOOOOOO...",
"................",
"................"],
"leggings": [
"................",
"...OOOOOOOOOO...",
"...OHHMMMMMDO...",
"...OHMMMAAMDO...",
"...OHMMMMMMDO...",
"...OHMMMMMMDO...",
"...OHMMOOMMDO...",
"...OHMMO.OMDO...",
"...OHMMO.OMDO...",
"...OHMMO.OMDO...",
"...OMMDO.ODDO...",
"...OMMDO.ODDO...",
"...OODDO.OODO...",
"....OOO...OOO...",
"................",
"................"],
"boots": [
"................",
"................",
"................",
"................",
"..OOOO....OOOO..",
"..OHMDO..OHMDO..",
"..OHMDO..OHMDO..",
"..OHMDO..OHMDO..",
"..OHMDO..OHMDO..",
".OHMMDO..OHMMDO.",
".OHAMMDOOHAMMDO.",
".OMMMMDDOMMMMDDO",
".ODDDDDDODDDDDDO",
"..OOOOOO.OOOOOO.",
"................",
"................"],
}

def icon(piece, pal):
    P = PAL[pal]; rows = T[piece]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), piece
    im = Image.new("RGBA", (16,16), (0,0,0,0))
    for y, r in enumerate(rows):
        for x, c in enumerate(r):
            if c in P: im.putpixel((x,y), P[c] + (255,))
    return im

def shade(c, k): return tuple(max(0, min(255, int(v*k))) for v in c[:3])

def face(im, x0, y0, w, h, P, rnd, accent=False):
    """plated face: lit top/left, dark bottom/right, rivets, optional gem."""
    for y in range(h):
        for x in range(w):
            base = P["M"]
            if y == 0 or x == 0: base = P["H"]
            elif y == h-1 or x == w-1: base = P["D"]
            elif (x+y) % 5 == 0 and rnd.random() < .5: base = shade(P["M"], 1.12)
            elif rnd.random() < .12: base = shade(P["M"], .9)
            im.putpixel((x0+x, y0+y), base + (255,))
    if w >= 6 and h >= 6:
        for (rx, ry) in ((1,1),(w-2,1),(1,h-2),(w-2,h-2)):
            im.putpixel((x0+rx, y0+ry), P["O"] + (255,))
    if accent and w >= 6 and h >= 4:
        cx, cy = x0 + w//2 - 1, y0 + h//2 - 1
        for dx in (0,1):
            for dy in (0,1): im.putpixel((cx+dx, cy+dy), P["A"] + (255,))

def layer(pal, leggings):
    P = PAL[pal]; rnd = random.Random(hash(pal) & 0xffff or 1)
    rnd = random.Random(sum(map(ord, pal)) + (7 if leggings else 0))
    im = Image.new("RGBA", (64,32), (0,0,0,0))
    if not leggings:
        # head: top, bottom, right, front, left, back
        for (x,y,w,h,a) in ((8,0,8,8,0),(16,0,8,8,0),(0,8,8,8,0),(8,8,8,8,1),(16,8,8,8,0),(24,8,8,8,0)): face(im,x,y,w,h,P,rnd,a)
        # body + arms (chest)
        for (x,y,w,h,a) in ((20,16,8,4,0),(28,16,8,4,0),(16,20,4,12,0),(20,20,8,12,1),(28,20,4,12,0),(32,20,8,12,0),
                            (44,16,4,4,0),(48,16,4,4,0),(40,20,4,12,0),(44,20,4,12,0),(48,20,4,12,0),(52,20,4,12,0)): face(im,x,y,w,h,P,rnd,a)
        # boots use the leg UV (same texture area as legs in layer 1)
        for (x,y,w,h,a) in ((4,16,4,4,0),(8,16,4,4,0),(0,20,4,12,0),(4,20,4,12,0),(8,20,4,12,0),(12,20,4,12,0)):
            face(im,x,y,w,h,P,rnd,0)
        # boot cuff accent: bottom 3 rows darker/gold trim
        for yy in range(29,32):
            for xx in list(range(0,16)):
                im.putpixel((xx,yy), (P["A"] if yy==29 and xx%2==0 else P["D"]) + (255,))
    else:
        for (x,y,w,h,a) in ((20,16,8,4,0),(28,16,8,4,0),(16,20,4,12,0),(20,20,8,12,0),(28,20,4,12,0),(32,20,8,12,0)):
            # waist belt: only top 5 rows of the body region are visible for leggings
            face(im,x,y,w,h,P,rnd,0)
        for xx in range(16,40):
            for yy in (20,21):
                im.putpixel((xx,yy), (P["A"] if (xx%4==0) else P["O"]) + (255,))
        for (x,y,w,h,a) in ((4,16,4,4,0),(8,16,4,4,0),(0,20,4,12,0),(4,20,4,12,1),(8,20,4,12,0),(12,20,4,12,0)): face(im,x,y,w,h,P,rnd,a)
    return im

if __name__ == "__main__":
    sheet = Image.new("RGBA", (16*8*4+5*16, 16*8*4+64), (58,62,72,255))
    for i, p in enumerate(PAL):
        for j, pc in enumerate(T):
            sheet.alpha_composite(icon(pc, p).resize((128,128), Image.NEAREST), (16+j*144, 16+i*144))
    sheet.save("/tmp/armor_preview.png")
    l = Image.new("RGBA", (64*4*4+80, 32*4*2+48), (58,62,72,255))
    for i, p in enumerate(PAL):
        l.alpha_composite(layer(p, False).resize((256,128), Image.NEAREST), (16+i*272, 16))
        l.alpha_composite(layer(p, True).resize((256,128), Image.NEAREST), (16+i*272, 160))
    l.save("/tmp/layers_preview.png")
