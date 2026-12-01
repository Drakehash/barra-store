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
  const skins = fs.readFileSync(path.join(__dirname, "..", "skins/plugin/src/main/java/dev/barrapvp/skins/Skins.java"), "utf8");
  const cosIds = [...cos.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  const skinIds = [...skins.matchAll(/add\("([a-z_]+)"/g)].map(m => m[1]);
  for (const i of items) {
    const inC = cosIds.includes(i.id), inS = skinIds.includes(i.id);
    assert.ok(inC !== inS, `${i.id} must be handled by exactly one plugin (cosmetics=${inC}, skins=${inS})`);
  }
  assert.strictEqual(cosIds.length + skinIds.length, items.length);
});
