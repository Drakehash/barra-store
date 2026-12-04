/** Runs the SmpLink portal/respawn logic checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");

const PL = path.join(__dirname, "..", "smplink", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("SmpLink core logic", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "sl-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/smplink/core/Links.java"), path.join(PL, "core-test/LinksHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "LinksHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("SmpLink config keys match what the plugin reads", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/smplink/SmpLinkPlugin.java"), "utf8");
  const read = [...src.matchAll(/getConfig\(\)\.get(?:String|Boolean)\("([a-z-]+)"/g)].map(m => m[1]);
  assert.ok(read.length >= 6);
  for (const k of read) assert.match(cfg, new RegExp("^" + k + ":", "m"), k + " missing from config.yml");
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /main: dev\.barrapvp\.smplink\.SmpLinkPlugin/);
  assert.match(yml, /\n  smplink:/);
  const wf = fs.readFileSync(path.join(__dirname, "..", ".github/workflows/build.yml"), "utf8");
  assert.match(wf, /smplink\/plugin\/target\/SmpLink\.jar/);
});
