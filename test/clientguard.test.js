/** Runs the ClientGuard checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "clientguard", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("ClientGuard rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "cg-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/clientguard/core/Detector.java"), path.join(PL, "core-test/DetectorHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "DetectorHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("ClientGuard config never blocks normal clients or common legit mods", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const list = k => [...cfg.split(k + ":\n")[1].split(/\n\n|\n[a-z]/)[0].matchAll(/^  - (.+)$/gm)].map(m => m[1].toLowerCase().replace(/[\s_-]/g, ""));
  const brands = list("blocked-brands"), chans = list("blocked-channels");
  for (const ok of ["vanilla", "fabric", "forge", "neoforge", "lunarclient", "feather", "badlion", "geyser", "quilt"])
    assert.ok(!brands.some(b => ok.includes(b)), "would kick legit client " + ok);
  for (const ok of ["minecraft:brand", "voicechat:secret", "fabric:registry/sync", "xaerominimap:main", "journeymap:perm_req", "viaversion:", "sodium", "iris", "appleskin:sync"])
    assert.ok(!chans.some(c => ok.replace(/[\s_-]/g, "").includes(c)), "would kick legit mod channel " + ok);
  assert.match(fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8"), /main: dev\.barrapvp\.clientguard\.ClientGuardPlugin/);
});
