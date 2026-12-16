/** Runs the Bounty checks and checks the plugin files agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const PL = path.join(__dirname, "..", "bounty", "plugin");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

test("Bounty rules", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "bo-"));
  execFileSync("javac", ["-d", out, path.join(PL, "src/main/java/dev/barrapvp/bounty/core/BountyBook.java"), path.join(PL, "core-test/BountyHarness.java")], { stdio: "pipe" });
  assert.match(execFileSync("java", ["-cp", out, "BountyHarness"], { encoding: "utf8" }), /ALL OK/);
});

test("Bounty config: SMP worlds only, cash at the top, every message key exists, fits the sidebar", () => {
  const cfg = fs.readFileSync(path.join(PL, "src/main/resources/config.yml"), "utf8");
  const worlds = cfg.split("worlds:")[1].split("\nmin-amount")[0];
  for (const w of ["smp3", "underworld", "the_depths"]) assert.match(worlds, new RegExp("  - " + w + "\\n"));
  assert.doesNotMatch(worlds, /ffa|duel|practice/);
  const layout = [...cfg.split("  layout:\n")[1].split("\n  entry:")[0].matchAll(/^    - (.*)$/gm)].map(m => m[1]);
  assert.ok(layout.findIndex(l => l.includes("<cash>")) < layout.indexOf('"{top}"'), "cash is above the leaderboard");
  assert.ok(layout.length - 1 + 6 <= 15, "fits in 15 sidebar lines even with 6 bounties");
  const src = fs.readFileSync(path.join(PL, "src/main/java/dev/barrapvp/bounty/BountyPlugin.java"), "utf8");
  const keys = new Set([...src.matchAll(/(?:send|broadcast)\([^"]*"([a-z-]+)"/g), ...src.matchAll(/raw\("([a-z-]+)"\)/g)].map(m => m[1]));
  for (const k of keys) assert.match(cfg, new RegExp("^  " + k + ":", "m"), k);
  assert.doesNotMatch(cfg, /<\/rank>/);
  assert.match(fs.readFileSync(path.join(PL, "src/main/resources/plugin.yml"), "utf8"), /main: dev\.barrapvp\.bounty\.BountyPlugin/);
});
