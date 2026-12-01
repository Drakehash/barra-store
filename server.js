"use strict";
/**
 * BarraPVP cosmetics store.
 *   Website        /                 public storefront
 *   Admin panel    /admin            change prices, add items, see orders (password protected)
 *   Checkout       POST /api/checkout       -> Stripe Checkout (prices always come from the server's catalog)
 *   Payment hook   POST /webhook            -> Stripe says "paid" -> order saved -> delivered to Minecraft
 *   Delivery       RCON (optional)  and/or  the BarraStoreLink plugin polling /api/plugin/*
 */
require("dotenv").config();
const fs = require("fs");
const path = require("path");
const crypto = require("crypto");
const express = require("express");
const { Store, ValidationError, USERNAME_RE, commandAllowed } = require("./lib/store");
const { SupabaseKV, restoreFromRemote } = require("./lib/remote");

const ROOT = __dirname;
const sha = (s) => crypto.createHash("sha256").update(String(s)).digest();
const safeEqual = (a, b) => crypto.timingSafeEqual(sha(a), sha(b));

function makeLimiter(max, windowMs) {
  const hits = new Map();
  return (key) => {
    const now = Date.now();
    const arr = (hits.get(key) || []).filter((t) => now - t < windowMs);
    arr.push(now); hits.set(key, arr);
    if (hits.size > 5000) for (const [k, v] of hits) if (!v.some((t) => now - t < windowMs)) hits.delete(k);
    return arr.length > max;
  };
}

function parseCookies(header = "") {
  const out = {};
  for (const part of header.split(";")) { const i = part.indexOf("="); if (i > 0) out[part.slice(0, i).trim()] = part.slice(i + 1).trim(); }
  return out;
}

function createApp({ stripe, rcon = null, env = process.env, dataDir = path.join(ROOT, "data"),
                     seedPath = path.join(ROOT, "catalog.json"), publicDir = path.join(ROOT, "public"), remote = null }) {
  const app = express();
  if (env.TRUST_PROXY) app.set("trust proxy", Number(env.TRUST_PROXY) || 1);
  app.disable("x-powered-by");
  fs.mkdirSync(dataDir, { recursive: true });

  const prefixes = (env.ALLOWED_PREFIXES || "lp user ").split("|").filter(Boolean);
  const store = new Store({ dataDir, seedPath, publicDir, allowedPrefixes: prefixes });
  if (remote) store.attachRemote(remote);
  const logFile = path.join(dataDir, "store.log");
  const log = (line) => { try { fs.appendFileSync(logFile, `${new Date().toISOString()} ${line}\n`); } catch {} if (!env.QUIET) console.log(line); };

  const siteUrl = (env.SITE_URL || "http://localhost:3000").replace(/\/$/, "");
  const isHttps = siteUrl.startsWith("https://");
  const currency = (env.CURRENCY || store.catalog.currency || "usd").toLowerCase();

  /* ---- session secret for admin cookies (persisted so logins survive restarts) ---- */
  let sessionSecret = env.SESSION_SECRET;
  if (!sessionSecret) {
    const f = path.join(dataDir, "session_secret");
    try { sessionSecret = fs.readFileSync(f, "utf8").trim(); } catch {}
    if (!sessionSecret) { sessionSecret = crypto.randomBytes(32).toString("hex"); fs.writeFileSync(f, sessionSecret, { mode: 0o600 }); }
  }
  const hmac = (v) => crypto.createHmac("sha256", sessionSecret).update(v).digest("base64url");
  const makeSession = () => { const exp = String(Date.now() + 12 * 3600_000); return `${exp}.${hmac(exp)}`; };
  const validSession = (tok) => {
    if (!tok) return false;
    const [exp, sig] = String(tok).split(".");
    if (!exp || !sig || !/^\d+$/.test(exp)) return false;
    const want = hmac(exp);
    return sig.length === want.length && crypto.timingSafeEqual(Buffer.from(sig), Buffer.from(want)) && Number(exp) > Date.now();
  };

  /* ---- delivery ---- */
  async function attemptRcon(order) {
    if (!rcon) return;
    if (!order.commands.length) { store.markFailed(order, "Order has no commands"); return; }
    store.lease(order);
    try {
      for (const c of order.commands) if (!commandAllowed(c, prefixes)) throw new Error(`Command not allowed: ${c.slice(0, 60)}`);
      await rcon(order.commands);
      store.markDelivered(order);
      log(`DELIVERED ${order.id} -> ${order.player}: ${order.items.join(",")}`);
    } catch (err) {
      store.markFailed(order, err.message);
      log(`DELIVERY FAILED ${order.id} (attempt ${order.attempts}): ${err.message}`);
    }
  }
  async function processPending() { for (const o of store.due()) await attemptRcon(o); }

  app.use((req, res, next) => {
    res.set({ "X-Content-Type-Options": "nosniff", "X-Frame-Options": "DENY", "Referrer-Policy": "strict-origin-when-cross-origin" });
    next();
  });

  /* ================= Stripe webhook (RAW body, so before express.json) ================= */
  app.post("/webhook", express.raw({ type: "application/json" }), async (req, res) => {
    let event;
    try { event = stripe.webhooks.constructEvent(req.body, req.headers["stripe-signature"], env.STRIPE_WEBHOOK_SECRET); }
    catch (err) { log(`webhook rejected: ${err.message}`); return res.status(400).send("Bad signature"); }

    if (!["checkout.session.completed", "checkout.session.async_payment_succeeded"].includes(event.type)) return res.json({ received: true });
    const session = event.data.object;
    if (session.payment_status !== "paid") return res.json({ received: true, note: "not paid yet" });

    if (store.orders[session.id]) {
      log(`order ${session.id} replay ignored`);
      try { await store.flushRemote(); } catch (err) { log(`cloud save failed: ${err.message}`); return res.status(500).send("Could not save yet, retry"); }
      return res.json({ received: true });
    }
    try {
      let player, ids, commands;
      const snap = store.checkouts[session.id];
      if (snap) ({ player, items: ids, commands } = snap);
      else {
        player = session.metadata?.username;
        ids = store.expandItems((session.metadata?.items || "").split(",").filter(Boolean));
        commands = store.commandsFor(ids, player);
      }
      const { order } = store.createOrder(session.id, { player, items: ids, commands });
      log(`ORDER ${order.id} -> ${player}: ${ids.join(",")}`);
      await attemptRcon(order);
    } catch (err) {
      // Paid but we can't build the order (e.g. item was deleted and the snapshot is gone). Record it so an admin sees it.
      const { order } = store.createOrder(session.id, { player: String(session.metadata?.username || "?").slice(0, 40), items: [], commands: [] });
      order.status = "failed"; order.lastError = `Could not build order: ${err.message}`;
      order.raw = { username: String(session.metadata?.username || "").slice(0, 40), items: String(session.metadata?.items || "").slice(0, 500) };
      store.saveOrders();
      log(`ORDER UNBUILDABLE ${session.id}: ${err.message}`);
    }
    // Don't tell Stripe "got it" until the order is safely stored. If the cloud copy fails, Stripe retries the webhook.
    try { await store.flushRemote(); } catch (err) { log(`cloud save failed: ${err.message}`); return res.status(500).send("Could not save yet, retry"); }
    res.json({ received: true });
  });

  app.use(express.json({ limit: "16kb" }));
  app.use(express.urlencoded({ extended: false, limit: "8kb" }));

  /* ================= public API ================= */
  app.get("/api/catalog", (req, res) => res.set("Cache-Control", "no-store").json(store.publicCatalog()));

  const checkoutLimited = makeLimiter(15, 60_000);
  app.post("/api/checkout", async (req, res) => {
    if (checkoutLimited(req.ip)) return res.status(429).json({ error: "Too many requests. Try again in a minute." });
    try {
      const username = String(req.body?.username ?? "").trim();
      const wanted = Array.isArray(req.body?.items) ? [...new Set(req.body.items.map(String))] : [];
      if (!USERNAME_RE.test(username)) return res.status(400).json({ error: "That doesn't look like a valid Minecraft username." });
      if (!wanted.length || wanted.length > 30) return res.status(400).json({ error: "Your cart is empty." });
      const items = wanted.map((id) => store.item(id));
      if (items.some((i) => !i || !i.enabled)) return res.status(400).json({ error: "An item in your cart isn't available anymore. Refresh the page." });

      const covered = new Set(items.flatMap((i) => i.includes || []));
      const charge = items.filter((i) => !covered.has(i.id));
      const ids = store.expandItems(charge.map((i) => i.id));
      const commands = store.commandsFor(ids, username);            // fail early if an item is misconfigured

      const session = await stripe.checkout.sessions.create({
        mode: "payment",
        line_items: charge.map((i) => ({
          quantity: 1,
          price_data: { currency, unit_amount: Math.round(i.price * 100), product_data: { name: i.name, description: (i.description || i.name).slice(0, 200) } },
        })),
        metadata: { username, items: charge.map((i) => i.id).join(",") },
        payment_intent_data: { description: `${store.catalog.brand || "Store"} cosmetics for ${username}` },
        success_url: `${siteUrl}/?paid=1`,
        cancel_url: `${siteUrl}/?cancelled=1`,
      });
      store.saveCheckout(session.id, { player: username, items: ids, commands });
      log(`checkout ${session.id} for ${username}: ${charge.map((i) => i.id).join(",")}`);
      res.json({ url: session.url });
    } catch (err) {
      log(`checkout error: ${err.message}`);
      res.status(500).json({ error: "Couldn't start checkout. Please try again." });
    }
  });

  /* ================= plugin API (BarraStoreLink polls these) ================= */
  const pluginAuth = (req, res, next) => {
    if (!env.PLUGIN_KEY) return res.status(404).end();
    const m = /^Bearer (.+)$/.exec(req.headers.authorization || "");
    if (!m || !safeEqual(m[1], env.PLUGIN_KEY)) return res.status(401).type("text/plain").send("Unauthorized\n");
    next();
  };
  app.get("/api/plugin/pending", pluginAuth, (req, res) => {
    const lines = [];
    for (const o of store.due().slice(0, 10)) {
      if (!USERNAME_RE.test(o.player) || !o.commands.length || o.commands.some((c) => !commandAllowed(c, prefixes))) {
        store.markFailed(o, "Order failed validation"); continue;
      }
      store.lease(o);
      lines.push(`ORDER\t${o.id}\t${o.player}`, ...o.commands.map((c) => `CMD\t${c}`));
    }
    res.type("text/plain").send(lines.length ? lines.join("\n") + "\nEND\n" : "NONE\n");
  });
  app.post("/api/plugin/ack", pluginAuth, (req, res) => {
    const o = store.orders[String(req.body?.id || "")];
    if (!o || o.status !== "pending") return res.status(404).type("text/plain").send("Unknown order\n");
    if (String(req.body.ok) === "1") { store.markDelivered(o); log(`DELIVERED ${o.id} -> ${o.player} (plugin)`); }
    else { store.markFailed(o, req.body.error || "plugin reported failure"); log(`DELIVERY FAILED ${o.id} (plugin, attempt ${o.attempts}): ${o.lastError}`); }
    res.type("text/plain").send("OK\n");
  });

  /* ================= admin ================= */
  const adminNoIndex = (req, res, next) => { res.set("X-Robots-Tag", "noindex, nofollow"); next(); };
  app.get("/admin", adminNoIndex, (req, res) => res.sendFile(path.join(publicDir, "admin.html")));

  const loginLimited = makeLimiter(8, 60_000);
  app.post("/admin/api/login", adminNoIndex, (req, res) => {
    if (!env.ADMIN_PASSWORD) return res.status(503).json({ error: "Admin is disabled: set ADMIN_PASSWORD." });
    if (loginLimited(req.ip)) return res.status(429).json({ error: "Too many attempts. Wait a minute." });
    if (!safeEqual(req.body?.password ?? "", env.ADMIN_PASSWORD)) return res.status(401).json({ error: "Wrong password." });
    res.set("Set-Cookie", `barra_admin=${makeSession()}; HttpOnly; SameSite=Strict; Path=/admin; Max-Age=43200${isHttps ? "; Secure" : ""}`);
    res.json({ ok: true });
  });
  app.post("/admin/api/logout", (req, res) => {
    res.set("Set-Cookie", `barra_admin=; HttpOnly; SameSite=Strict; Path=/admin; Max-Age=0${isHttps ? "; Secure" : ""}`).json({ ok: true });
  });

  const adminAuth = (req, res, next) => {
    res.set("X-Robots-Tag", "noindex, nofollow");
    if (!validSession(parseCookies(req.headers.cookie).barra_admin)) return res.status(401).json({ error: "Not logged in." });
    if (req.method !== "GET" && req.headers["x-requested-with"] !== "barra-admin") return res.status(403).json({ error: "Bad request." });
    next();
  };
  const wrap = (fn) => (req, res) => {
    try { res.json(fn(req, res)); }
    catch (e) { if (e instanceof ValidationError) return res.status(400).json({ error: e.message }); log(`admin error: ${e.stack || e.message}`); res.status(500).json({ error: "Server error." }); }
  };

  app.get("/admin/api/me", adminAuth, wrap(() => ({ ok: true })));
  app.get("/admin/api/catalog", adminAuth, wrap(() => ({ categories: store.catalog.categories, items: store.catalog.items, allowedPrefixes: prefixes })));
  app.post("/admin/api/items", adminAuth, wrap((req) => store.addItem(req.body)));
  app.put("/admin/api/items/:id", adminAuth, wrap((req) => store.updateItem(req.params.id, req.body)));
  app.delete("/admin/api/items/:id", adminAuth, wrap((req) => { store.deleteItem(req.params.id); return { ok: true }; }));
  app.get("/admin/api/orders", adminAuth, wrap(() => ({ orders: store.recentOrders(100) })));
  app.post("/admin/api/orders/:id/retry", adminAuth, wrap((req) => {
    const o = store.retry(req.params.id); setImmediate(() => processPending().catch(() => {})); return o;
  }));
  app.get("/admin/api/status", adminAuth, wrap(() => ({
    siteUrl, rconConfigured: !!rcon, pluginConfigured: !!env.PLUGIN_KEY, allowedPrefixes: prefixes,
    pending: Object.values(store.orders).filter((o) => o.status === "pending").length,
    failed: Object.values(store.orders).filter((o) => o.status === "failed").length,
  })));

  // custom icon upload: raw PNG body
  app.post("/admin/api/upload", adminAuth, express.raw({ type: "image/png", limit: "120kb" }), wrap((req) => {
    const b = req.body;
    if (!Buffer.isBuffer(b) || b.length < 33 || b.length > 120_000) throw new ValidationError("Send a PNG under 120 KB.");
    if (!b.subarray(0, 8).equals(Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]))) throw new ValidationError("That isn't a PNG file.");
    const w = b.readUInt32BE(16), h = b.readUInt32BE(20);
    if (w < 16 || h < 16 || w > 256 || h > 256) throw new ValidationError("Icon must be between 16x16 and 256x256 pixels.");
    const name = crypto.randomBytes(8).toString("hex") + ".png";
    store.saveUpload(name, b);
    return { icon: `uploads/${name}` };
  }));

  /* ================= static + errors ================= */
  app.use("/uploads", express.static(store.uploadsDir, { index: false, maxAge: "1d" }));
  app.use(express.static(publicDir, { extensions: ["html"], maxAge: "1h" }));
  app.use((err, req, res, next) => {                                  // bad JSON etc.
    if (res.headersSent) return next(err);
    res.status(err.status && err.status < 500 ? err.status : 500).json({ error: "Bad request." });
  });

  app.store = store; app.processPending = processPending;
  return app;
}

/* ---------------- real RCON runner (optional delivery path) ---------------- */
function makeRconRunner(env = process.env) {
  const { Rcon } = require("rcon-client");
  return async function runCommands(cmds) {
    const conn = await Rcon.connect({ host: env.RCON_HOST, port: Number(env.RCON_PORT || 25575), password: env.RCON_PASSWORD, timeout: 8000 });
    try {
      for (const cmd of cmds) {
        const reply = await conn.send(cmd);
        if (/could not be found|unable to find|unknown|no such|error/i.test(reply)) throw new Error(`Command failed (${cmd}): ${reply.slice(0, 120)}`);
      }
    } finally { conn.end().catch(() => {}); }
  };
}

if (require.main === module) {
  const e = process.env;
  const problems = [];
  for (const k of ["STRIPE_SECRET_KEY", "STRIPE_WEBHOOK_SECRET"]) if (!e[k]) problems.push(`${k} is missing`);
  if (!e.ADMIN_PASSWORD || e.ADMIN_PASSWORD.length < 12) problems.push("ADMIN_PASSWORD must be at least 12 characters");
  const rconOn = !!(e.RCON_HOST && e.RCON_PASSWORD);
  if (e.PLUGIN_KEY && e.PLUGIN_KEY.length < 24) problems.push("PLUGIN_KEY must be at least 24 characters");
  if (!rconOn && !e.PLUGIN_KEY) problems.push("Set RCON_HOST + RCON_PASSWORD and/or PLUGIN_KEY so orders can reach Minecraft");
  if (!!e.SUPABASE_URL !== !!e.SUPABASE_SECRET_KEY) problems.push("Set both SUPABASE_URL and SUPABASE_SECRET_KEY (or neither)");
  if (e.SUPABASE_URL && !e.SESSION_SECRET) problems.push("SESSION_SECRET is required with Supabase (keeps your admin login working after restarts)");
  if (problems.length) { console.error("Cannot start:\n - " + problems.join("\n - ")); process.exit(1); }

  (async () => {
    const dataDir = path.resolve(e.DATA_DIR || path.join(ROOT, "data"));
    const remote = e.SUPABASE_URL ? new SupabaseKV({ url: e.SUPABASE_URL, key: e.SUPABASE_SECRET_KEY }) : null;
    if (remote) {
      // Load the saved shop/orders from the cloud BEFORE starting. If we can't, refuse to start rather than risk overwriting them.
      const n = await restoreFromRemote(remote, dataDir);
      console.log(n ? `Loaded ${n} saved items from Supabase` : "Supabase is empty, starting with the default shop");
    }
    const stripe = require("stripe")(e.STRIPE_SECRET_KEY);
    const app = createApp({ stripe, rcon: rconOn ? makeRconRunner(e) : null, dataDir, remote });
    await app.store.flushRemote();
    setInterval(() => {
      app.processPending().catch((err) => console.error("retry loop:", err.message));
      app.store.flushRemote().catch((err) => console.error("cloud save:", err.message));
    }, 30_000).unref();
    if (remote) setInterval(() => remote.ping().catch((err) => console.error("supabase ping:", err.message)), 12 * 3600_000).unref();
    const port = Number(e.PORT || 3000);
    app.listen(port, () => console.log(`Store running on port ${port}  |  admin: /admin  |  delivery: ${[rconOn && "RCON", e.PLUGIN_KEY && "plugin"].filter(Boolean).join(" + ")}${remote ? "  |  saved to Supabase" : ""}`));
  })().catch((err) => { console.error("Cannot start: " + err.message); process.exit(1); });
}

module.exports = { createApp, makeRconRunner };
