# Demo test data (movies + B2C AI samples)

Seeding runs on startup when **`mopo.demo.seed-data=true`** (default). Turn off in production:

```bash
export MOPO_DEMO_SEED_DATA=false
```

## What gets loaded

1. **Users** (if missing): `studio@mopo.com` / `studio123`, `fan@mopo.com` / `fan123`, **`admin@mopo.com` / `admin123`** (ADMIN — use for TMDB bulk import API)
2. **Movies**: Pushpa 2 + regional catalog (RRR, Baahubali 2, …) — **idempotent** (skips existing titles)
3. **Extra catalog**: English/international titles (The Dark Knight, Inception, Get Out, Inside Out, …) for mood-journey genres
4. **Scene reactions**: Demo **fan** user gets ~7 sample reactions on **Pushpa 2** (or first movie) so **Scene Vibes** heatmap / alignment work before you tap anything

## Fresh database

To re-run everything from scratch:

- **PostgreSQL**: drop/recreate the DB (or drop all tables), then start the app — Flyway migrates, then `DemoDataSeeder` runs.
- **H2 file**: delete the DB file and restart.

## Already have a DB?

On the next backend restart, missing catalog titles and missing scene-reaction rows for the flagship movie are added automatically (no need to wipe data unless you want a clean slate).

## TMDB movie pipeline

1. Put your **v3 API key** in `application-local.properties` as `tmdb.api-key=...` (see `application-local.properties.example`) or set env `TMDB_API_KEY`. The app uses **`?api_key=`** on `api.themoviedb.org/3` (JWT read token is not used by the Java client today).
2. Optional: `mopo.movie-pipeline.run-bulk-import-on-startup=true` and `mopo.movie-pipeline.import-max-pages=15` for heavier imports.
3. **Manual import** (after login as admin): `POST /api/v1/admin/import-movies` with `Authorization: Bearer <JWT>` from `POST /api/v1/auth/login` as `admin@mopo.com`.

```bash
TOKEN=$(curl -s -X POST http://localhost:8081/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"admin@mopo.com","password":"admin123"}' | jq -r '.data.token')
curl -s -X POST http://localhost:8081/api/v1/admin/import-movies \
  -H "Authorization: Bearer $TOKEN" | jq .
```
