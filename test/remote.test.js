"use strict";
/** Cloud-copy tests against a fake Supabase (PostgREST) server: saving, restoring after a wiped disk, and failure handling. */
const test = require("node:test");
const assert = require("node:assert/strict");
const http = require("http");
const fs = require("fs");
const os = require("os");
const path = require("path");
const Stripe = require("stripe");
const { createApp } = require("../server.js");
const { SupabaseKV, restoreFromRemote } = require("../lib/remote.js");

const KEY = "sb_secret_" + "x".repeat(30);
const WH = "whsec_test_secret";
const realStripe = Stripe("sk_test_dummy");
const PNG = Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), Buffer.alloc(8), Buffer.from([0, 0, 0, 32, 0, 0, 0, 32]), Buffer.alloc(40)]);

/** Minimal PostgREST look-alike: GET (with Range) and POST upsert on /rest/v1/kv. */
async function fakeSupabase() {
  const rows = new Map(); const state = { down: false, requests: [] };
  const server = http.createServer((req, res) => {
    let body = ""; req.on("data", (c) => (body += c));
    req.on("end", () => {
      state.requests.push(`${req.method} ${req.url}`);
      if (state.down) { res.writeHead(503); return res.end("down"); }
      if (req.headers.apikey !== KEY) { res.writeHead(401); return res.end("bad key"); }
      if (!req.url.startsWith("/rest/v1/kv")) { res.writeHead(404); return res.end("{}"); }
      if (req.method === "GET") {
        const [from, to] = (req.headers.range || "0-999").split("-").map(Number);
        const all = [...rows.entries()].sort(([a], [b]) => (a < b ? -1 : 1)).map(([key, value]) => ({ key, value }));
        res.writeHead(200, { "Content-Type": "application/json" }); return res.end(JSON.stringify(all.slice(from, to + 1)));
      }
      if (req.method === "POST") { for (const r of JSON.parse(body)) rows.set(r.key, r.value); res.writeHead(201); return res.end(); }
      res.writeHead(405); res.end();
    });
  });
  await new Promise((r) => server.listen(0, "127.0.0.1", r));
  return { rows, state, url: `http://127.0.0.1:${server.address().port}`, close: () => server.close() };
}

const tmp = () => fs.mkdtempSync(path.join(os.tmpdir(), "barra-r-"));
async function boot(remoteSrv, dataDir = tmp()) {
  const remote = new SupabaseKV({ url: remoteSrv.url, key: KEY });
  await restoreFromRemote(remote, dataDir);
  const stripe = { webhooks: realStripe.webhooks, checkout: { sessions: { create: async () => ({ id: "x", url: "u" }) } } };
  const env = { STRIPE_WEBHOOK_SECRET: WH, PLUGIN_KEY: "k".repeat(32), ADMIN_PASSWORD: "x".repeat(12), QUIET: "1", SITE_URL: "https://shop.example", SESSION_SECRET: "s".repeat(32) };
  const app = createApp({ stripe, rcon: null, dataDir, env, remote });
  await app.store.flushRemote();
  const server = await new Promise((r) => { const s = app.listen(0, "127.0.0.1", () => r(s)); });
  const url = `http://127.0.0.1:${server.address().port}`;
  const order = (id, player, items) => {
    const payload = JSON.stringify({ id: "evt_" + id, type: "checkout.session.completed", data: { object: { id, payment_status: "paid", metadata: { username: player, items } } } });
    return fetch(url + "/webhook", { method: "POST", headers: { "content-type": "application/json", "stripe-signature": realStripe.webhooks.generateTestHeaderString({ payload, secret: WH }) }, body: payload });
  };
  const admin = async () => {
    const r = await fetch(url + "/admin/api/login", { method: "POST", headers: { "content-type": "application/json", "x-requested-with": "barra-admin" }, body: JSON.stringify({ password: env.ADMIN_PASSWORD }) });
    const cookie = r.headers.get("set-cookie").split(";")[0];
    return (method, p, body, headers = {}) => fetch(url + "/admin/api" + p, { method, headers: { cookie, "x-requested-with": "barra-admin", ...(Buffer.isBuffer(body) ? { "content-type": "image/png" } : { "content-type": "application/json" }), ...headers }, body: Buffer.isBuffer(body) ? body : body && JSON.stringify(body) });
  };
  return { app, store: app.store, url, order, admin, dataDir, close: () => server.close() };
}

test("first start seeds the cloud with the default shop", async () => {
  const sb = await fakeSupabase(); const t = await boot(sb);
  assert.ok(sb.rows.has("catalog")); assert.ok(sb.rows.has("orders"));
  assert.ok(JSON.parse(sb.rows.get("catalog")).items.length >= 26);
  t.close(); sb.close();
});

test("price change, new order and uploaded icon all survive a wiped disk", async () => {
  const sb = await fakeSupabase(); const t = await boot(sb);
  const api = await admin_(t);
  let r = await api("PUT", "/items/tag_gg", { price: 7.77 }); assert.equal(r.status, 200);
  r = await api("POST", "/upload", PNG); assert.equal(r.status, 200); const icon = (await r.json()).icon;
  r = await t.order("cs_r1", "CromHaz", "tag_gg"); assert.equal(r.status, 200);
  t.close();

  // brand-new empty disk, same cloud: this is what a Render restart looks like
  const t2 = await boot(sb);
  assert.equal(t2.store.item("tag_gg").price, 7.77);
  assert.equal(t2.store.orders.cs_r1.player, "CromHaz");
  assert.ok(fs.existsSync(path.join(t2.dataDir, icon)), "uploaded icon restored");
  const pub = await (await fetch(t2.url + "/api/catalog")).json();
  assert.equal(pub.items.find((i) => i.id === "tag_gg").price, 7.77);
  t2.close(); sb.close();
});
async function admin_(t) { return t.admin(); }

test("webhook answers 500 (so Stripe retries) while the cloud is down, and 200 once it's back", async () => {
  const sb = await fakeSupabase(); const t = await boot(sb);
  sb.state.down = true;
  let r = await t.order("cs_r2", "CromHaz", "tag_gg"); assert.equal(r.status, 500);
  assert.ok(!sb.rows.get("orders").includes("cs_r2"));
  sb.state.down = false;
  r = await t.order("cs_r2", "CromHaz", "tag_gg"); assert.equal(r.status, 200);        // Stripe's retry
  assert.ok(sb.rows.get("orders").includes("cs_r2"));
  assert.equal(Object.keys(t.store.orders).filter((k) => k === "cs_r2").length, 1);       // still just one order
  t.close(); sb.close();
});

test("queued saves are retried later and nothing is lost", async () => {
  const sb = await fakeSupabase(); const t = await boot(sb);
  const api = await t.admin();
  sb.state.down = true;
  await api("PUT", "/items/tag_gg", { price: 3.33 });                                    // admin edit while cloud is down
  await new Promise((r) => setTimeout(r, 100));
  assert.notEqual(JSON.parse(sb.rows.get("catalog")).items.find((i) => i.id === "tag_gg").price, 3.33);
  sb.state.down = false;
  await t.store.flushRemote();                                                              // what the 30s timer does
  assert.equal(JSON.parse(sb.rows.get("catalog")).items.find((i) => i.id === "tag_gg").price, 3.33);
  t.close(); sb.close();
});

test("refuses to start if the cloud can't be read, instead of overwriting it with defaults", async () => {
  const sb = await fakeSupabase(); sb.state.down = true;
  await assert.rejects(() => restoreFromRemote(new SupabaseKV({ url: sb.url, key: KEY }), tmp()), /Supabase error 503/);
  sb.close();
});

test("clear messages for a wrong key and a missing table", async () => {
  const sb = await fakeSupabase();
  assert.throws(() => new SupabaseKV({ url: sb.url, key: "sb_publishable_" + "y".repeat(20) }), /PUBLISHABLE/);
  await assert.rejects(() => restoreFromRemote(new SupabaseKV({ url: sb.url, key: "sb_secret_" + "z".repeat(30) }), tmp()), /HTTP 401.*starts with "sb_secret_".*40 characters/);
  const missing = new SupabaseKV({ url: sb.url, key: KEY, table: "nope" });
  await assert.rejects(() => restoreFromRemote(missing, tmp()), /table 'kv' not found/);
  sb.close();
});

test("restore pages through more than 200 rows", async () => {
  const sb = await fakeSupabase();
  for (let i = 0; i < 450; i++) sb.rows.set("upload:" + i.toString(16).padStart(16, "0") + ".png", Buffer.from("x").toString("base64"));
  const dir = tmp(); const n = await restoreFromRemote(new SupabaseKV({ url: sb.url, key: KEY }), dir);
  assert.equal(n, 450); assert.equal(fs.readdirSync(path.join(dir, "uploads")).length, 450);
  sb.close();
});

test("ping works against the cloud", async () => {
  const sb = await fakeSupabase();
  await new SupabaseKV({ url: sb.url, key: KEY }).ping();
  assert.ok(sb.state.requests.some((r) => r.includes("limit=1")));
  sb.close();
});

test("permission-denied from Supabase gets a clear fix message", async () => {
  const fetchImpl = async () => new Response('{"code":"42501","message":"permission denied for table kv"}', { status: 403 });
  await assert.rejects(() => new SupabaseKV({ url: "https://x.supabase.co", key: KEY, fetchImpl }).loadAll(), /grant select, insert, update, delete on public\.kv to service_role/);
});
