/** Runs the MaceLimit rule checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "macelimit", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("MaceLimit core rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "ml-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/macelimit/core/Limits.java"), path.join(PL, "core-test/LimitsHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "LimitsHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("MaceLimit config matches the code default", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/macelimit/core/Limits.java"), "utf8");
  const def = [...src.match(/DEFAULT_ALLOWED = List\.of\(([^)]*)\)/)[1].matchAll(/"([a-z:_]+)"/g)].map(m => m[1]);
  const allowed = cfg.split("allowed-on-mace:")[1].split(/\n[a-z]/)[0];
  assert.deepEqual([...allowed.matchAll(/^  - ([a-z:_]+)$/gm)].map(m => m[1]), def);
  assert.match(cfg, /ignored-worlds:\n  - vanilla\n/, "vanilla world keeps normal enchanting");
  assert.match(fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8"), /main: dev\.barrapvp\.macelimit\.MaceLimitPlugin/);
});
