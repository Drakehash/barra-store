"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("fs");
const os = require("os");
const path = require("path");
const Stripe = require("stripe");
const { createApp } = require("../server.js");
const { Store, USERNAME_RE } = require("../lib/store.js");

const WH = "whsec_test_secret";
const realStripe = Stripe("sk_test_dummy");
const PLUGIN_KEY = "k".repeat(32);
const ADMIN_PW = "correct horse battery";
const PUBLIC = path.join(__dirname, "../public");

/** Boot an isolated store. opts.rcon: "ok" | "none" (plugin-only) */
async function boot(opts = {}) {
  const sessions = [], ran = [];
  const stripe = {
    webhooks: realStripe.webhooks,
    checkout: { sessions: { create: async (args) => { sessions.push(args); return { id: "cs_test_" + sessions.length, url: "https://checkout.stripe.test/abc" }; } } },
  };
  const state = { fail: false };
  const rcon = opts.rcon === "none" ? null : async (cmds) => { if (state.fail) throw new Error("rcon down"); ran.push(cmds); };
  const dataDir = opts.dataDir || fs.mkdtempSync(path.join(os.tmpdir(), "barra-"));
  const env = { STRIPE_WEBHOOK_SECRET: WH, SITE_URL: "https://shop.example", ADMIN_PASSWORD: ADMIN_PW, PLUGIN_KEY, QUIET: "1", ...opts.env };
  const app = createApp({ stripe, rcon, env, dataDir });
  const server = await new Promise((r) => { const s = app.listen(0, () => r(s)); });
  const base = `http://127.0.0.1:${server.address().port}`;
  const t = { base, app, store: app.store, sessions, ran, state, dataDir, close: () => server.close() };
  t.post = (p, body, headers = {}) => fetch(base + p, { method: "POST", headers: { "content-type": "application/json", ...headers }, body: JSON.stringify(body) });
  t.webhook = (event, sig) => {
    const payload = JSON.stringify(event);
    const header = sig ?? realStripe.webhooks.generateTestHeaderString({ payload, secret: WH });
    return fetch(base + "/webhook", { method: "POST", headers: { "content-type": "application/json", "stripe-signature": header }, body: payload });
  };
  t.login = async () => {
    const r = await t.post("/admin/api/login", { password: ADMIN_PW });
    t.cookie = r.headers.get("set-cookie").split(";")[0];
    return r;
  };
  t.admin = (method, p, body, extra = {}) => fetch(base + "/admin/api" + p, {
    method, headers: { "content-type": "application/json", cookie: t.cookie || "", "x-requested-with": "barra-admin", ...extra },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  t.plugin = (method, p, body, key = PLUGIN_KEY) => fetch(base + "/api/plugin" + p, {
    method, headers: { authorization: "Bearer " + key, "content-type": "application/x-www-form-urlencoded" },
    body: body ? new URLSearchParams(body).toString() : undefined,
  });
  return t;
}
const paid = (id, username, items, status = "paid", type = "checkout.session.completed") =>
  ({ id: "evt_" + id, type, data: { object: { id, payment_status: status, metadata: { username, items } } } });

/* ================================================================ catalog & checkout */
test("seed catalog is sane", () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), "barra-"));
  const store = new Store({ dataDir: dir, seedPath: path.join(__dirname, "../catalog.json"), publicDir: PUBLIC });
  const items = store.catalog.items;
  assert.ok(items.length >= 20);
  assert.equal(new Set(items.map((i) => i.id)).size, items.length);
  for (const it of items) {
    assert.ok(it.price >= 0.5 && it.price < 100, it.id);
    assert.ok(store.iconExists(it.icon), "icon " + it.id);
    if (it.includes) { assert.ok(it.includes.every((x) => store.item(x)), it.id); assert.ok(store.publicCatalog().items.find((p) => p.id === it.id).value > it.price); }
    else assert.ok(it.commands.length && it.commands.every((c) => c.includes("{player}")), it.id);
  }
});

test("username rule", () => {
  for (const ok of ["CromHaz", "a_b", ".BedrockGuy", "A1_b2_c3_d4_e5_f"]) assert.ok(USERNAME_RE.test(ok), ok);
  for (const bad of ["ab", "has space", "x;op me", "a".repeat(17), "bad\nname", "", "name​"]) assert.ok(!USERNAME_RE.test(bad), JSON.stringify(bad));
});

test("public catalog hides commands and disabled items", async () => {
  const t = await boot(); await t.login();
  let data = await (await fetch(t.base + "/api/catalog")).json();
  assert.ok(data.items.every((i) => !("commands" in i)));
  assert.ok(data.items.find((i) => i.id === "tag_gg"));
  await t.admin("PUT", "/items/tag_gg", { enabled: false });
  data = await (await fetch(t.base + "/api/catalog")).json();
  assert.ok(!data.items.find((i) => i.id === "tag_gg"));
  t.close();
});

test("checkout rejects bad input and disabled items", async () => {
  const t = await boot(); await t.login();
  assert.equal((await t.post("/api/checkout", { username: "x;op", items: ["tag_gg"] })).status, 400);
  assert.equal((await t.post("/api/checkout", { username: "CromHaz", items: [] })).status, 400);
  assert.equal((await t.post("/api/checkout", { username: "CromHaz", items: ["nope"] })).status, 400);
  await t.admin("PUT", "/items/tag_gg", { enabled: false });
  assert.equal((await t.post("/api/checkout", { username: "CromHaz", items: ["tag_gg"] })).status, 400);
  assert.equal(t.sessions.length, 0);
  const bad = await fetch(t.base + "/api/checkout", { method: "POST", headers: { "content-type": "application/json" }, body: "{not json" });
  assert.equal(bad.status, 400);
  t.close();
});

test("checkout uses server prices, ignores client prices, saves a snapshot", async () => {
  const t = await boot();
  const res = await t.post("/api/checkout", { username: "CromHaz", items: ["lightning_strike", "tag_gg"], price: 0.01 });
  assert.equal(res.status, 200);
  const s = t.sessions[0];
  assert.deepEqual(s.line_items.map((l) => l.price_data.unit_amount), [399, 99]);
  assert.equal(s.success_url, "https://shop.example/?paid=1");
  const snap = t.store.checkouts["cs_test_1"];
  assert.equal(snap.player, "CromHaz");
  assert.deepEqual(snap.commands, ["lp user CromHaz permission set barracosmetics.lightning_strike true", "lp user CromHaz permission set barracosmetics.tag_gg true"]);
  t.close();
});

test("a bundle replaces its parts in the cart (no double charge)", async () => {
  const t = await boot();
  await t.post("/api/checkout", { username: "CromHaz", items: ["lightning_strike", "bundle_starter", "sword_void"] });
  assert.deepEqual(t.sessions[0].metadata.items.split(",").sort(), ["bundle_starter", "sword_void"]);
  t.close();
});

test("checkout is rate limited", async () => {
  const t = await boot();
  let last;
  for (let i = 0; i < 17; i++) last = await t.post("/api/checkout", { username: "CromHaz", items: ["tag_gg"] });
  assert.equal(last.status, 429);
  t.close();
});

/* ================================================================ webhook & orders (RCON path) */
test("webhook rejects forged signatures", async () => {
  const t = await boot();
  assert.equal((await t.webhook(paid("cs_1", "CromHaz", "tag_gg"), "t=1,v1=deadbeef")).status, 400);
  assert.equal(t.ran.length, 0);
  t.close();
});

test("paid webhook delivers once and records the order", async () => {
  const t = await boot();
  const ev = paid("cs_2", "CromHaz", "lightning_strike,bundle_starter");
  assert.equal((await t.webhook(ev)).status, 200);
  assert.deepEqual(t.ran[0], [
    "lp user CromHaz permission set barracosmetics.lightning_strike true",
    "lp user CromHaz permission set barracosmetics.flame_trail true",
    "lp user CromHaz permission set barracosmetics.tag_barracuda true",
  ]);
  assert.equal(t.store.orders.cs_2.status, "delivered");
  assert.equal((await t.webhook(ev)).status, 200);          // Stripe replay
  assert.equal(t.ran.length, 1);
  t.close();
});

test("unpaid sessions deliver nothing; async success delivers", async () => {
  const t = await boot();
  await t.webhook(paid("cs_3", "CromHaz", "tag_gg", "unpaid"));
  assert.equal(t.ran.length, 0);
  await t.webhook(paid("cs_3", "CromHaz", "tag_gg", "paid", "checkout.session.async_payment_succeeded"));
  assert.equal(t.ran.length, 1);
  t.close();
});

test("RCON outage: order stays pending, retry loop delivers it later", async () => {
  const t = await boot();
  t.state.fail = true;
  assert.equal((await t.webhook(paid("cs_4", "CromHaz", "heart_trail"))).status, 200);   // order is safe even though delivery failed
  const o = t.store.orders.cs_4;
  assert.equal(o.status, "pending"); assert.equal(o.attempts, 1); assert.match(o.lastError, /rcon down/);
  await t.app.processPending();                              // backoff not elapsed -> nothing happens
  assert.equal(o.attempts, 1);
  t.state.fail = false; o.nextAttemptAt = 0;
  await t.app.processPending();
  assert.equal(o.status, "delivered"); assert.equal(t.ran.length, 1);
  t.close();
});

test("tampered metadata can't inject commands (recorded as a failed order)", async () => {
  const t = await boot();
  await t.webhook(paid("cs_5", "x\nop hacker", "heart_trail"));
  await t.webhook(paid("cs_6", "CromHaz", "heart_trail,not_an_item"));
  assert.equal(t.ran.length, 0);
  assert.equal(t.store.orders.cs_5.status, "failed");
  assert.equal(t.store.orders.cs_6.status, "failed");
  t.close();
});

test("replaying a webhook after the item was deleted never un-delivers an order", async () => {
  const t = await boot(); await t.login();
  await t.post("/api/checkout", { username: "CromHaz", items: ["tag_gg"] });
  const ev = paid("cs_test_1", "CromHaz", "tag_gg");
  await t.webhook(ev);
  assert.equal(t.store.orders.cs_test_1.status, "delivered");
  await t.admin("DELETE", "/items/tag_gg");
  await t.webhook(ev);
  assert.equal(t.store.orders.cs_test_1.status, "delivered");
  t.close();
});

test("order uses the checkout snapshot even if the item is deleted before payment completes", async () => {
  const t = await boot(); await t.login();
  await t.post("/api/checkout", { username: "CromHaz", items: ["tag_gg"] });
  await t.admin("DELETE", "/items/tag_gg");
  await t.webhook(paid("cs_test_1", "CromHaz", "tag_gg"));
  assert.deepEqual(t.ran[0], ["lp user CromHaz permission set barracosmetics.tag_gg true"]);
  t.close();
});

/* ================================================================ plugin path */
test("plugin API needs the key", async () => {
  const t = await boot({ rcon: "none" });
  assert.equal((await t.plugin("GET", "/pending", null, "wrong")).status, 401);
  assert.equal((await fetch(t.base + "/api/plugin/pending")).status, 401);
  t.close();
  const t2 = await boot({ rcon: "none", env: { PLUGIN_KEY: "" } });
  assert.equal((await t2.plugin("GET", "/pending")).status, 404);      // disabled when no key is set
  t2.close();
});

test("plugin polls, runs, acks; lease stops double delivery", async () => {
  const t = await boot({ rcon: "none" });
  await t.webhook(paid("cs_7", "CromHaz", "tag_gg"));
  assert.equal(t.store.orders.cs_7.status, "pending");
  const body = await (await t.plugin("GET", "/pending")).text();
  assert.equal(body, "ORDER\tcs_7\tCromHaz\nCMD\tlp user CromHaz permission set barracosmetics.tag_gg true\nEND\n");
  assert.equal(await (await t.plugin("GET", "/pending")).text(), "NONE\n");          // leased, not handed out twice
  assert.equal((await t.plugin("POST", "/ack", { id: "cs_7", ok: "1" })).status, 200);
  assert.equal(t.store.orders.cs_7.status, "delivered");
  assert.equal((await t.plugin("POST", "/ack", { id: "cs_7", ok: "1" })).status, 404);  // already done
  t.close();
});

test("plugin failure backs off and is retried; many failures end as 'failed'", async () => {
  const t = await boot({ rcon: "none" });
  await t.webhook(paid("cs_8", "NewGuy", "tag_gg"));
  await t.plugin("GET", "/pending");
  await t.plugin("POST", "/ack", { id: "cs_8", ok: "0", error: "player never joined" });
  const o = t.store.orders.cs_8;
  assert.equal(o.status, "pending"); assert.equal(o.attempts, 1); assert.equal(o.lastError, "player never joined");
  assert.equal(await (await t.plugin("GET", "/pending")).text(), "NONE\n");          // waiting out the backoff
  o.nextAttemptAt = 0;
  assert.match(await (await t.plugin("GET", "/pending")).text(), /^ORDER\tcs_8/);
  o.attempts = 299; await t.plugin("POST", "/ack", { id: "cs_8", ok: "0", error: "x" });
  assert.equal(o.status, "failed");
  t.close();
});

/* ================================================================ admin */
test("admin needs login; wrong password rejected", async () => {
  const t = await boot();
  assert.equal((await t.admin("GET", "/catalog")).status, 401);
  assert.equal((await t.post("/admin/api/login", { password: "nope" })).status, 401);
  const ok = await t.login();
  assert.equal(ok.status, 200);
  assert.match(ok.headers.get("set-cookie"), /HttpOnly; SameSite=Strict/);
  assert.match(ok.headers.get("set-cookie"), /Secure/);              // SITE_URL is https
  assert.equal((await t.admin("GET", "/catalog")).status, 200);
  assert.equal((await t.admin("GET", "/catalog", undefined, { cookie: "barra_admin=123.forged" })).status, 401);
  t.close();
});

test("admin login is rate limited", async () => {
  const t = await boot();
  let last; for (let i = 0; i < 10; i++) last = await t.post("/admin/api/login", { password: "nope" });
  assert.equal(last.status, 429);
  t.close();
});

test("admin writes need the CSRF header", async () => {
  const t = await boot(); await t.login();
  const r = await t.admin("PUT", "/items/tag_gg", { price: 5 }, { "x-requested-with": "" });
  assert.equal(r.status, 403);
  t.close();
});

test("changing a price updates the store and checkout, and persists across restarts", async () => {
  const t = await boot(); await t.login();
  const r = await t.admin("PUT", "/items/lightning_strike", { price: 12.5 });
  assert.equal(r.status, 200);
  const pub = await (await fetch(t.base + "/api/catalog")).json();
  assert.equal(pub.items.find((i) => i.id === "lightning_strike").price, 12.5);
  await t.post("/api/checkout", { username: "CromHaz", items: ["lightning_strike"] });
  assert.equal(t.sessions[0].line_items[0].price_data.unit_amount, 1250);
  const again = await boot({ dataDir: t.dataDir });                  // "restart"
  assert.equal(again.store.item("lightning_strike").price, 12.5);
  t.close(); again.close();
});

test("adding an item works and is purchasable + delivered", async () => {
  const t = await boot(); await t.login();
  const r = await t.admin("POST", "/items", {
    id: "kill_rain", name: "Acid Rain", category: "kill", price: 4.5, rarity: "rare", description: "Green rain.",
    icon: "icons/lib/burst_green.png", commands: ["lp user {player} permission set barracosmetics.kill_rain true"],
  });
  assert.equal(r.status, 200);
  assert.ok((await (await fetch(t.base + "/api/catalog")).json()).items.find((i) => i.id === "kill_rain"));
  await t.post("/api/checkout", { username: "CromHaz", items: ["kill_rain"] });
  await t.webhook(paid("cs_test_1", "CromHaz", "kill_rain"));
  assert.deepEqual(t.ran[0], ["lp user CromHaz permission set barracosmetics.kill_rain true"]);
  t.close();
});

test("admin validation blocks dangerous or broken items", async () => {
  const t = await boot(); await t.login();
  const base = { id: "x_item", name: "X", category: "kill", price: 2, rarity: "common", description: "", icon: "icons/lib/burst_red.png",
                 commands: ["lp user {player} permission set a.b true"] };
  const bad = async (patch, re) => {
    const r = await t.admin("POST", "/items", { ...base, ...patch });
    assert.equal(r.status, 400, JSON.stringify(patch)); assert.match((await r.json()).error, re);
  };
  await bad({ commands: ["op {player}"] }, /not allowed/);
  await bad({ commands: ["lp user {player} permission set a true\nop me"] }, /not allowed/);
  await bad({ commands: ["lp user CromHaz permission set a true"] }, /\{player\}/);
  await bad({ commands: ["stop"] }, /\{player\}|not allowed/);
  await bad({ price: 0.1 }, /Price/);
  await bad({ price: 9999 }, /Price/);
  await bad({ price: "abc" }, /Price/);
  await bad({ id: "Bad ID" }, /ID must/);
  await bad({ id: "tag_gg" }, /already exists/);
  await bad({ category: "nope" }, /category/);
  await bad({ rarity: "mythic" }, /rarity/);
  await bad({ icon: "icons/../../server.js" }, /icon/);
  await bad({ icon: "https://evil.example/x.png" }, /icon/);
  await bad({ name: "" }, /Name/);
  await bad({ category: "bundle", includes: ["tag_gg"] }, /2-10/);
  t.close();
});

test("bundles: create, can't nest, can't delete a part while used", async () => {
  const t = await boot(); await t.login();
  const ok = await t.admin("POST", "/items", { id: "bundle_mini", name: "Mini", category: "bundle", price: 3, rarity: "rare", description: "", icon: "icons/lib/gift_blue.png", includes: ["tag_gg", "heart_trail"] });
  assert.equal(ok.status, 200);
  const pub = (await (await fetch(t.base + "/api/catalog")).json()).items.find((i) => i.id === "bundle_mini");
  assert.equal(pub.value, 2.98);
  assert.equal((await t.admin("POST", "/items", { id: "bundle_nest", name: "N", category: "bundle", price: 3, rarity: "rare", description: "", icon: "icons/lib/gift_blue.png", includes: ["bundle_mini", "tag_gg"] })).status, 400);
  assert.equal((await t.admin("DELETE", "/items/tag_gg")).status, 400);
  assert.equal((await t.admin("DELETE", "/items/bundle_mini")).status, 200);
  assert.equal((await t.admin("DELETE", "/items/tag_gg")).status, 200);
  t.close();
});

test("icon upload accepts a PNG and rejects other things", async () => {
  const t = await boot(); await t.login();
  const png = (w, h) => { const b = Buffer.alloc(40); Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]).copy(b); b.writeUInt32BE(13, 8); b.write("IHDR", 12); b.writeUInt32BE(w, 16); b.writeUInt32BE(h, 20); return b; };
  const up = (body, type = "image/png") => fetch(t.base + "/admin/api/upload", { method: "POST", headers: { "content-type": type, cookie: t.cookie, "x-requested-with": "barra-admin" }, body });
  const good = await up(png(64, 64)); assert.equal(good.status, 200);
  const { icon } = await good.json();
  assert.match(icon, /^uploads\/[0-9a-f]{16}\.png$/);
  assert.equal((await fetch(`${t.base}/${icon}`)).status, 200);
  assert.equal((await up(Buffer.from("<script>alert(1)</script>".padEnd(60, " ")))).status, 400);
  assert.equal((await up(png(2000, 2000))).status, 400);
  assert.equal((await up(png(8, 8))).status, 400);
  // an uploaded icon can be used on an item
  const r = await t.admin("POST", "/items", { id: "kill_up", name: "Up", category: "kill", price: 2, rarity: "common", description: "", icon, commands: ["lp user {player} permission set a.b true"] });
  assert.equal(r.status, 200);
  t.close();
});

test("admin can list orders and retry a failed one", async () => {
  const t = await boot(); await t.login();
  await t.webhook(paid("cs_9", "x\nop", "tag_gg"));                    // unfixable: bad username
  await t.webhook(paid("cs_10", "CromHaz", "future_item"));            // fixable: item doesn't exist yet
  const list = await (await t.admin("GET", "/orders")).json();
  assert.ok(list.orders.every((o) => o.status === "failed"));
  assert.equal((await t.admin("POST", "/orders/cs_9/retry")).status, 400);
  assert.equal((await t.admin("POST", "/orders/cs_10/retry")).status, 400);   // still no such item
  await t.admin("POST", "/items", { id: "future_item", name: "F", category: "kill", price: 2, rarity: "common", description: "", icon: "icons/lib/burst_red.png", commands: ["lp user {player} permission set f.i true"] });
  assert.equal((await t.admin("POST", "/orders/cs_10/retry")).status, 200);
  await t.app.processPending();
  assert.equal(t.store.orders.cs_10.status, "delivered");
  assert.deepEqual(t.ran.at(-1), ["lp user CromHaz permission set f.i true"]);
  assert.equal((await t.admin("POST", "/orders/nope/retry")).status, 400);
  t.close();
});

test("an order with no commands is never marked delivered", async () => {
  const t = await boot();
  t.store.createOrder("cs_empty", { player: "CromHaz", items: [], commands: [] });
  await t.app.processPending();
  assert.notEqual(t.store.orders.cs_empty.status, "delivered");
  assert.equal(t.ran.length, 0);
  t.close();
});

test("catalog file is never left half-written", async () => {
  const t = await boot(); await t.login();
  for (let i = 0; i < 20; i++) await t.admin("PUT", "/items/tag_gg", { price: 1 + i / 10 });
  JSON.parse(fs.readFileSync(path.join(t.dataDir, "catalog.json"), "utf8"));
  assert.ok(!fs.readdirSync(t.dataDir).some((f) => f.endsWith(".tmp")));
  t.close();
});
