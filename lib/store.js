"use strict";
/**
 * Data layer: the editable catalog, durable orders, and checkout snapshots.
 * Everything lives as small JSON files in DATA_DIR and is written atomically.
 */
const fs = require("fs");
const path = require("path");

const USERNAME_RE = /^\.?[A-Za-z0-9_]{3,16}$/;
const RARITIES = ["common", "uncommon", "rare", "epic", "legendary"];
const MAX_ATTEMPTS = 300;
const BACKOFF_MS = [60_000, 120_000, 300_000, 900_000];     // then every 15 min, ~3 days in total
const LEASE_MS = 90_000;

class ValidationError extends Error {}

function atomicWrite(file, data) {
  const tmp = `${file}.${process.pid}.tmp`;
  fs.writeFileSync(tmp, data);
  fs.renameSync(tmp, file);
}
function readJson(file, fallback) {
  try { return JSON.parse(fs.readFileSync(file, "utf8")); } catch { return fallback; }
}

/** May the server run this command? Only whitelisted prefixes (default "lp user "). */
function commandAllowed(cmd, prefixes) {
  if (typeof cmd !== "string" || cmd.length === 0 || cmd.length > 200) return false;
  if (/[\u0000-\u001f\u007f]/.test(cmd)) return false;                 // no newlines / tabs / control chars
  const c = cmd.toLowerCase();
  return prefixes.some((p) => c.startsWith(p.toLowerCase()));
}

class Store {
  constructor({ dataDir, seedPath, publicDir, allowedPrefixes = ["lp user "] }) {
    this.dataDir = dataDir;
    this.publicDir = publicDir;
    this.uploadsDir = path.join(dataDir, "uploads");
    this.allowedPrefixes = allowedPrefixes;
    fs.mkdirSync(this.uploadsDir, { recursive: true });

    this.catalogFile = path.join(dataDir, "catalog.json");
    this.ordersFile = path.join(dataDir, "orders.json");
    this.checkoutsFile = path.join(dataDir, "checkouts.json");

    if (!fs.existsSync(this.catalogFile)) fs.copyFileSync(seedPath, this.catalogFile);   // first run: start from the default shop
    this.catalog = readJson(this.catalogFile, null);
    if (!this.catalog) throw new Error("catalog.json is corrupt");
    this.orders = readJson(this.ordersFile, {});
    this.checkouts = readJson(this.checkoutsFile, {});
    this.pruneCheckouts();
    this.remote = null; this.dirty = new Map(); this._flushing = null; this.remoteError = null;
  }

  /* ------------------------------------------------------------ optional cloud copy (see lib/remote.js) */
  /** Start mirroring every save to the cloud, and push everything we currently hold. */
  attachRemote(remote) {
    this.remote = remote;
    this.sync("catalog", JSON.stringify(this.catalog));
    this.sync("orders", JSON.stringify(this.orders));
    this.sync("checkouts", JSON.stringify(this.checkouts));
    for (const f of fs.readdirSync(this.uploadsDir)) if (/^[a-f0-9]{16}\.png$/.test(f)) this.sync(`upload:${f}`, fs.readFileSync(path.join(this.uploadsDir, f)).toString("base64"));
  }
  sync(key, text) {
    if (!this.remote) return;
    this.dirty.set(key, text);
    this.flushRemote().catch((err) => { this.remoteError = err.message; });     // callers that must be sure await flushRemote() themselves
  }
  /** Resolves when everything is saved in the cloud; rejects if it couldn't be (the data stays queued and is retried). */
  flushRemote() {
    if (!this.remote) return Promise.resolve();
    if (this._flushing) return this._flushing;
    this._flushing = (async () => {
      try {
        while (this.dirty.size) {
          const [k, v] = this.dirty.entries().next().value;
          await this.remote.put(k, v);
          if (this.dirty.get(k) === v) this.dirty.delete(k);               // unchanged while we were writing
        }
        this.remoteError = null;
      } catch (err) { this.remoteError = err.message; throw err; }
      finally { this._flushing = null; }
    })();
    return this._flushing;
  }
  saveUpload(name, buffer) {
    fs.writeFileSync(path.join(this.uploadsDir, name), buffer);
    this.sync(`upload:${name}`, buffer.toString("base64"));
  }

  /* ------------------------------------------------------------ catalog */
  saveCatalog() { atomicWrite(this.catalogFile, JSON.stringify(this.catalog, null, 2)); this.sync("catalog", JSON.stringify(this.catalog)); }
  item(id) { return this.catalog.items.find((i) => i.id === id); }

  /** What the public website sees: enabled items only, no commands, bundle value computed live. */
  publicCatalog() {
    const items = [];
    for (const it of this.catalog.items) {
      if (!it.enabled) continue;
      const { commands, ...rest } = it;
      if (it.includes) {
        const parts = it.includes.map((id) => this.item(id));
        if (parts.some((p) => !p)) continue;                              // broken bundle: hide it
        rest.value = Math.round(parts.reduce((s, p) => s + p.price, 0) * 100) / 100;
      }
      items.push(rest);
    }
    return { brand: this.catalog.brand, currency: this.catalog.currency, categories: this.catalog.categories, items };
  }

  iconExists(icon) {
    if (typeof icon !== "string" || icon.includes("..") || !/^(icons|uploads)\/[A-Za-z0-9_./-]+\.png$/.test(icon)) return false;
    const base = icon.startsWith("uploads/") ? this.uploadsDir : path.join(this.publicDir, "icons");
    const rel = icon.replace(/^(icons|uploads)\//, "");
    return fs.existsSync(path.join(base, rel));
  }

  /** Validate + normalise an item coming from the admin panel. Throws ValidationError. */
  cleanItem(input, existing) {
    const bad = (m) => { throw new ValidationError(m); };
    if (!input || typeof input !== "object") bad("Missing item data.");
    const id = existing ? existing.id : String(input.id ?? "");
    if (!existing) {
      if (!/^[a-z0-9_]{2,40}$/.test(id)) bad("ID must be 2-40 characters: lowercase letters, numbers, underscores.");
      if (this.item(id)) bad(`An item with ID "${id}" already exists.`);
    }
    const name = String(input.name ?? "").trim();
    if (!name || name.length > 40) bad("Name must be 1-40 characters.");
    const category = String(input.category ?? "");
    if (!this.catalog.categories.some((c) => c.id === category)) bad("Unknown category.");
    const price = Number(input.price);
    if (!Number.isFinite(price) || price < 0.5 || price > 500) bad("Price must be between 0.50 and 500.00 (Stripe's minimum charge is 0.50).");
    const rarity = String(input.rarity ?? "");
    if (!RARITIES.includes(rarity)) bad("Unknown rarity.");
    const description = String(input.description ?? "").trim();
    if (description.length > 200) bad("Description is too long (max 200 characters).");
    const icon = String(input.icon ?? "");
    if (!this.iconExists(icon)) bad("Pick an icon.");
    const enabled = input.enabled !== false;

    const out = { id, name, category, price: Math.round(price * 100) / 100, rarity, description, icon, enabled };

    if (category === "bundle") {
      const inc = Array.isArray(input.includes) ? [...new Set(input.includes.map(String))] : [];
      if (inc.length < 2 || inc.length > 10) bad("A bundle needs 2-10 items.");
      for (const x of inc) {
        const p = this.item(x);
        if (!p || p.category === "bundle" || x === id) bad(`Bundle can't include "${x}".`);
      }
      out.includes = inc; out.commands = [];
    } else {
      const cmds = Array.isArray(input.commands) ? input.commands.map((c) => String(c).trim()).filter(Boolean) : [];
      if (!cmds.length || cmds.length > 10) bad("Add 1-10 commands.");
      for (const c of cmds) {
        if (!c.includes("{player}")) bad(`Command must include {player}: ${c}`);
        if (!commandAllowed(c, this.allowedPrefixes)) bad(`Command not allowed: "${c.slice(0, 60)}". Allowed starts: ${this.allowedPrefixes.map((p) => `"${p.trim()}"`).join(", ")}`);
      }
      out.commands = cmds;
    }
    return out;
  }

  addItem(input) { const it = this.cleanItem(input, null); this.catalog.items.push(it); this.saveCatalog(); return it; }

  updateItem(id, input) {
    const cur = this.item(id);
    if (!cur) throw new ValidationError("Item not found.");
    const next = this.cleanItem({ ...cur, ...input }, cur);
    if (next.category === "bundle" && this.catalog.items.some((b) => (b.includes || []).includes(id)))
      throw new ValidationError("This item is inside a bundle, so it can't become a bundle.");
    Object.keys(cur).forEach((k) => delete cur[k]);
    Object.assign(cur, next);
    this.saveCatalog();
    return cur;
  }

  deleteItem(id) {
    const cur = this.item(id);
    if (!cur) throw new ValidationError("Item not found.");
    const parent = this.catalog.items.find((b) => (b.includes || []).includes(id));
    if (parent) throw new ValidationError(`Remove it from the bundle "${parent.name}" first.`);
    this.catalog.items = this.catalog.items.filter((i) => i.id !== id);
    this.saveCatalog();
  }

  /* ------------------------------------------------------------ cart -> commands */
  /** Expand bundles into plain item ids (unique). */
  expandItems(ids) {
    const out = new Set();
    for (const id of ids) {
      const it = this.item(id);
      if (!it) throw new Error(`Unknown item: ${id}`);
      for (const inc of it.includes || [id]) { if (!this.item(inc)) throw new Error(`Unknown item: ${inc}`); out.add(inc); }
    }
    return [...out];
  }

  commandsFor(ids, player) {
    if (!USERNAME_RE.test(player)) throw new Error("Bad username");
    const seen = new Set(); const cmds = [];
    for (const id of ids) {
      for (const raw of this.item(id).commands) {
        const cmd = raw.replaceAll("{player}", player);
        if (!commandAllowed(cmd, this.allowedPrefixes)) throw new Error(`Command not allowed: ${cmd.slice(0, 60)}`);
        if (!seen.has(cmd)) { seen.add(cmd); cmds.push(cmd); }
      }
    }
    return cmds;
  }

  /* ------------------------------------------------------------ checkouts (snapshot at purchase time) */
  saveCheckout(sessionId, snap) {
    this.checkouts[sessionId] = { ...snap, createdAt: Date.now() };
    atomicWrite(this.checkoutsFile, JSON.stringify(this.checkouts));
    this.sync("checkouts", JSON.stringify(this.checkouts));
  }
  pruneCheckouts() {
    const cutoff = Date.now() - 35 * 86_400_000; let changed = false;
    for (const [k, v] of Object.entries(this.checkouts)) if ((v.createdAt || 0) < cutoff) { delete this.checkouts[k]; changed = true; }
    if (changed) atomicWrite(this.checkoutsFile, JSON.stringify(this.checkouts));
  }

  /* ------------------------------------------------------------ orders */
  saveOrders() { atomicWrite(this.ordersFile, JSON.stringify(this.orders, null, 2)); this.sync("orders", JSON.stringify(this.orders)); }

  /** Create the order once per Stripe session. Returns {order, created}. */
  createOrder(sessionId, { player, items, commands }) {
    if (this.orders[sessionId]) return { order: this.orders[sessionId], created: false };
    const order = { id: sessionId, player, items, commands, status: "pending", attempts: 0, nextAttemptAt: 0, leaseUntil: 0,
                    createdAt: new Date().toISOString(), deliveredAt: null, lastError: null };
    this.orders[sessionId] = order; this.saveOrders();
    return { order, created: true };
  }

  /** Orders ready to be delivered now (pending, not leased, backoff elapsed). */
  due(now = Date.now()) {
    return Object.values(this.orders).filter((o) => o.status === "pending" && o.nextAttemptAt <= now && o.leaseUntil <= now);
  }
  lease(order, now = Date.now()) { order.leaseUntil = now + LEASE_MS; this.saveOrders(); }

  markDelivered(order, now = Date.now()) {
    order.status = "delivered"; order.deliveredAt = new Date(now).toISOString(); order.leaseUntil = 0; order.lastError = null;
    this.saveOrders();
  }
  markFailed(order, error, now = Date.now()) {
    order.attempts += 1; order.lastError = String(error).slice(0, 300); order.leaseUntil = 0;
    if (order.attempts >= MAX_ATTEMPTS) order.status = "failed";
    else order.nextAttemptAt = now + BACKOFF_MS[Math.min(order.attempts - 1, BACKOFF_MS.length - 1)];
    this.saveOrders();
  }
  /** Retry a stuck order. Orders that never got built are rebuilt from the saved payment details. */
  retry(id) {
    const o = this.orders[id];
    if (!o || o.status === "delivered") throw new ValidationError("Order not found or already delivered.");
    if (!o.commands.length) {
      try {
        const ids = this.expandItems(String(o.raw?.items || "").split(",").filter(Boolean));
        if (!ids.length) throw new Error("no items recorded");
        o.commands = this.commandsFor(ids, String(o.raw?.username || o.player)); o.items = ids; o.player = String(o.raw.username);
      } catch (e) { throw new ValidationError(`Still can't build this order: ${e.message}`); }
    }
    o.status = "pending"; o.attempts = 0; o.nextAttemptAt = 0; o.leaseUntil = 0; this.saveOrders();
    return o;
  }
  recentOrders(n = 100) {
    return Object.values(this.orders).sort((a, b) => b.createdAt.localeCompare(a.createdAt)).slice(0, n);
  }
}

module.exports = { Store, ValidationError, USERNAME_RE, RARITIES, commandAllowed, MAX_ATTEMPTS };
