/** Compiles the BarraSkins plugin against Bukkit stand-ins and runs its logic checks; also sanity-checks the resource pack. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");

const SK = path.join(__dirname, "..", "skins");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("BarraSkins plugin logic", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "skins-"));
  const files = [];
  (function walk(d) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); fs.statSync(p).isDirectory() ? walk(p) : p.endsWith(".java") && files.push(p); } })(path.join(SK, "plugin/test-stubs"));
  (function walk(d) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); fs.statSync(p).isDirectory() ? walk(p) : p.endsWith(".java") && files.push(p); } })(path.join(SK, "plugin/src/main/java"));
  execFileSync("javac", ["-d", out, ...files], { stdio: "pipe" });
  const res = execFileSync("java", ["-cp", out, "dev.barrapvp.skins.Harness"], { encoding: "utf8" });
  assert.match(res, /ALL OK/);
  assert.doesNotMatch(res, /FAIL/);
});

test("resource pack is complete and consistent", () => {
  const pack = path.join(SK, "pack");
  const mc = JSON.parse(fs.readFileSync(path.join(pack, "pack.mcmeta"), "utf8")).pack;
  assert.deepStrictEqual(mc.min_format, [75, 0]);
  const ids = ["sword_frostbite", "sword_inferno", "sword_void", "sword_dragon"];
  const armor = ["aqua", "crimson", "obsidian", "royal"].map(n => "armor_" + n);
  for (const id of ids) for (const f of [`items/${id}.json`, `models/item/${id}.json`, `textures/item/${id}.png`]) assert.ok(fs.existsSync(path.join(pack, "assets/barra", f)), f);
  for (const a of armor) {
    for (const f of [`equipment/${a}.json`, `textures/entity/equipment/humanoid/${a}.png`, `textures/entity/equipment/humanoid_leggings/${a}.png`]) assert.ok(fs.existsSync(path.join(pack, "assets/barra", f)), f);
    for (const piece of ["helmet", "chestplate", "leggings", "boots"]) for (const f of [`items/${a}_${piece}.json`, `models/item/${a}_${piece}.json`, `textures/item/${a}_${piece}.png`]) assert.ok(fs.existsSync(path.join(pack, "assets/barra", f)), f);
  }
  // every skin in the plugin catalogue exists in the pack and in the store catalogue
  const src = fs.readFileSync(path.join(SK, "plugin/src/main/java/dev/barrapvp/skins/Skins.java"), "utf8");
  const plugin = [...src.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  assert.deepStrictEqual(plugin.sort(), [...ids, ...armor].sort());
  const cat = JSON.parse(fs.readFileSync(path.join(__dirname, "..", "catalog.json"), "utf8"));
  const items = (cat.items || cat).map(i => i.id);
  for (const id of plugin) assert.ok(items.includes(id), "store catalogue is missing " + id);
});
