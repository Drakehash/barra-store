"use strict";
/**
 * Runs the real BarraStoreLink plugin code (compiled against small Bukkit stand-ins) against the real store server.
 * Proves the polling protocol, safety checks and retry behaviour. Needs a JDK (javac); skipped otherwise.
 * Note: it can't prove the plugin loads on a real Paper server. That is what the GitHub build + a test server are for.
 */
const test = require("node:test");
const assert = require("node:assert/strict");
const { execFileSync, execFile } = require("child_process");
const fs = require("fs");
const os = require("os");
const path = require("path");
const Stripe = require("stripe");
const { createApp } = require("../server.js");

const PLUGIN_DIR = path.join(__dirname, "../plugin");
const KEY = "k".repeat(32);
const WH = "whsec_test_secret";
const realStripe = Stripe("sk_test_dummy");

let hasJava = true;
try { execFileSync("javac", ["-version"], { stdio: "ignore" }); } catch { hasJava = false; }

const out = fs.mkdtempSync(path.join(os.tmpdir(), "plugin-out-"));
function compile() {
  const files = [];
  const walk = (d) => { for (const f of fs.readdirSync(d, { withFileTypes: true })) { const p = path.join(d, f.name); f.isDirectory() ? walk(p) : p.endsWith(".java") && files.push(p); } };
  walk(path.join(PLUGIN_DIR, "test-stubs")); walk(path.join(PLUGIN_DIR, "src/main/java"));
  execFileSync("javac", ["-Xlint:all", "-d", out, ...files], { stdio: "pipe" });
}

async function boot() {
  const dataDir = fs.mkdtempSync(path.join(os.tmpdir(), "barra-"));
  const stripe = { webhooks: realStripe.webhooks, checkout: { sessions: { create: async () => ({ id: "x", url: "u" }) } } };
  const app = createApp({ stripe, rcon: null, dataDir, env: { STRIPE_WEBHOOK_SECRET: WH, PLUGIN_KEY: KEY, ADMIN_PASSWORD: "x".repeat(12), QUIET: "1", SITE_URL: "https://shop.example" } });
  const server = await new Promise((r) => { const s = app.listen(0, "127.0.0.1", () => r(s)); });
  const url = `http://127.0.0.1:${server.address().port}`;
  const order = (id, player, items) => {
    const payload = JSON.stringify({ id: "evt_" + id, type: "checkout.session.completed", data: { object: { id, payment_status: "paid", metadata: { username: player, items } } } });
    return fetch(url + "/webhook", { method: "POST", headers: { "content-type": "application/json", "stripe-signature": realStripe.webhooks.generateTestHeaderString({ payload, secret: WH }) }, body: payload });
  };
  return { app, store: app.store, url, order, close: () => server.close() };
}

const runPlugin = (url, key, hasPlayed = true, reject = false) =>
  new Promise((resolve, reject2) => execFile("java", ["-cp", out, "Harness", url, key, String(hasPlayed), String(reject)], { timeout: 30000 },
    (err, stdout) => err ? reject2(err) : resolve(stdout.split("\n").filter((l) => !l.startsWith("Picked up")))));

test("plugin compiles", { skip: !hasJava }, () => compile());

test("plugin delivers a paid order and the site marks it delivered", { skip: !hasJava }, async () => {
  const t = await boot();
  await t.order("cs_p1", "CromHaz", "lightning_strike,tag_gg");
  assert.equal(t.store.orders.cs_p1.status, "pending");
  const lines = await runPlugin(t.url, KEY);
  assert.ok(lines.includes("RAN: lp user CromHaz permission set barracosmetics.lightning_strike true"), lines.join("|"));
  assert.ok(lines.includes("RAN: lp user CromHaz permission set barracosmetics.tag_gg true"));
  assert.equal(t.store.orders.cs_p1.status, "delivered");
  // a second poll has nothing to do
  assert.ok(!(await runPlugin(t.url, KEY)).some((l) => l.startsWith("RAN:")));
  t.close();
});

test("player who never joined: nothing runs, order stays pending with a reason", { skip: !hasJava }, async () => {
  const t = await boot();
  await t.order("cs_p2", "NewPlayer", "tag_gg");
  const lines = await runPlugin(t.url, KEY, false);
  assert.ok(!lines.some((l) => l.startsWith("RAN:")));
  const o = t.store.orders.cs_p2;
  assert.equal(o.status, "pending"); assert.match(o.lastError, /not joined/); assert.equal(o.attempts, 1);
  t.close();
});

test("a command the server doesn't recognise is reported, not silently 'delivered'", { skip: !hasJava }, async () => {
  const t = await boot();
  await t.order("cs_p3", "CromHaz", "tag_gg");
  await runPlugin(t.url, KEY, true, true);
  assert.equal(t.store.orders.cs_p3.status, "pending");
  assert.match(t.store.orders.cs_p3.lastError, /did not recognise/);
  t.close();
});

test("wrong key: plugin gets nothing and nothing runs", { skip: !hasJava }, async () => {
  const t = await boot();
  await t.order("cs_p4", "CromHaz", "tag_gg");
  const lines = await runPlugin(t.url, "w".repeat(32));
  assert.ok(!lines.some((l) => l.startsWith("RAN:")));
  assert.equal(t.store.orders.cs_p4.status, "pending");
  assert.equal(t.store.orders.cs_p4.attempts, 0);
  t.close();
});

test("plugin refuses plain http to a remote site, and an unset config", { skip: !hasJava }, async () => {
  assert.ok((await runPlugin("http://shop.example.com", KEY)).includes("DISABLED"));
  assert.ok((await runPlugin("https://your-store.example.com", KEY)).includes("DISABLED"));
  assert.ok((await runPlugin("https://shop.example.com", "short")).includes("DISABLED"));
  assert.ok((await runPlugin("https://shop.example.com", "paste-your-PLUGIN_KEY-here-please")).includes("DISABLED"));
});
