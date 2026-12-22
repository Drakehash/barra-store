#!/usr/bin/env python3
"""Zips the Gamble resource pack on its own, and adds it to the previous combined Aklinz pack. usage: build_packs.py <old combined zip> <out dir>"""
import json, os, sys, zipfile

SRC = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'Gamble_ResourcePack')
old, out = sys.argv[1], sys.argv[2]
os.makedirs(out, exist_ok=True)

def files(root):
    for d, _, fs in os.walk(root):
        for f in sorted(fs):
            p = os.path.join(d, f)
            yield os.path.relpath(p, root).replace(os.sep, '/'), p

def put(z, name, data):
    zi = zipfile.ZipInfo(name, (2026, 12, 23, 0, 0, 0))
    zi.compress_type = zipfile.ZIP_DEFLATED
    z.writestr(zi, data)

# on its own
alone = os.path.join(out, 'Gamble_ResourcePack.zip')
with zipfile.ZipFile(alone, 'w') as z:
    for name in ['pack.mcmeta', 'pack.png']:
        put(z, name, open(os.path.join(SRC, name), 'rb').read())
    for name, p in sorted(files(os.path.join(SRC, 'assets'))):
        put(z, 'assets/' + name, open(p, 'rb').read())

# added to the combined pack
combined = os.path.join(out, 'Aklinz_ResourcePack_Combined_Gamble_2026-12-23.zip')
with zipfile.ZipFile(old) as zo, zipfile.ZipFile(combined, 'w') as z:
    names = zo.namelist()
    if any(n.startswith('assets/gamble/') for n in names):
        raise SystemExit('the old pack already has a gamble namespace')
    meta = json.loads(zo.read('pack.mcmeta'))
    meta['pack']['description'] = 'Aklinz combined + Christmas hats + Gamble tables: Power Tools, UnstableLands, The Depths, cards, chips and revolver'
    put(z, 'pack.mcmeta', json.dumps(meta, indent=1))
    for n in names:
        if n == 'pack.mcmeta' or n.endswith('/'):
            continue
        put(z, n, zo.read(n))
    for name, p in sorted(files(os.path.join(SRC, 'assets'))):
        put(z, 'assets/' + name, open(p, 'rb').read())

# check both
for path in (alone, combined):
    with zipfile.ZipFile(path) as z:
        assert z.testzip() is None
        names = z.namelist()
        assert len(names) == len(set(names)), 'duplicate entries in ' + path
        assert 'pack.mcmeta' in names and 'pack.png' in names
        for n in names:
            if n.endswith('.json') or n.endswith('.mcmeta'):
                json.loads(z.read(n))
        g = [n for n in names if n.startswith('assets/gamble/')]
        print(os.path.basename(path), len(names), 'files,', len(g), 'of them Gamble,', os.path.getsize(path), 'bytes')
