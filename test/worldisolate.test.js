/** Runs the WorldIsolate checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "worldisolate", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("WorldIsolate rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "wi-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/worldisolate/core/Isolation.java"), path.join(PL, "core-test/IsolationHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "IsolationHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("WorldIsolate config: SMPEssentials off in all three vanilla worlds", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  assert.match(cfg, /worlds:\n  - vanilla\n  - vanilla_nether\n  - vanilla_the_end\n/);
  assert.match(cfg, /plugins:\n  - SMPEssentials\n/);
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /main: dev\.barrapvp\.worldisolate\.WorldIsolatePlugin/);
  assert.match(yml, /softdepend: \[SMPEssentials/);
});
