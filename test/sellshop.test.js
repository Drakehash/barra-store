/** Runs the SellShop checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "sellshop", "plugin");
const SRC = path.join(PL, "src/main/java/dev/barrapvp/sellshop");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("SellShop rules, prices and the shipped config", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "ss-"));
  const core = fs.readdirSync(path.join(SRC, "core")).filter(f => f.endsWith(".java")).map(f => path.join(SRC, "core", f));
  execFileSync("javac", ["-d", out, ...core, path.join(PL, "core-test/SellHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "SellHarness", path.join(PL, "src/main/resources/config.yml")], { encoding: "utf8" }), /ALL OK/);
});

/** The text of a top-level section of config.yml (everything indented under "name:"). */
function section(cfg, name) {
  const m = cfg.match(new RegExp("^" + name + ":[^\\n]*\\n((?:[ \\t]+[^\\n]*\\n|[ \\t]*\\n)*)", "m"));
  assert.ok(m, "config.yml has a " + name + ": section");
  return m[1];
}

test("SellShop: every config key the code reads exists, and the files agree", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const java = fs.readdirSync(SRC).filter(f => f.endsWith(".java")).map(f => fs.readFileSync(path.join(SRC, f), "utf8")).join("\n");

  // messages.<key>: msg(sender, "key", ...)
  const msgKeys = new Set([...java.matchAll(/\bmsg\(\s*[A-Za-z_.()]+\s*,\s*"([a-z-]+)"/g)].map(m => m[1]));
  assert.ok(msgKeys.size >= 10, "found the message keys the code uses: " + [...msgKeys]);
  for (const k of msgKeys) assert.match(section(cfg, "messages"), new RegExp("^  " + k + ":", "m"), "messages." + k);

  // gui.* / lore.* / settings.* paths written out in full
  const paths = new Set([...java.matchAll(/"((?:gui|lore|settings|shop|dynamic-pricing)\.[a-z-]+)"/g)].map(m => m[1]));
  assert.ok(paths.size >= 20, "found the gui, lore and settings paths: " + paths.size);
  for (const p of paths) {
    const [top, key] = p.split(".");
    assert.match(section(cfg, top), new RegExp("^  " + key + ":", "m"), p);
  }
  for (const k of ["enabled", "full-price-amount", "step-size", "drop-percent-per-step", "minimum-percent", "recover-per-minute"]) {
    assert.match(section(cfg, "dynamic-pricing"), new RegExp("^  " + k + ":", "m"), "dynamic-pricing." + k);
    assert.ok(java.includes('"' + k + '"'), "the code reads dynamic-pricing." + k);
  }
  for (const k of ["left", "right", "shift"]) assert.match(section(cfg, "shop"), new RegExp("^    " + k + ":", "m"), "shop.click-amounts." + k);
  assert.match(java, /"messages\.prefix"/);
  assert.match(section(cfg, "messages"), /^  prefix:/m);

  // Maven filters resources: nothing may look like a placeholder, and plugin.yml only has the version one
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.doesNotMatch(cfg, /\$\{|@/, "config.yml has no ${...} or @ for Maven to replace");
  assert.deepStrictEqual([...yml.matchAll(/\$\{[^}]*\}/g)].map(m => m[0]), ["${project.version}"]);
  assert.doesNotMatch(yml, /@/);

  // plugin.yml
  assert.match(yml, /^main: dev\.barrapvp\.sellshop\.SellShopPlugin$/m);
  assert.match(yml, /^name: SellShop$/m);
  assert.match(yml, /softdepend: *\[[^\]]*Vault/m);
  assert.match(yml, /loadbefore: *\[[^\]]*SimpleShop[^\]]*BarraShop/m);
  assert.match(yml, /^commands:\n  sell:/m);
  assert.match(yml, /^  shop:\n    description: Buy /m);
  assert.match(yml, /aliases: \[sellshop\]/);
  assert.match(yml, /sellshop\.use:/);
  assert.match(yml, /sellshop\.buy:/);
  assert.match(yml, /sellshop\.admin:/);
  assert.ok(fs.existsSync(path.join(SRC, "SellShopPlugin.java")));
});

test("SellShop: the same owner and a config that matches the builds", () => {
  const pom = fs.readFileSync(path.join(PL, "pom.xml"), "utf8");
  assert.match(pom, /<artifactId>SellShop<\/artifactId>/);
  assert.match(pom, /<finalName>SellShop<\/finalName>/);
  const wf = fs.readFileSync(path.join(__dirname, "..", ".github", "workflows", "build.yml"), "utf8");
  assert.match(wf, /mvn -B -f sellshop\/plugin\/pom\.xml package/);
  assert.match(wf, /path: sellshop\/plugin\/target\/SellShop\.jar/);
});
