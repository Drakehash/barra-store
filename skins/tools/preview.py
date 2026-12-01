import sys; sys.path.insert(0, ".")
from PIL import Image
import swords2, icons2, armor2, render3d
sets = list(armor2.SETS)
cols = [16]
rowh = 440
W = 16 + 4 * 400 + 16
im = Image.new("RGBA", (W, 300 + 4 * rowh), (46, 50, 62, 255))
for i, n in enumerate(swords2.T):
    im.alpha_composite(swords2.make(n).resize((256, 256), Image.NEAREST), (24 + i * 384, 20))
for j, n in enumerate(sets):
    y = 300 + j * rowh
    for i, p in enumerate(icons2.SHAPES):
        im.alpha_composite(icons2.icon(p, n).resize((96, 96), Image.NEAREST), (16 + (i % 2) * 104, y + 8 + (i // 2) * 104))
    a, b = armor2.layers(n)
    sh = render3d.sheet(a, b, size=(380, 440), scale=11)
    im.alpha_composite(sh.crop((0, 0, 380, 440)), (232, y))
    im.alpha_composite(sh.crop((380, 0, 760, 440)), (232 + 380, y))
im.convert("RGB").save(sys.argv[1] if len(sys.argv) > 1 else "/tmp/preview_full.png")
