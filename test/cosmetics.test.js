/** Runs the BarraCosmetics core logic checks and verifies it covers every store cosmetic. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");

const PL = path.join(__dirname, "..", "cosmetics", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("BarraCosmetics core logic", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "cos-"));
  const files = [];
  (function walk(d) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); fs.statSync(p).isDirectory() ? walk(p) : p.endsWith(".java") && files.push(p); } })(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core"));
  files.push(path.join(PL, "core-test/CoreHarness.java"));
  execFileSync("javac", ["-d", out, ...files], { stdio: "pipe" });
  const res = execFileSync("java", ["-cp", out, "CoreHarness"], { encoding: "utf8" });
  assert.match(res, /ALL OK/);
});

test("every store cosmetic is handled by exactly one plugin", () => {
  const cat = JSON.parse(fs.readFileSync(path.join(__dirname, "..", "catalog.json"), "utf8"));
  const items = (cat.items || cat).filter(i => i.category !== "bundle");
  const cos = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Catalog.java"), "utf8");
  const skins = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Skins.java"), "utf8");
  const cosIds = [...cos.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  const skinIds = [...skins.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  for (const i of items) {
    const inC = cosIds.includes(i.id), inS = skinIds.includes(i.id);
    assert.ok(inC !== inS, `${i.id} must be handled by exactly one plugin (cosmetics=${inC}, skins=${inS})`);
  }
  assert.strictEqual(cosIds.length + skinIds.length, items.length);
});

test("chat settings: shipped config matches the code defaults and debug is declared", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const fmt = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/ChatFormat.java"), "utf8");
  const def = fmt.match(/DEFAULT = "([^"]+)"/)[1];
  assert.match(cfg, /^chat:\s*$/m);
  assert.match(cfg, /^  mode: replace\s*$/m);
  assert.ok(cfg.includes(`format: "${def}"`), "config.yml chat.format must equal ChatFormat.DEFAULT");
  assert.ok(def.includes("{message}") && def.includes("{name}"));
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /usage: \/cosmetics .*debug/);
  const main = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/CosmeticsPlugin.java"), "utf8");
  assert.match(main, /@EventHandler\(priority = EventPriority\.MONITOR\)\s+public void onChat\(AsyncChatEvent/);
  assert.ok(!/displayName\(null\)/.test(main), "must not reset other plugins' display names");
});

test("shop broadcast: config block is present, off until a link is set, plain ASCII", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  assert.match(cfg, /^broadcast:\s*$/m);
  assert.match(cfg, /^  enabled: true\s*$/m);
  assert.match(cfg, /^  url: ""\s*$/m, "must ship without a link so it never advertises a wrong address");
  assert.match(cfg, /^  interval-minutes: 10\s*$/m);
  assert.ok(/^[\x00-\x7f]*$/.test(cfg), "config.yml must stay plain ASCII (panel editors mangle other characters)");
  const main = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/CosmeticsPlugin.java"), "utf8");
  assert.ok(main.includes("ClickEvent.openUrl(url)"));
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /usage: \/cosmetics .*broadcast/);
});

test("give command: plugin bundles match the store's bundles", () => {
  const cat = JSON.parse(fs.readFileSync(path.join(__dirname, "..", "catalog.json"), "utf8"));
  const bundles = (cat.items || cat).filter(i => i.category === "bundle");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/core/Grants.java"), "utf8");
  const inJava = Object.fromEntries([...src.matchAll(/BUNDLES\.put\("([a-z_]+)", List\.of\(([^)]*)\)\)/g)]
    .map(m => [m[1], [...m[2].matchAll(/"([a-z_]+)"/g)].map(x => x[1])]));
  assert.deepEqual(Object.keys(inJava).sort(), bundles.map(b => b.id).sort());
  for (const b of bundles) assert.deepEqual(inJava[b.id], b.includes, b.id);
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /give <player>/);
  assert.match(yml, /\n  givecosmetic:/); assert.match(yml, /\n  takecosmetic:/);
  const main = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cosmetics/CosmeticsPlugin.java"), "utf8");
  for (const c of ["givecosmetic", "takecosmetic"]) assert.ok(main.includes(`getCommand("${c}").setExecutor(this)`), c + " registered");
});
