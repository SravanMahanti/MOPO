# MOPO Deployment Guide (Phase 0)

**Status: deployment-ready on paper, NOT yet deployed anywhere.** Nothing in
this repo deploys itself. Follow the checklist below; the first live deploy
needs Sravan to create the Render + Vercel accounts and paste in the secrets.

## Recommended target

| Piece | Where | Why |
|---|---|---|
| Backend (Spring Boot, needs FFmpeg) + Postgres | **Render** (Docker web service + managed Postgres) | FFmpeg is in the Docker image; Render gives a health-checked Docker deploy with no server to manage |
| Frontend (Next.js) | **Vercel** (Root Directory: `mopo-web`) | Made by the Next.js team; zero-config Next.js builds, preview URL per PR |

**Region: Singapore** for both Render services — closest to testers in India.
Both services must be in the same region so the backend can reach the
database over Render's internal network.

## Cost — free first, upgrade only when needed (Sravan's decision, 30 Nov 2026)

**Do not pay for anything now. Start on free tiers, $0/mo.**

| Stage | What changes | Cost |
|---|---|---|
| **Now — free** | Render Free web service (512 MB, 750 hrs/mo, sleeps after 15 min idle, ~30–60 s to wake) + Free Postgres ($0, **expires after 30 days**) + Vercel Hobby ($0) | **$0/mo** |
| **When ready to demo to real testers** | Render web service → Starter ($7/mo, always-on) + Postgres → Starter ($6/mo, does not expire) | **$13/mo** (frontend still free) |
| **When the demo is commercial / to studios, or Hobby caps are hit** | Vercel → Pro ($20/mo) | **~$33/mo total** |

Notes:

- **Free web service sleeps after 15 min idle.** The first request after a
  sleep takes ~30–60 s to wake the service. That is fine for testing with a
  few testers; it is the reason to upgrade to Starter ($7/mo) before showing
  it to real testers who should not wait.
- **Free Postgres expires after 30 days** (some older guides say 90 days —
  check the dashboard at deploy time). If the database holds anything that
  matters by then, upgrade it to the $6/mo Starter plan before expiry, or
  the data is lost.
- **Vercel Hobby is $0 but restricted to personal, non-commercial use.** MOPO
  charges studios, so the frontend moves to Pro ($20/mo, includes a $20
  usage credit) before any commercial demo. Do not ship a commercial SaaS on
  Hobby.
- Stripe, TMDB, Gemini, Claude, OpenAI, SerpAPI and Twitter/X are all
  pay-as-you-go / free-tier APIs — no fixed monthly cost until usage grows.
  AI has no per-user cost caps yet (Phase 2 work); keep the free tiers small
  until caps land.

## Accounts Sravan must create

1. **Render** (render.com) — Hobby workspace, free to start. Render may ask
   for a card on file even for free services (no charge on the free tier) —
   add it at dashboard.render.com/billing if prompted.
2. **Vercel** (vercel.com) — **Hobby (free)** to start. Pro ($20/mo) only
   later, when the demo is commercial (see cost table above).
3. **Stripe** (stripe.com) — account + test keys first; live keys only when
   billing is actually switched on (`STRIPE_ENABLED=true`).
4. **TMDB** (themoviedb.org/settings/api) — free API key.
5. **Google AI Studio** — Gemini API key (optional; AI degrades to heuristics
   without it). **Anthropic Console** — Claude API key (optional fallback).
6. **Domain (optional)** — e.g. `mopo.com` / `app.mopo.com`. The code
   currently allows those origins in CORS; point DNS at Render/Vercel when
   the domain is bought. No domain is required to go live (Render and Vercel
   give free `*.onrender.com` / `*.vercel.app` URLs).

## Secrets Sravan must provide (never in the repo)

Generate with `openssl rand -base64 48`. Set them in the Render dashboard
(web service > Environment) and in Vercel (project > Settings > Environment
Variables). See `.env.example` for the full list.

| Secret | Where it goes | Notes |
|---|---|---|
| `JWT_SECRET` | Render | **Required.** Random, at least 32 chars. App refuses to start in prod without it. |
| `MOPO_ENCRYPTION_KEY` | Render | **Required (Phase 1).** Base64-encoded 256-bit key (`openssl rand -base64 32`). Encrypts Instagram tokens at rest; app refuses to start in prod without it. Losing it makes stored Instagram tokens undecryptable — users just re-connect. |
| `DATABASE_PASSWORD` | Render (from database) | **Required.** Set by Render's managed Postgres; must not be `mopo`. |
| `MOPO_ADMIN_EMAIL` / `MOPO_ADMIN_PASSWORD` | Render | First admin only; min 12 chars. Created once, never reset. Leave blank to skip. |
| `STRIPE_API_KEY`, `STRIPE_WEBHOOK_SECRET` | Render | Only when `STRIPE_ENABLED=true`. Use test keys first. |
| `TMDB_API_KEY` | Render | Movie data. Without it, the catalog stays empty except seeded movies. |
| `GEMINI_API_KEY`, `CLAUDE_API_KEY` | Render | AI features; heuristics only without them. |
| `NEXT_PUBLIC_API_URL` | Vercel | The Render backend URL, e.g. `https://mopo-backend.onrender.com`. |
| `NEXT_PUBLIC_GOOGLE_CLIENT_ID` | Vercel (+ `GOOGLE_WEB_CLIENT_ID` on Render) | Google Sign-In; same client ID on both sides. |

**Rotation warning:** the old demo passwords (`studio123` / `fan123` /
`admin123`) and the old default JWT secret were public in this repo. They no
longer exist in code, but anything ever deployed with them must be treated as
compromised — rotate the JWT secret and delete any demo users from that
database before going live.

## Deploy checklist (do in order)

### Backend — Render
- [ ] Create a Render account and a Hobby workspace (free; a card on file may
      be requested even for the free tier — no charge).
- [ ] In Render: New > Blueprint, select the `SravanMahanti/MOPO` repo, pick
      the `main` branch (after this PR is merged). Render creates
      `mopo-backend` (Docker) and `mopo-db` (Postgres) from `render.yaml`.
- [ ] Confirm the plan is **Free for both** ($0) and the region is
      **Singapore** for both (the Blueprint sets this from `render.yaml` —
      double-check in the dashboard before deploying).
- [ ] In the web service > Environment, set `JWT_SECRET` (generate a fresh
      one), `MOPO_ENCRYPTION_KEY` (generate with `openssl rand -base64 32`),
      `MOPO_ADMIN_EMAIL` / `MOPO_ADMIN_PASSWORD`, and any API keys.
      Leave `STRIPE_ENABLED=false` until billing is tested.
- [ ] Deploy. Watch the logs: the app must log
      `Startup secret validation passed (prod profile)` and then Flyway
      applying V1–V26 against the empty Postgres. If it exits with
      `MOPO refused to start in the prod profile`, the error lists exactly
      which secret is missing.
- [ ] Check `https://<your-backend>.onrender.com/actuator/health` returns
      `{"status":"UP"}`. (Anonymous — only health/info are public.) Note the
      free service sleeps after 15 min idle, so the first check after a pause
      takes ~30–60 s to wake.
- [ ] Log in with the admin account created from `MOPO_ADMIN_*`, then
      **change its password** and confirm no demo users exist
      (`studio@mopo.com`, `fan@mopo.com`, `admin@mopo.com` must not be there).

### Frontend — Vercel
- [ ] Create a Vercel project from the same repo, **Root Directory:
      `mopo-web`**, Framework Preset: Next.js. Start on the **Hobby (free)**
      plan.
- [ ] Set environment variables: `NEXT_PUBLIC_API_URL` (the Render backend
      URL), `NEXT_PUBLIC_GOOGLE_CLIENT_ID` (if Google Sign-In is used).
- [ ] Deploy. Confirm the site loads and login against the Render backend
      works (check the browser network tab: API calls go to the Render URL,
      not localhost).
- [ ] Upgrade the Vercel project to **Pro ($20/mo)** only before a commercial
      demo to studios or when Hobby caps are hit (Hobby is non-commercial
      only).

### When ready to demo to real testers (upgrade, $13/mo)
- [ ] In Render, change the web service plan Free → **Starter ($7/mo)** so it
      stays always-on (no more 15-min sleep / cold starts).
- [ ] Change the database plan Free → **Starter ($6/mo)** so it no longer
      expires after 30 days. Do this **before** the free Postgres expiry date
      shown in the Render dashboard, or the data is lost.
- [ ] Backups: Render Postgres paid plans include backups/PITR; confirm the
      backup schedule in the Render dashboard.

### Before real users
- [ ] Stripe: switch from test keys to live keys only after a test checkout
      succeeds end-to-end (Phase 1 fixes webhook idempotency — do not sell
      subscriptions until then).
- [ ] Domain + CORS: if a custom domain is bought, update
      `SecurityConfig.corsConfigurationSource()` — it currently allows
      `https://app.mopo.com` and `https://mopo.com`.
- [ ] Instagram publishing stays **dev-only** until Meta Business app review
      passes (Phase 2/4). Do not promise it to studios yet.

## Local verification (what Phase 0 verified, and what it did not)

- `mvn clean verify` against H2 (tests) — see the PR's CI run. **CI is
  currently failing on the PR (Nov 30, two runs, ~25 s, no surefire
  reports); the cause is not yet identified from the available tools — see
  the PR description / phase0 report §7. Do not merge until CI is green.**
- A full clean boot against empty Postgres + Flyway V1–V26 was **not**
  verified locally (a local run of the repo needs Sravan's go-ahead; the CI
  job runs the test suite only). Before the first Render deploy, run locally:
  `docker compose -f docker-compose.prod.yml up --build` with a `.env` file,
  then check `/actuator/health` and that no demo users are created.
- The `jdbc:${DATABASE_URL}` handling in `application-prod.properties`
  (Render injects `postgres://…`) is a **verify-at-deploy item**: confirm
  the backend actually connects on the first Render deploy; if it fails,
  set `JDBC_DATABASE_URL` explicitly to a `jdbc:postgresql://…` URL.

## What is intentionally NOT in this phase

- No live deploy, no merge to `main` (this is a draft PR), no charges.
- No DMCA real submission, no TMDB `/movie/changes` fix, no auth-refresh fix
  — those are Phase 1/2. This phase only stops the bleeding and makes the
  app deployable.
- The 69.5 MB `.mov` was removed from the working tree in this PR, but it
  still exists in git history. A history rewrite (`git filter-repo`) is a
  separate decision for Sravan — it rewrites every commit hash and requires
  everyone to re-clone.
- The abandoned Expo scaffold (`mopo-mobile/` inside the monorepo) was
  already absent from `main` at HEAD `d89155ff` — nothing to delete.
