/** Skins: compiles the /skin logic against Bukkit stand-ins and runs it; also sanity-checks the resource pack. Needs javac for the first test. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");

const PL = path.join(__dirname, "..", "cosmetics", "plugin");
const SK = path.join(__dirname, "..", "skins");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

function javaFiles(dir, acc = []) {
  for (const f of fs.readdirSync(dir)) { const p = path.join(dir, f); fs.statSync(p).isDirectory() ? javaFiles(p, acc) : p.endsWith(".java") && acc.push(p); }
  return acc;
}
function pngSize(file) {
  const b = fs.readFileSync(file);
  assert.strictEqual(b.subarray(1, 4).toString(), "PNG", file + " is not a PNG");
  return [b.readUInt32BE(16), b.readUInt32BE(20)];
}

test("/skin logic (apply, reset, worn, permissions)", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "skins-"));
  const files = [...javaFiles(path.join(PL, "test-stubs")),
    path.join(PL, "src/main/java/dev/barrapvp/cosmetics/SkinManager.java"),
    path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Skins.java")];
  execFileSync("javac", ["-d", out, ...files], { stdio: "pipe" });
  const res = execFileSync("java", ["-cp", out, "dev.barrapvp.cosmetics.Harness"], { encoding: "utf8" });
  assert.match(res, /ALL OK/);
  assert.doesNotMatch(res, /FAIL/);
});

test("resource pack is complete and consistent", () => {
  const pack = path.join(SK, "pack");
  const mc = JSON.parse(fs.readFileSync(path.join(pack, "pack.mcmeta"), "utf8")).pack;
  assert.deepStrictEqual(mc.min_format, [75, 0]);
  const ids = ["sword_frostbite", "sword_inferno", "sword_void", "sword_dragon"];
  const armor = ["aqua", "crimson", "obsidian", "royal"].map(n => "armor_" + n);
  const A = (f) => path.join(pack, "assets/barra", f);
  for (const id of ids) {
    for (const f of [`items/${id}.json`, `models/item/${id}.json`, `textures/item/${id}.png`]) assert.ok(fs.existsSync(A(f)), f);
    assert.deepStrictEqual(pngSize(A(`textures/item/${id}.png`)), [32, 32], id + " should be 32x32");
  }
  for (const a of armor) {
    for (const f of [`equipment/${a}.json`, `textures/entity/equipment/humanoid/${a}.png`, `textures/entity/equipment/humanoid_leggings/${a}.png`]) assert.ok(fs.existsSync(A(f)), f);
    // armour layers must keep the 2:1 shape of vanilla's 64x32 (we use 128x64) or the UVs would be wrong
    for (const layer of ["humanoid", "humanoid_leggings"]) {
      const [w, h] = pngSize(A(`textures/entity/equipment/${layer}/${a}.png`));
      assert.ok(w === 2 * h && w % 64 === 0, `${a} ${layer} is ${w}x${h}, must be 64x32 scaled by a whole number`);
    }
    for (const piece of ["helmet", "chestplate", "leggings", "boots"]) {
      for (const f of [`items/${a}_${piece}.json`, `models/item/${a}_${piece}.json`, `textures/item/${a}_${piece}.png`]) assert.ok(fs.existsSync(A(f)), f);
      assert.deepStrictEqual(pngSize(A(`textures/item/${a}_${piece}.png`)), [32, 32]);
    }
  }
  // the plugin's skin catalogue == what the pack has == what the store sells
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Skins.java"), "utf8");
  const plugin = [...src.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  assert.deepStrictEqual(plugin.sort(), [...ids, ...armor].sort());
  const cat = JSON.parse(fs.readFileSync(path.join(__dirname, "..", "catalog.json"), "utf8"));
  const items = (cat.items || cat).map(i => i.id);
  for (const id of plugin) assert.ok(items.includes(id), "store catalogue is missing " + id);
});

test("shipped pack zip matches the pack folder and its .sha1 file", () => {
  const crypto = require("node:crypto");
  const zip = fs.readFileSync(path.join(SK, "BarraSkins-pack.zip"));
  const want = fs.readFileSync(path.join(SK, "BarraSkins-pack.sha1"), "utf8").trim();
  assert.strictEqual(crypto.createHash("sha1").update(zip).digest("hex"), want, "BarraSkins-pack.sha1 is stale - run python3 skins/tools/build_pack.py");
  const names = execFileSync("python3", ["-c", "import zipfile,sys;print('\\n'.join(sorted(zipfile.ZipFile(sys.argv[1]).namelist())))", path.join(SK, "BarraSkins-pack.zip")], { encoding: "utf8" }).trim().split("\n");
  const onDisk = [];
  (function walk(d) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); fs.statSync(p).isDirectory() ? walk(p) : onDisk.push(path.relative(path.join(SK, "pack"), p).split(path.sep).join("/")); } })(path.join(SK, "pack"));
  assert.deepStrictEqual(names, onDisk.sort());
});

test("the in-game board picture is in the pack: 1:2 texture, double-sided plane, centred", () => {
  const A = (f) => path.join(SK, "pack/assets/barra", f);
  const [w, h] = pngSize(A("textures/item/poster.png"));
  assert.strictEqual(h, 2 * w, "poster must be exactly 1:2 or the board is stretched");
  assert.ok(w % 16 === 0 && h % 16 === 0, "dimensions should divide by 16 so mipmaps stay clean");
  assert.ok(w <= 2400, "keep the poster texture small enough for every client");
  const m = JSON.parse(fs.readFileSync(A("models/item/poster.json"), "utf8"));
  const el = m.elements[0];
  assert.deepStrictEqual([el.to[0] - el.from[0], el.to[1] - el.from[1], el.to[2] - el.from[2]], [16, 32, 0], "16 wide x 32 tall flat plane");
  assert.strictEqual(el.from[1] + el.to[1], 16, "centred vertically on the entity");
  assert.deepStrictEqual(Object.keys(el.faces).sort(), ["north", "south"]);
  assert.deepStrictEqual(el.faces.north.uv, [16, 0, 0, 16], "back face mirrored so it reads correctly from behind");
  assert.strictEqual(JSON.parse(fs.readFileSync(A("items/poster.json"), "utf8")).model.model, "barra:item/poster");
  const board = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Board.java"), "utf8");
  assert.ok(board.includes('MODEL = "barra:poster"'));
});
