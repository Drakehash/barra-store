# BarraStore: cosmetics shop for your Minecraft server

A website where players pick cosmetics, pay with Stripe, and get them in-game automatically.
You manage prices and items from a password-protected admin page. No code needed.

```
Player pays on site -> Stripe -> your site -> BarraStoreLink plugin (or RCON) -> LuckPerms gives the permission
```

Every item grants a LuckPerms permission `barracosmetics.<item_id>`. Your cosmetic plugins check that permission
(see "Making the cosmetics work in-game" at the bottom).

---

## Part 1: Put the website online (about 15 minutes)

You need two accounts: **GitHub** (free) and **Render** (hosting). The paid "Starter" plan is needed because the
site stores your prices and orders on a persistent disk. Free hosting forgets everything on restart.

1. **Upload this folder to a new private GitHub repository.** (GitHub > New repository > "uploading an existing file".
   Don't upload `.env`.) This also makes GitHub build the plugin jar for you (Part 2).
2. **Stripe** (stripe.com): create an account. Use **Test mode** first. Copy the **Secret key** (`sk_test_...`)
   from Developers > API keys. The Stripe account holder normally has to be an adult, so ask a parent/guardian
   to own the Stripe account if you're under 18.
3. **Render** (render.com): New > **Blueprint** > pick your repo. It reads `render.yaml` and asks for:
   | Name | Put this |
   |---|---|
   | `SITE_URL` | The address Render gives you, e.g. `https://barra-store.onrender.com` (set it after the first deploy, then redeploy) |
   | `STRIPE_SECRET_KEY` | the `sk_test_...` key |
   | `STRIPE_WEBHOOK_SECRET` | fill in at step 4 |
   | `ADMIN_PASSWORD` | a long, unique password (12+ characters) |
   | `PLUGIN_KEY` | a random secret, 24+ characters. Make one at e.g. bitwarden.com/password-generator. Save it, you need it in Part 2 |
4. **Stripe webhook:** Developers > Webhooks > Add endpoint:
   URL `https://YOUR-SITE/webhook`, events `checkout.session.completed` and
   `checkout.session.async_payment_succeeded`. Copy its **Signing secret** (`whsec_...`) into Render as
   `STRIPE_WEBHOOK_SECRET`.
5. Open `https://YOUR-SITE/`: that's your store. **That link is what you share.** Admin is at `https://YOUR-SITE/admin`.

Other hosts work too (any VPS, Railway, Fly): the `Dockerfile` is included. Whatever you pick, mount a persistent
volume at `/data` and use HTTPS (Stripe needs it for webhooks).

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
