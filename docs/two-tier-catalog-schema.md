# Two-tier catalog schema (V45 + V46)

Local build, Dec 2026. Migrations:
`mopo-creator-kit-mvp/src/main/resources/db/migration/V45__two_tier_catalog.sql`,
`V46__pgvector_embeddings.sql`. Nothing here is deployed yet.

## Tiers

| `movie.visibility_tier` | Meaning | Dashboard/rails | Recommendations | Search | Detail |
|---|---|---|---|---|---|
| `display` | rich record (poster/metadata) | yes | yes | yes | yes |
| `context_only` | old/poster-less/basic (CC0 Wikidata) | **no** | **no** | yes | yes |
| `hidden` | bad merge / non-film / takedown | no | no | no | 404 |

Search = non-blank `q` on `GET /api/v1/movies` (context auto-included), or
`includeContext=true` on a browse call. `originalLanguage=te` is the exact
Telugu filter; the legacy `language` LIKE filter misses Telugu-original
films whose spoken-language list lacks the "Telugu" token (live: 3,777
shown vs ~4,140 imported).

## Schema (text form)

```
movie (existing + V45 columns)
  visibility_tier      VARCHAR(20) NOT NULL DEFAULT 'display'  CHECK in (display, context_only, hidden)
  quality_score        DOUBLE   -- record richness 0..1
  confidence_score     DOUBLE   -- merge/identity confidence 0..1
  catalog_source       VARCHAR  -- 'tmdb' | 'wikidata' | ...
  catalog_license      VARCHAR  -- e.g. 'CC0'
  wikidata_qid         VARCHAR  -- partial-unique
  title_aliases        TEXT     -- searchable alternate titles
  context_text         TEXT     -- CC0/user-generated ONLY, never TMDB overview
  original_language_confidence DOUBLE
  release_status       VARCHAR  -- released/announced/unreleased/...
  created_at/updated_at TIMESTAMP NOT NULL DEFAULT NOW()  (DB-maintained)
  deleted_at           TIMESTAMP  (soft delete; app exclusion = tier hidden)
  release_year         INTEGER GENERATED from release_date (DB-maintained)
  search_vector        TSVECTOR GENERATED from title+aliases+context (GIN)
  indexes: (visibility_tier), (original_language),
           (visibility_tier, original_language), (catalog_source),
           (quality_score), (release_year), (visibility_tier, release_year)

movie_external_id   (id, movie_id FK, source, external_id, created_at, updated_at)
                    UNIQUE(source, external_id)   -- import dedupe key
movie_field_source  (id, movie_id FK, field_name, source, license, source_id)
                    UNIQUE(movie_id, field_name, source)  -- per-field provenance
movie_embedding     (id, movie_id FK, model, dimension, embedding_version,
                     embedding TEXT,            -- JSON array, portable truth
                     embedding_vector vector(768),  -- V46, only if pgvector exists
                     source, license, content_hash, created_at, updated_at)
                    UNIQUE(movie_id, model, embedding_version)
                    HNSW cosine index on embedding_vector (V46, guarded)

person        (id, name, normalized_name, wikidata_qid?, tmdb_id?, ts)
movie_person  (movie_id, person_id, role, billing_order, character_name, source)
              PK(movie_id, person_id, role)   -- role: director/actor/...
company       (id, name, normalized_name, wikidata_qid?, tmdb_id?, ts)
movie_company (movie_id, company_id, role, source)  -- production/distribution
genre         (id, name UNIQUE)
movie_genre   (movie_id, genre_id, source)
language      (code PK, name)
movie_language(movie_id, language_code FK, role, is_primary, source)
              -- role: original/spoken/dubbed/subtitle
movie_version (id, movie_id FK, version_type, language_code, release_status,
               release_date, title, source)
              CHECK version_type in (original, dubbed, bilingual)
              UNIQUE(movie_id, version_type, language_code)

v_movie_data_quality  -- completeness % by (tier, source)
v_catalog_analytics   -- counts/quality by (decade, original_language, tier, source)
```

Backfilled in V45 from existing strings: external IDs (tmdb/imdb),
genres, directors, cast (billing order preserved), original language,
one `original` movie_version per film. NOT backfilled (import job owns):
companies (producer string mixes people/companies), spoken languages
(display names need a name→code map), dubbed/bilingual versions,
same-name-different-person identity resolution.

## pgvector (V46) — guarded, never blocks boot

`CREATE EXTENSION vector`, the `vector(768)` column, and the HNSW index
each run in a `DO` block with `EXCEPTION WHEN OTHERS` → NOTICE. If the
extension is unavailable (not installed / no privilege on a managed free
tier), the app boots unchanged: embeddings live in the TEXT column and
retrieval falls back to SQL + `search_vector` full-text. 768 = Gemini
text-embedding dimension; other-dimension models keep
`embedding_vector NULL` and use TEXT only.

**HNSW over IVFFlat**: at ~10k rows IVFFlat needs training, a tuned
`lists`, and rebuilds as data grows, with poor recall on small/uneven
data. HNSW needs no training, takes incremental inserts (imports write
continuously), and has better recall/latency here; cost is memory
(~3 KB/vector at 768 dims + graph overhead, ~30–50 MB at 10k).

## Analytics queries this enables

```sql
-- Telugu releases by decade, display vs context tier
SELECT decade, visibility_tier, movie_count, avg_quality_score
FROM v_catalog_analytics
WHERE original_language = 'te' ORDER BY decade, visibility_tier;

-- Import health: which source/tier is missing posters or directors?
SELECT * FROM v_movie_data_quality ORDER BY visibility_tier, catalog_source;

-- Most prolific Telugu directors (normalized, no string splitting)
SELECT p.name, COUNT(*) AS films
FROM movie_person mp
JOIN person p ON p.id = mp.person_id
JOIN movie m  ON m.id = mp.movie_id
WHERE mp.role = 'director' AND m.original_language = 'te'
  AND m.visibility_tier <> 'hidden'
GROUP BY p.name ORDER BY films DESC LIMIT 20;

-- Genre mix of the context tier vs display tier
SELECT g.name, m.visibility_tier, COUNT(*) AS films
FROM movie_genre mg
JOIN genre g ON g.id = mg.genre_id
JOIN movie m ON m.id = mg.movie_id
WHERE m.original_language = 'te'
GROUP BY g.name, m.visibility_tier ORDER BY g.name, m.visibility_tier;

-- Dubbed-version coverage (once imports populate movie_version)
SELECT language_code, COUNT(*) FROM movie_version
WHERE version_type = 'dubbed' GROUP BY language_code;

-- Semantic neighbours (only when pgvector enabled; :vec = query embedding)
SELECT m.title, 1 - (e.embedding_vector <=> :vec) AS similarity
FROM movie_embedding e JOIN movie m ON m.id = e.movie_id
WHERE e.embedding_vector IS NOT NULL AND m.visibility_tier = 'display'
ORDER BY e.embedding_vector <=> :vec LIMIT 10;

-- Full-text fallback when pgvector is unavailable
SELECT title FROM movie
WHERE search_vector @@ plainto_tsquery('simple', 'old telugu classic')
  AND visibility_tier <> 'hidden'
ORDER BY ts_rank(search_vector, plainto_tsquery('simple', 'old telugu classic')) DESC;
```

## Views vs materialized views

Regular views, deliberately: at ~10k movies these aggregates run in
milliseconds; a materialized view adds refresh scheduling and staleness
for no benefit. The definitions convert 1:1 to `MATERIALIZED VIEW` +
scheduled `REFRESH` if a dashboard ever polls them at scale.

## Scale path

- **~10k (now):** plain B-tree/GIN indexes + HNSW + regular views.
- **100k:** same schema. Watch HNSW memory (~300 MB raw at 768 dims);
  materialize `v_catalog_analytics` only if measured slow.
- **1M:** partition `movie_embedding` (hash of movie_id, or by
  catalog_source) and possibly `movie_person`; analytics aggregates to a
  materialized view on a schedule or an OLAP read replica; consider
  `halfvec`/quantized embeddings (~1.5 KB/vector) before a dedicated
  vector store. No table redesign: surrogate IDs are stable and external
  IDs are already factored out.

## Migration safety / rollback

- All additive: new columns with defaults, new tables/views/indexes,
  idempotent backfills (`ON CONFLICT DO NOTHING`). No existing column
  altered/dropped; existing rows only gain `visibility_tier='display'`
  and `catalog_source='tmdb'` where a TMDB id exists.
- V46 cannot fail the deploy (guarded DO blocks; see its header).
- Flyway community has no undo; rollback = a new forward migration
  dropping the V45/V46 objects. Leaving the `vector` extension installed
  is harmless. App code tolerates the pre-V45 schema only until the new
  entity fields deploy — deploy order is migration-then-code as usual
  (Flyway runs at boot before Hibernate validate).
- **Unverified:** no local Postgres/pgvector in the build environment,
  so V45/V46 have not been executed against Postgres. First real run is
  the deploy itself — take a DB backup / use a staging copy first.
