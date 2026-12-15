/** Runs the OpLock checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "oplock", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("OpLock rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "ol-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/oplock/core/Guard.java"), path.join(PL, "core-test/GuardHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "GuardHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("OpLock config: all five SMP worlds, bypass is a named LP perm, message keys exist", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  for (const w of ["smp3", "smp3_nether", "smp3_the_end", "underworld", "the_depths"]) assert.match(cfg, new RegExp("^  - " + w + "$", "m"), w);
  assert.match(cfg, /oplock\.bypass true/);
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/oplock/OpLockPlugin.java"), "utf8");
  for (const k of [...src.matchAll(/msg\([^,]+, "([a-z-]+)"\)/g)].map(m => m[1])) assert.match(cfg, new RegExp("^  " + k + ":", "m"), k);
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /main: dev\.barrapvp\.oplock\.OpLockPlugin/);
  assert.match(yml, /depend: \[LuckPerms\]/);
  assert.match(yml, /oplock\.bypass:\n(.*\n)*?    default: false/);
  assert.match(src, /getPermissionMap\(\)\.get\("oplock\.bypass"\)/);
});
