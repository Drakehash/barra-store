# BarraStore: cosmetics shop for your Minecraft server

A website where players pick cosmetics, pay with Stripe, and get them in-game automatically.
You manage prices and items from a password-protected admin page. No code needed.

```
Player pays on site -> Stripe -> your site -> BarraStoreLink plugin (or RCON) -> LuckPerms gives the permission
```

Every item grants a LuckPerms permission `barracosmetics.<item_id>`. Your cosmetic plugins check that permission
(see "Making the cosmetics work in-game" at the bottom).

---

## Part 1: Put the website online for free (about 20 minutes)

You need three free accounts: **GitHub**, **Supabase** (saves your prices/items/orders) and **Render** (runs the site).
Neither Supabase nor Render's free plan needs a credit card. Stripe has no monthly fee (it takes a cut of each sale), but the
account holder normally has to be an adult, so ask a parent/guardian to own it if you're under 18.

1. **GitHub:** upload this folder to a repository (the hidden `.github` folder must be included: it builds the plugin jar).
2. **Supabase** (supabase.com): New project (pick a region near you, save the database password somewhere, you won't need it again).
   - Open **SQL Editor > New query**, paste everything from `supabase.sql` (it includes a `grant` line that is required), click **Run**.
   - Open **Project Settings > API Keys** (or "API"). Copy the **Project URL** (`https://xxxx.supabase.co`) and the
     **secret key** (`sb_secret_...`, or the legacy `service_role` key). Never use the publishable/anon key and never share the secret one.
3. **Stripe** (stripe.com): Test mode first. Copy the **Secret key** (`sk_test_...`) from Developers > API keys.
4. **Render** (render.com): New > **Blueprint** > pick your repo. Fill in:
   | Name | Put this |
   |---|---|
   | `SITE_URL` | the address Render gives you, e.g. `https://barra-store.onrender.com` (set after first deploy, then redeploy) |
   | `STRIPE_SECRET_KEY` | the `sk_test_...` key |
   | `STRIPE_WEBHOOK_SECRET` | fill in at step 5 |
   | `ADMIN_PASSWORD` | a long, unique password (12+ characters) |
   | `PLUGIN_KEY` | a random secret, 24+ characters (save it, you need it in Part 2) |
   | `SUPABASE_URL` | the Project URL from step 2 |
   | `SUPABASE_SECRET_KEY` | the secret key from step 2 |
5. **Stripe webhook:** Developers > Webhooks > Add endpoint: URL `https://YOUR-SITE/webhook`, events
   `checkout.session.completed` and `checkout.session.async_payment_succeeded`. Copy the **Signing secret** (`whsec_...`) into Render as `STRIPE_WEBHOOK_SECRET`.
6. Open `https://YOUR-SITE/`: that's your store. **That link is what you share.** Admin is at `https://YOUR-SITE/admin`.
   In the Render logs you should see `Supabase is empty, starting with the default shop` the first time, then `Loaded N saved items from Supabase` after restarts.

**How the free plan behaves:** Render puts a free site to sleep after 15 minutes without visits and wakes it in about a minute.
Your plugin checks the site every 10 seconds, which keeps it awake while your server is running. Because all your data lives in Supabase,
restarts and sleeping lose nothing. A Stripe payment made while the site is asleep is retried by Stripe until the site wakes up and saves it.
If the site can't reach Supabase it refuses to start rather than risk overwriting your data. Supabase can pause free projects that go unused for a while, so the site makes a tiny request to it twice a day to keep it active. If it ever does pause, press Restore in the Supabase dashboard.
If you can pay later: a paid Render plan with a disk works too. Remove the Supabase values and set `DATA_DIR` to the disk's path.

## Part 2: Connect it to your Minecraft server

**Option A: plugin (recommended; works on hosts like Akliz that don't expose RCON)**
1. In your GitHub repo open the **Actions** tab > latest "Build" run > download the **BarraStoreLink** artifact. It's `BarraStoreLink.jar`.
2. Put the jar in your server's `plugins/` folder and restart once.
3. Edit `plugins/BarraStoreLink/config.yml`: set `site-url` (your https address) and `key` (the same `PLUGIN_KEY`). Restart.
4. The console should say `Checking https://... for orders every 10s`. Make sure **LuckPerms** is installed.

**Option B: RCON** (if your host allows it): set `enable-rcon=true`, `rcon.port`, `rcon.password` in `server.properties`, then set `RCON_HOST`, `RCON_PORT`, `RCON_PASSWORD` on the site. Don't expose the RCON port to the whole internet if you can avoid it. Prefer the plugin.

You can use both. Each order is delivered once and failed orders retry automatically (the Orders tab shows why, and has a Retry button).

## Part 3: Day-to-day with the admin page (`/admin`)

- **Change a price:** Items tab, click the price, type the new one, Enter. It's live immediately.
- **Add an item:** "Add item". Give it a name, price, category, an icon (pick one from the library or upload a PNG),
  and the command(s) to run. `{player}` is replaced by the buyer's name. Default: `lp user {player} permission set barracosmetics.my_item true`.
- **Hide an item** without deleting it: toggle "enabled".
- **Bundles:** pick the included items; the site shows the saving automatically.
- **Orders tab:** see who bought what, and retry anything stuck.

Safety built in: prices are always checked on the server, never trusted from the browser. The store can only ever
run commands starting with `lp user ` (change with `ALLOWED_PREFIXES`, separate several with `|`), and the plugin enforces the same list on its side.

## Going live

1. Test in Stripe test mode with card `4242 4242 4242 4242`, any future date, any CVC. Buy something, watch the console, check `/lp user YOU permission info`.
2. Switch Stripe to Live, replace `STRIPE_SECRET_KEY`, create a **live** webhook and replace `STRIPE_WEBHOOK_SECRET`.
3. Follow Mojang's commercial rules: sell **cosmetics only**, nothing that gives a gameplay advantage, and make sure you're allowed to run payments (see the Stripe note above).

## Making the cosmetics work in-game

The store only hands out permissions. The visuals come from plugins you choose. Typical mapping:

| Category | Permission | What to use |
|---|---|---|
| Kill Effects, Trails | `barracosmetics.<id>` | A particle/cosmetics plugin whose effects can be permission-gated, or a small custom plugin |
| Chat Tags / Name Styles | `barracosmetics.tag_<x>` | LuckPerms meta/prefix with a chat plugin: e.g. a LuckPerms meta + `/tag` command plugin |
| Weapon / Armour Skins | `barracosmetics.sword_<x>` | A resource pack using custom model data, plus a `/skin` command that checks the permission |

Ask me and I'll build any of these for you.

## Running it on your own computer / tests

```
npm install
cp .env.example .env     # fill it in
npm start                # http://localhost:3000
npm test                 # needs Node 22 and a JDK (the plugin tests compile Java)
```

To regenerate icons/catalog defaults after editing `tools/build_assets.py`: `npm run assets`.
Note: `catalog.json` only seeds a **new** data folder. Once the site is running, your admin changes live in `DATA_DIR/catalog.json`.

## What's tested and what isn't

Tested automatically: pricing, validation, Stripe webhook signature handling, order queue and retries, admin API, RCON delivery
(against a fake RCON server), the plugin code against the real site server (using stand-ins for the Minecraft API).
**Not tested:** loading the plugin on a real Paper server, real Stripe payments, the Dockerfile build, and Render. Do a test-mode purchase before launch.
