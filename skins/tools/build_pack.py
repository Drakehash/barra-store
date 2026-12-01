import json, os, shutil, zipfile, hashlib
import swords2 as swords, armor2 as armor, icons2, poster

ROOT = os.path.join(os.path.dirname(__file__), "..")
PACK = os.path.join(ROOT, "pack")
NS = "barra"
shutil.rmtree(PACK, ignore_errors=True)
def w(path, data):
    p = os.path.join(PACK, path); os.makedirs(os.path.dirname(p), exist_ok=True)
    if isinstance(data, (dict, list)):
        open(p, "w").write(json.dumps(data, indent=2))
    elif isinstance(data, bytes): open(p, "wb").write(data)
    else: data.save(p)

w("pack.mcmeta", {"pack": {"description": "BarraPVP cosmetic skins", "min_format": [75, 0], "max_format": [90, 0]}})

def item(id_, parent):
    w(f"assets/{NS}/items/{id_}.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/{id_}"}})
    w(f"assets/{NS}/models/item/{id_}.json", {"parent": parent, "textures": {"layer0": f"{NS}:item/{id_}"}})

for name in swords.T:
    id_ = f"sword_{name}"
    w(f"assets/{NS}/textures/item/{id_}.png", swords.make(name))
    item(id_, "minecraft:item/handheld")

for name in armor.SETS:
    set_id = f"armor_{name}"
    for piece in icons2.SHAPES:
        id_ = f"{set_id}_{piece}"
        w(f"assets/{NS}/textures/item/{id_}.png", icons2.icon(piece, name))
        item(id_, "minecraft:item/generated")
    l1, l2 = armor.layers(name)
    w(f"assets/{NS}/textures/entity/equipment/humanoid/{set_id}.png", l1)
    w(f"assets/{NS}/textures/entity/equipment/humanoid_leggings/{set_id}.png", l2)
    w(f"assets/{NS}/equipment/{set_id}.json", {"layers": {
        "humanoid": [{"texture": f"{NS}:{set_id}"}],
        "humanoid_leggings": [{"texture": f"{NS}:{set_id}"}]}})

# The big in-game board (/cosmetics board): one flat 1 x 2 block plane, drawn on both sides so it reads correctly from either side.
w(f"assets/{NS}/textures/item/poster.png", poster.PACK_IMAGE)
w(f"assets/{NS}/items/poster.json", {"model": {"type": "minecraft:model", "model": f"{NS}:item/poster"}})
face = lambda uv: {"uv": uv, "texture": "#0"}
w(f"assets/{NS}/models/item/poster.json", {
    "textures": {"0": f"{NS}:item/poster", "particle": f"{NS}:item/poster"},
    "elements": [{"from": [0, -8, 8], "to": [16, 24, 8], "faces": {"south": face([0, 0, 16, 16]), "north": face([16, 0, 0, 16])}}]})

out = os.path.join(ROOT, "BarraSkins-pack.zip")
with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for d, _, fs in sorted(os.walk(PACK)):
        for f in sorted(fs):
            full = os.path.join(d, f)
            z.writestr(zipfile.ZipInfo(os.path.relpath(full, PACK), (1980,1,1,0,0,0)), open(full,"rb").read(), zipfile.ZIP_DEFLATED)
print(out, hashlib.sha1(open(out,"rb").read()).hexdigest())
