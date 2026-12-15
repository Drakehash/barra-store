/** Runs the GearSets rule checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "gearsets", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("GearSets core rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "gs-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/gearsets/core/Rules.java"), path.join(PL, "core-test/RulesHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "RulesHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("GearSets config, messages and commands line up", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/gearsets/GearSetsPlugin.java"), "utf8");
  for (const k of [...src.matchAll(/getConfig\(\)\.get(?:String|Boolean|Long|StringList)\("([a-z-]+)"/g)].map(m => m[1]))
    assert.match(cfg, new RegExp("^" + k + ":", "m"), k + " missing from config.yml");
  for (const k of [...src.matchAll(/msg\("([a-z-]+)"/g)].map(m => m[1]))
    assert.match(cfg, new RegExp("^  " + k + ":", "m"), "message " + k + " missing");
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /\n  gear:/); assert.match(yml, /main: dev\.barrapvp\.gearsets\.GearSetsPlugin/);
  assert.match(cfg, /load-worlds:\n  - ffa/);
});
