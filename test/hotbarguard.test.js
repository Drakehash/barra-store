/** Runs the HotbarGuard rule checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");

const PL = path.join(__dirname, "..", "hotbarguard", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("HotbarGuard core rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "hg-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/hotbarguard/core/Rules.java"), path.join(PL, "core-test/RulesHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "RulesHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("HotbarGuard config matches the code defaults and plugin.yml", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const rules = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/hotbarguard/core/Rules.java"), "utf8");
  const list = name => [...rules.match(new RegExp(name + " = List\\.of\\(([^;]*)\\);"))[1].matchAll(/"minecraft:([a-z_/]+)"/g)].map(m => m[1]);
  const section = name => [...cfg.split(name + ":")[1].split(/\n\S/)[0].matchAll(/^  - ([a-z_/]+)$/gm)].map(m => m[1]);
  assert.deepEqual(section("allowed-data"), list("DEFAULT_ALLOWED"));
  assert.deepEqual(section("banned-items"), list("DEFAULT_BANNED"));
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/hotbarguard/HotbarGuardPlugin.java"), "utf8");
  for (const k of [...src.matchAll(/getConfig\(\)\.(?:getString|getBoolean|getStringList|isList)\("([a-z-]+)"/g)].map(m => m[1]))
    assert.match(cfg, new RegExp("^" + k + ":", "m"), k + " missing from config.yml");
  const yml = fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8");
  assert.match(yml, /main: dev\.barrapvp\.hotbarguard\.HotbarGuardPlugin/);
  assert.match(yml, /hotbarguard\.bypass:\n.*\n    default: false/);
});
