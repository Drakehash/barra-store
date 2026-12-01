"""Tiny software renderer: shows armour layer textures on a Minecraft player body so we can judge them."""
import math
import numpy as np
from PIL import Image

SKIN = (214, 168, 134)

def box_faces(cx, cy, cz, w, h, d, inflate):
    return (cx, cy, cz, w + 2*inflate, h + 2*inflate, d + 2*inflate)

def sample_face(tex, base_u, base_v, w, h, d, face, i, j, ni, nj, mirror=False):
    """Texture colour for fraction (i/ni, j/nj) of a face. tex is RGBA np array; coordinates in texture-unit space (64x32 scale)."""
    TW, TH = tex.shape[1] / 64.0, tex.shape[0] / 32.0
    fu, fv = (i + .5) / ni, (j + .5) / nj
    if mirror: fu = 1 - fu
    if face == "front":  u, v, fw, fh = base_u + d, base_v + d, w, h
    elif face == "back": u, v, fw, fh = base_u + 2*d + w, base_v + d, w, h
    elif face == "right": u, v, fw, fh = base_u, base_v + d, d, h
    elif face == "left": u, v, fw, fh = base_u + d + w, base_v + d, d, h
    elif face == "top":  u, v, fw, fh = base_u + d, base_v, w, d
    else:                u, v, fw, fh = base_u + d + w, base_v, w, d
    px = int((u + fu * fw) * TW); py = int((v + fv * fh) * TH)
    px = min(max(px, 0), tex.shape[1] - 1); py = min(max(py, 0), tex.shape[0] - 1)
    return tex[py, px]

def render(parts, yaw_deg, pitch_deg=12, scale=9, size=(360, 420), bg=(48, 52, 62)):
    """parts: list of dict(center=(x,y,z), size=(w,h,d), infl, tex(np RGBA), uv=(u,v,w,h,d), mirror, flat=color or None)"""
    Wd, Ht = size
    img = np.zeros((Ht, Wd, 4), np.uint8); img[:] = bg + (255,)
    zbuf = np.full((Ht, Wd), -1e9)
    ya, pa = math.radians(yaw_deg), math.radians(pitch_deg)
    def project(p):
        x, y, z = p
        x2 = x * math.cos(ya) + z * math.sin(ya); z2 = -x * math.sin(ya) + z * math.cos(ya)
        y2 = y * math.cos(pa) - z2 * math.sin(pa); z3 = y * math.sin(pa) + z2 * math.cos(pa)
        return x2, y2, z3
    for part in parts:
        cx, cy, cz = part["center"]; w, h, d = part["size"]; inf = part.get("infl", 0)
        W2, H2, D2 = (w + 2*inf) / 2, (h + 2*inf) / 2, (d + 2*inf) / 2
        tex = part.get("tex"); uvb = part.get("uv"); mirror = part.get("mirror", False); flat = part.get("flat")
        for face in ("front", "back", "right", "left", "top", "bottom"):
            ni, nj = {"front": (w, h), "back": (w, h), "right": (d, h), "left": (d, h), "top": (w, d), "bottom": (w, d)}[face]
            ni, nj = int(ni) * 12, int(nj) * 12
            for j in range(nj):
                for i in range(ni):
                    fu, fv = (i + .5) / ni, (j + .5) / nj
                    if face == "front":   p = (-W2 + fu * 2*W2, H2 - fv * 2*H2, D2)
                    elif face == "back":  p = (W2 - fu * 2*W2, H2 - fv * 2*H2, -D2)
                    elif face == "right": p = (-W2, H2 - fv * 2*H2, -D2 + fu * 2*D2)
                    elif face == "left":  p = (W2, H2 - fv * 2*H2, D2 - fu * 2*D2)
                    elif face == "top":   p = (-W2 + fu * 2*W2, H2, -D2 + fv * 2*D2)
                    else:                 p = (-W2 + fu * 2*W2, -H2, D2 - fv * 2*D2)
                    q = project((p[0] + cx, p[1] + cy, p[2] + cz))
                    if flat is not None: col = flat
                    else:
                        pass
                        col = sample_face(tex, uvb[0], uvb[1], w, h, d, face, i, j, ni, nj, mirror)
                        if col[3] < 128: continue
                    shade = {"front": 1.0, "back": .78, "right": .88, "left": .92, "top": 1.1, "bottom": .6}[face]
                    # simple view-dependent shading
                    c = tuple(int(min(255, v * shade)) for v in col[:3])
                    sx = int(Wd / 2 + q[0] * scale); sy = int(Ht / 2 - (q[1] - 16 * math.cos(pa)) * scale)
                    for ox in (0, 1):
                        for oy in (0, 1):
                            X, Y = sx + ox, sy + oy
                            if 0 <= X < Wd and 0 <= Y < Ht and q[2] > zbuf[Y, X]:
                                zbuf[Y, X] = q[2]; img[Y, X] = c + (255,)
    return Image.fromarray(img, "RGBA")

def body_parts(layer1, layer2, pieces):
    """pieces: set of 'helmet','chestplate','leggings','boots'. Player: y up, front = +z, player's right = -x."""
    L1 = np.array(layer1); L2 = np.array(layer2)
    P = []
    P += [dict(center=(0, 28, 0), size=(8, 8, 8), flat=SKIN), dict(center=(0, 18, 0), size=(8, 12, 4), flat=(60, 120, 170)),
          dict(center=(-6, 18, 0), size=(4, 12, 4), flat=SKIN), dict(center=(6, 18, 0), size=(4, 12, 4), flat=SKIN),
          dict(center=(-2, 6, 0), size=(4, 12, 4), flat=(60, 60, 150)), dict(center=(2, 6, 0), size=(4, 12, 4), flat=(60, 60, 150))]
    if "leggings" in pieces:
        P += [dict(center=(0, 18, 0), size=(8, 12, 4), infl=.5, tex=L2, uv=(16, 16, 8, 12, 4)),
              dict(center=(-2, 6, 0), size=(4, 12, 4), infl=.5, tex=L2, uv=(0, 16, 4, 12, 4)),
              dict(center=(2, 6, 0), size=(4, 12, 4), infl=.5, tex=L2, uv=(0, 16, 4, 12, 4), mirror=True)]
    if "boots" in pieces:
        P += [dict(center=(-2, 6, 0), size=(4, 12, 4), infl=1, tex=L1, uv=(0, 16, 4, 12, 4)),
              dict(center=(2, 6, 0), size=(4, 12, 4), infl=1, tex=L1, uv=(0, 16, 4, 12, 4), mirror=True)]
    if "chestplate" in pieces:
        P += [dict(center=(0, 18, 0), size=(8, 12, 4), infl=1, tex=L1, uv=(16, 16, 8, 12, 4)),
              dict(center=(-6, 18, 0), size=(4, 12, 4), infl=1, tex=L1, uv=(40, 16, 4, 12, 4)),
              dict(center=(6, 18, 0), size=(4, 12, 4), infl=1, tex=L1, uv=(40, 16, 4, 12, 4), mirror=True)]
    if "helmet" in pieces:
        P += [dict(center=(0, 28, 0), size=(8, 8, 8), infl=1, tex=L1, uv=(0, 0, 8, 8, 8))]
    return P

def sheet(layer1, layer2, yaws=(25, 155), size=(380, 440), scale=11):
    full = {"helmet", "chestplate", "leggings", "boots"}
    ims = [render(body_parts(layer1, layer2, full), y, size=size, scale=scale) for y in yaws]
    out = Image.new("RGBA", (size[0] * len(ims), size[1]))
    for i, im in enumerate(ims): out.paste(im, (i * size[0], 0))
    return out
