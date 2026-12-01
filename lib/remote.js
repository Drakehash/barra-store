"use strict";
/**
 * Optional cloud copy of the store's data, so the site survives hosts that wipe their disk on restart (e.g. Render's free plan).
 * Uses Supabase's REST API (PostgREST) with a tiny key/value table, so there are no extra dependencies:
 *
 *   create table kv (key text primary key, value text not null, updated_at timestamptz not null default now());
 *   alter table kv enable row level security;   -- no policies: only the secret key can read/write
 */
const fs = require("fs");
const path = require("path");

const UPLOAD_NAME_RE = /^[a-f0-9]{16}\.png$/;

class SupabaseKV {
  constructor({ url, key, table = "kv", fetchImpl = globalThis.fetch }) {
    key = (key || "").trim();                                                    // tolerate a stray space/newline from copy-paste
    url = (url || "").trim();
    if (!/^https?:\/\//.test(url)) throw new Error("SUPABASE_URL must look like https://xxxx.supabase.co");
    if (key.length < 20) throw new Error("SUPABASE_SECRET_KEY is missing or too short");
    if (key.startsWith("sb_publishable_")) throw new Error("SUPABASE_SECRET_KEY is the PUBLISHABLE key (sb_publishable_...). Use the secret key (sb_secret_...).");
    this.base = `${url.replace(/\/+$/, "")}/rest/v1/${table}`;
    this.key = key;
    this.fetch = fetchImpl;
  }

  headers(extra = {}) {
    const h = { apikey: this.key, "Content-Type": "application/json", ...extra };
    if (this.key.startsWith("eyJ")) h.Authorization = `Bearer ${this.key}`;      // legacy service_role keys are JWTs; new sb_secret_ keys are not
    return h;
  }

  async request(url, opts) {
    let res;
    try { res = await this.fetch(url, { ...opts, signal: AbortSignal.timeout(15_000) }); }
    catch (e) { throw new Error(`Could not reach Supabase: ${e.message}`); }
    if (!res.ok) {
      const body = (await res.text().catch(() => "")).slice(0, 300);
      if (res.status === 404 || /relation .* does not exist|PGRST205/.test(body)) throw new Error("Supabase table 'kv' not found. Run the SQL from the README in the Supabase SQL Editor.");
      if (/42501|permission denied/.test(body)) throw new Error("Supabase says the key is fine but the table 'kv' has no permissions. Run this in the Supabase SQL Editor: grant select, insert, update, delete on public.kv to service_role;");
      if (res.status === 401 || res.status === 403) {
        const k = this.key;
        const shape = `your key starts with "${k.slice(0, 10)}", is ${k.length} characters long${k !== k.trim() ? " and has a space/newline at an end" : ""}`;
        throw new Error(`Supabase rejected the key (HTTP ${res.status}: ${body.replace(/\s+/g, " ")}). Use the SECRET key (sb_secret_...), not the publishable/anon one. For reference, ${shape}.`);
      }
      throw new Error(`Supabase error ${res.status}: ${body}`);
    }
    return res;
  }

  /** Returns every stored row as { key: value }. An empty object means "nothing saved yet". */
  async loadAll() {
    const out = {};
    const page = 200;
    for (let from = 0; ; from += page) {
      const res = await this.request(`${this.base}?select=key,value&order=key.asc`, { headers: this.headers({ Range: `${from}-${from + page - 1}`, "Range-Unit": "items" }) });
      const rows = await res.json();
      for (const r of rows) out[r.key] = r.value;
      if (rows.length < page) break;
    }
    return out;
  }

  /** Tiny read; keeps a free Supabase project from being paused for inactivity. */
  async ping() { await this.request(`${this.base}?select=key&limit=1`, { headers: this.headers() }); }

  async put(key, value) {
    await this.request(`${this.base}?on_conflict=key`, {
      method: "POST",
      headers: this.headers({ Prefer: "resolution=merge-duplicates,return=minimal" }),
      body: JSON.stringify([{ key, value, updated_at: new Date().toISOString() }]),
    });
  }
}

/** Copy everything from the cloud into the local data folder (cloud wins). Throws if the cloud can't be read. */
async function restoreFromRemote(remote, dataDir) {
  const rows = await remote.loadAll();
  fs.mkdirSync(path.join(dataDir, "uploads"), { recursive: true });
  const files = { catalog: "catalog.json", orders: "orders.json", checkouts: "checkouts.json" };
  let restored = 0;
  for (const [k, v] of Object.entries(rows)) {
    if (files[k]) { JSON.parse(v); fs.writeFileSync(path.join(dataDir, files[k]), v); restored++; }
    else if (k.startsWith("upload:") && UPLOAD_NAME_RE.test(k.slice(7))) { fs.writeFileSync(path.join(dataDir, "uploads", k.slice(7)), Buffer.from(v, "base64")); restored++; }
  }
  return restored;
}

module.exports = { SupabaseKV, restoreFromRemote, UPLOAD_NAME_RE };
