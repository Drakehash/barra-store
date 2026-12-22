/** Runs the Gamble rule checks and checks the plugin files, config and resource pack agree. Needs javac. */
const test = require("node:test");
const assert = require("node:assert");
const { execFileSync } = require("node:child_process");
const fs = require("node:fs"), path = require("node:path"), os = require("node:os");
const ROOT = path.join(__dirname, "..", "gamble");
const PL = path.join(ROOT, "plugin");
const SRC = path.join(PL, "src/main/java/dev/barrapvp/gamble");
let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

const read = (...p) => fs.readFileSync(path.join(...p), "utf8");
const javaFiles = (dir) => fs.readdirSync(dir).filter(f => f.endsWith(".java")).map(f => path.join(dir, f));

test("Gamble rules: cards, blackjack, hold'em, roulette, the ledger and the impairment maths", { skip: !hasJava }, () => {
  const out = fs.mkdtempSync(path.join(os.tmpdir(), "gamble-"));
  execFileSync("javac", ["-d", out, ...javaFiles(path.join(SRC, "core")), ...javaFiles(path.join(PL, "core-test"))], { stdio: "pipe" });
  const text = execFileSync("java", ["-cp", out, "GambleHarness", path.join(PL, "src/main/resources/config.yml")], { encoding: "utf8" });
  assert.match(text, /ALL OK/);
});

/** The text of a top-level section of config.yml (everything indented under "name:"). */
function section(cfg, name) {
  const m = cfg.match(new RegExp("^" + name + ":[^\\n]*\\n((?:[ \\t]+[^\\n]*\\n|[ \\t]*\\n)*)", "m"));
  assert.ok(m, "config.yml has a " + name + ": section");
  return m[1];
}

test("Gamble: plugin.yml, pom and config.yml agree with the code", () => {
  const yml = read(PL, "src/main/resources/plugin.yml");
  const cfg = read(PL, "src/main/resources/config.yml");
  const pom = read(PL, "pom.xml");
  assert.match(yml, /^name: Gamble$/m);
  assert.match(yml, /^main: dev\.barrapvp\.gamble\.GamblePlugin$/m);
  assert.match(yml, /softdepend: *\[[^\]]*Vault[^\]]*TheDepths[^\]]*\]/m);
  assert.match(yml, /^commands:\n  gamble:/m);
  assert.match(yml, /aliases: \[gam, bet\]/);
  assert.match(yml, /gamble\.play:[\s\S]*?default: true/);
  assert.match(yml, /gamble\.admin:[\s\S]*?default: op/);
  assert.deepStrictEqual([...yml.matchAll(/\$\{[^}]*\}/g)].map(m => m[0]), ["${project.version}"], "plugin.yml only has the version placeholder");
  assert.doesNotMatch(cfg, /\$\{|@/, "config.yml has no ${...} or @ for Maven to replace");
  assert.match(pom, /<artifactId>Gamble<\/artifactId>/);
  assert.match(pom, /<finalName>Gamble<\/finalName>/);
  for (const g of ["blackjack", "coinflip", "poker", "roulette"]) {
    assert.match(section(cfg, "games"), new RegExp("^  " + g + ":", "m"), "games." + g);
  }
  for (const k of ["worlds", "request-distance", "request-seconds", "tax-percent", "log-games", "currency-symbol"]) {
    assert.match(section(cfg, "settings"), new RegExp("^  " + k + ":", "m"), "settings." + k);
  }
  for (const k of ["enabled", "max-fumble-chance", "max-misread-chance", "max-time-loss", "min-seconds", "refuse-score"]) {
    assert.match(section(cfg, "impairment"), new RegExp("^  " + k + ":", "m"), "impairment." + k);
  }
  // every message the code sends exists in config.yml
  const java = fs.readdirSync(SRC).filter(f => f.endsWith(".java")).map(f => read(SRC, f)).join("\n");
  const msgKeys = new Set([...java.matchAll(/\bmsg\(\s*[A-Za-z_.()]+\s*,\s*"([a-z0-9-]+)"(?!\s*\+)/g)].map(m => m[1]));
  assert.ok(msgKeys.size >= 40, "found the message keys the code uses: " + msgKeys.size);
  for (const k of msgKeys) assert.match(section(cfg, "messages"), new RegExp("^  " + k + ":", "m"), "messages." + k);
  // the poker table names the last move "pk-" + the kind of move: every kind has its chat text (messages) and its line in the window (gui)
  const kinds = java.match(/lastKind = (m\.kind\(\)[^;]*);/)[1].match(/"[a-z]+"/g).map(q => q.slice(1, -1)).sort();
  assert.deepStrictEqual(kinds, ["allin", "call", "check", "fold", "raise"], "the kinds of poker move");
  assert.match(java, /msg\(p, "pk-" \+ lastKind,/, "the poker move message is pk-<kind>");
  assert.match(java, /text\("gui\.pk-last-" \+ lastKind\)/, "the poker window line is gui.pk-last-<kind>");
  for (const k of kinds) assert.match(section(cfg, "messages"), new RegExp("^  pk-" + k + ":", "m"), "messages.pk-" + k);
  for (const k of [...kinds, "blinds"]) assert.match(section(cfg, "gui"), new RegExp("^  pk-last-" + k + ":", "m"), "gui.pk-last-" + k);
});

test("Gamble: the resource pack holds every picture the code asks for", () => {
  const java = fs.readdirSync(SRC).filter(f => f.endsWith(".java")).map(f => read(SRC, f)).join("\n");
  const names = new Set(["card_back"]);
  for (const m of java.matchAll(/\b(?:make|g\.make)\([^;]*?"([a-z_0-9]+)"(?!\s*\+)/g)) names.add(m[1]);
  assert.match(java, /"chip_" \+ i, name, lore/, "chip pictures are named chip_<0 to 6>");
  for (let i = 0; i < 7; i++) names.add("chip_" + i);
  for (let r = 2; r <= 14; r++) for (let s = 0; s < 4; s++) names.add("card_" + r + "_" + s);
  assert.match(read(SRC, "core/Card.java"), /return "card_" \+ rank \+ "_" \+ suit;/, "card pictures are named card_<rank>_<suit>");
  for (const n of ["card_slot", "chamber_bang", "chamber_closed", "chamber_empty", "chamber_hammer", "coin_edge", "coin_heads", "coin_tails", "dealer_button", "revolver"]) {
    assert.ok(names.has(n), "the code uses " + n);
  }
  const pack = path.join(ROOT, "pack", "Gamble_ResourcePack", "assets", "gamble");
  for (const n of names) {
    assert.ok(fs.existsSync(path.join(pack, "textures/item", n + ".png")), "texture " + n);
    const model = JSON.parse(read(pack, "models/item", n + ".json"));
    assert.strictEqual(model.textures.layer0, "gamble:item/" + n);
    const item = JSON.parse(read(pack, "items", n + ".json"));
    assert.strictEqual(item.model.model, "gamble:item/" + n);
    const png = fs.readFileSync(path.join(pack, "textures/item", n + ".png"));
    assert.strictEqual(png.readUInt32BE(16), 32, n + " is 32 wide");
    assert.strictEqual(png.readUInt32BE(20), 32, n + " is 32 high");
  }
  const meta = JSON.parse(read(ROOT, "pack", "Gamble_ResourcePack", "pack.mcmeta"));
  assert.strictEqual(meta.pack.pack_format, 46);
});

test("Gamble: the build and the CI job match", () => {
  const wf = read(__dirname, "..", ".github", "workflows", "build.yml");
  assert.match(wf, /mvn -B -f gamble\/plugin\/pom\.xml package/);
  assert.match(wf, /path: gamble\/plugin\/target\/Gamble\.jar/);
  assert.ok(fs.existsSync(path.join(ROOT, "README.md")));
});
