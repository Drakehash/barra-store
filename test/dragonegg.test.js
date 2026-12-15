/** Runs the DragonEgg checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "dragonegg", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("DragonEgg rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "de-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/dragonegg/core/EggRules.java"), path.join(PL, "core-test/EggHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "EggHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("DragonEgg config: double health, every message key exists", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  assert.match(cfg, /^health-multiplier: 2\.0$/m);
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/dragonegg/DragonEggPlugin.java"), "utf8");
  for (const k of [...src.matchAll(/msg\([^,]+, "([a-z-]+)"\)/g)].map(m => m[1])) assert.match(cfg, new RegExp("^  " + k + ":", "m"), k);
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /main: dev\.barrapvp\.dragonegg\.DragonEggPlugin/);
  assert.match(yml, /dragonegg\.bypass:\n(.*\n)*?    default: false/);
});
