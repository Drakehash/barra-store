/** Runs the SmpGate rule checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "smpgate", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("SmpGate core rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "sg-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/smpgate/core/Gate.java"), path.join(PL, "core-test/GateHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "GateHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("SmpGate config, messages and commands line up", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/smpgate/SmpGatePlugin.java"), "utf8");
  for (const k of [...src.matchAll(/getConfig\(\)\.get(?:String|Boolean|Long|StringList|Location)\("([a-z-]+)"/g)].map(m => m[1]))
    assert.match(cfg, new RegExp("^" + k + ":", "m"), k + " missing from config.yml");
  for (const k of [...src.matchAll(/msg\("([a-z-]+)"/g)].map(m => m[1]))
    assert.match(cfg, new RegExp("^  " + k + ":", "m"), "message " + k + " missing");
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(cfg, /realms:\n  vanilla:\n    name: .*\n    worlds:\n      - vanilla\n/, "vanilla realm");
  for (const c of ["smp", "vanilla", "lobby", "smpgate"]) assert.match(yml, new RegExp("\\n  " + c + ":"), c);
  assert.match(yml, /main: dev\.barrapvp\.smpgate\.SmpGatePlugin/);
});
