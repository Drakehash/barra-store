/** Runs the CmdLock checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "cmdlock", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("CmdLock rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "cl-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/cmdlock/core/Lock.java"), path.join(PL, "core-test/LockHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "LockHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("CmdLock config: nothing allowed by default, EssentialsX selling always blocked, SellShop's /sell and /ah never blocked", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  assert.match(cfg, /^allowed-commands: \[\]$/m);
  const blocked = [...cfg.split("always-blocked:")[1].split("\n\n")[0].matchAll(/^  - ([a-z:]+)$/gm)].map(m => m[1]);
  assert.ok(blocked.includes("essentials:sell") && blocked.includes("esell") && !blocked.includes("ah"), blocked.join());
  assert.ok(!blocked.includes("sell") && !blocked.includes("shop"), "bare /sell and /shop must stay usable for SellShop");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/cmdlock/CmdLockPlugin.java"), "utf8");
  for (const k of [...src.matchAll(/msg\("([a-z-]+)"/g)].map(m => m[1])) assert.match(cfg, new RegExp("^  " + k + ":", "m"), k);
  assert.match(fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8"), /main: dev\.barrapvp\.cmdlock\.CmdLockPlugin/);
});
