/** Runs the OriginTweaks checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "origintweaks", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("OriginTweaks rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "ot-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/origintweaks/core/Multipliers.java"), path.join(PL, "core-test/MultipliersHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "MultipliersHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("OriginTweaks config: dwarf x2 fall damage in the SMP worlds", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  assert.match(cfg, /fall-damage-multiplier:\n  dwarf: 2\.0\n/);
  for (const w of ["smp3", "underworld", "the_depths"]) assert.match(cfg, new RegExp("\\n  - " + w + "\\n"));
  assert.match(fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8"), /main: dev\.barrapvp\.origintweaks\.OriginTweaksPlugin/);
});
