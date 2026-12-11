-- V45: Two-tier Telugu catalog (display / context_only / hidden)
--      + analytics-ready normalized schema.
-- V46 (next file) adds pgvector, guarded so its absence never blocks boot.
--
-- WHY TWO TIERS
--   MOPO's catalog is TMDB-only today (~4,140 Telugu-original films), but
--   Telugu cinema historically has far more titles. The plan is a second,
--   context-only tier sourced from CC0 Wikidata: old / poster-less / basic
--   records that must NOT appear on the dashboard, discover rails, or in
--   recommendations (they would look broken there), but MUST appear when a
--   user searches for them, and must exist so AI features have Telugu-film
--   context to ground on. A third tier, "hidden", is excluded everywhere
--   (bad merges, non-films, takedowns).
--     'display'      rich record (poster/metadata) — shown everywhere
--     'context_only' basic record — search-visible only, never on rails
--     'hidden'       excluded everywhere, including search and detail
--
-- WHY NORMALIZED TABLES NOW
--   Analytics ("Telugu releases by decade", "top directors by avg rating",
--   "genre mix of context-tier vs display-tier") over comma-separated
--   strings (genre / movie_cast / language) is fragile and slow. The join
--   tables below (movie_person, movie_genre, movie_language,
--   movie_company, movie_version, movie_external_id) are the stable-ID,
--   source-lineaged shape analytics and later imports build on. The
--   denormalized columns on `movie` stay as the display cache; imports
--   write both.
--
-- LICENSING NOTE
--   context_text is for CC0 / user-generated text ONLY. Never copy a TMDB
--   overview into it (TMDB's free API terms ban AI/ML use). Per-field
--   provenance lives in movie_field_source so merged records stay
--   auditable field by field.
--
-- SCALE PATH (see docs/two-tier-catalog-schema.md for the full note)
--   ~10k rows now: plain indexes + regular views are plenty.
--   100k: same schema; consider materializing v_catalog_analytics if a
--         dashboard polls it; HNSW index still fine.
--   1M:   partition movie_embedding (and possibly movie_person) by hash
--         of movie_id or by catalog_source; move analytics aggregates to
--         a materialized view refreshed on a schedule, or an OLAP
--         replica; consider halfvec/quantized embeddings. No table
--         redesign needed — keys are already stable surrogate IDs with
--         external IDs factored out.
--
-- ROLLBACK / SAFETY
--   Flyway community has no undo migrations; rollback = a new forward
--   migration. Everything here is additive (new columns with defaults,
--   new tables/views/indexes, idempotent backfills with ON CONFLICT DO
--   NOTHING), so a rollback migration can simply DROP the new objects;
--   no existing column is altered or dropped and no existing row is
--   rewritten except catalog_source/visibility_tier backfills.
--   Backfills are set-based over ~5k movies — sub-second.
--
-- Flyway owns the schema (Hibernate only validates), so every column the
-- Movie entity maps must be added here. Columns NOT mapped by the entity
-- (created_at/updated_at/deleted_at/release_year/search_vector) are
-- DB-maintained; Hibernate validate ignores extra columns.

-- ---------------------------------------------------------------------
-- 1. Two-tier columns on movie
-- ---------------------------------------------------------------------
ALTER TABLE movie ADD COLUMN IF NOT EXISTS visibility_tier VARCHAR(20) NOT NULL DEFAULT 'display';
ALTER TABLE movie ADD COLUMN IF NOT EXISTS quality_score DOUBLE PRECISION;
ALTER TABLE movie ADD COLUMN IF NOT EXISTS confidence_score DOUBLE PRECISION;
ALTER TABLE movie ADD COLUMN IF NOT EXISTS catalog_source VARCHAR(50);
ALTER TABLE movie ADD COLUMN IF NOT EXISTS catalog_license VARCHAR(100);
ALTER TABLE movie ADD COLUMN IF NOT EXISTS wikidata_qid VARCHAR(32);
ALTER TABLE movie ADD COLUMN IF NOT EXISTS title_aliases TEXT;
ALTER TABLE movie ADD COLUMN IF NOT EXISTS context_text TEXT;
ALTER TABLE movie ADD COLUMN IF NOT EXISTS original_language_confidence DOUBLE PRECISION;
ALTER TABLE movie ADD COLUMN IF NOT EXISTS release_status VARCHAR(30);

-- Audit / soft-delete. deleted_at is recorded for analytics/audit; the
-- app-level exclusion mechanism remains visibility_tier='hidden' (a
-- soft-deleted row should also be set hidden by whoever deletes it).
ALTER TABLE movie ADD COLUMN IF NOT EXISTS created_at TIMESTAMP NOT NULL DEFAULT NOW();
ALTER TABLE movie ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP NOT NULL DEFAULT NOW();
ALTER TABLE movie ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP;

-- Check constraint (ADD CONSTRAINT has no IF NOT EXISTS in Postgres).
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_movie_visibility_tier'
    ) THEN
        ALTER TABLE movie ADD CONSTRAINT chk_movie_visibility_tier
            CHECK (visibility_tier IN ('display', 'context_only', 'hidden'));
    END IF;
END $$;

-- Generated analytics/search columns (DB-maintained, not entity-mapped).
-- release_year: decade analytics without per-row EXTRACT in every query.
-- search_vector: full-text fallback for search/retrieval when pgvector
-- (V46) is unavailable; 'simple' config because titles/aliases are
-- transliterated names, not stemmable prose.
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name = 'movie' AND column_name = 'release_year') THEN
        ALTER TABLE movie ADD COLUMN release_year INTEGER
            GENERATED ALWAYS AS (EXTRACT(YEAR FROM release_date)::INTEGER) STORED;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name = 'movie' AND column_name = 'search_vector') THEN
        ALTER TABLE movie ADD COLUMN search_vector TSVECTOR
            GENERATED ALWAYS AS (
                to_tsvector('simple',
                    COALESCE(title, '') || ' ' ||
                    COALESCE(title_aliases, '') || ' ' ||
                    COALESCE(context_text, ''))
            ) STORED;
    END IF;
END $$;

-- One movie row per Wikidata item; many rows legitimately have no QID.
CREATE UNIQUE INDEX IF NOT EXISTS uk_movie_wikidata_qid
    ON movie (wikidata_qid) WHERE wikidata_qid IS NOT NULL;

-- Rails/search filter on tier constantly; original_language is the exact
-- Telugu filter (the display `language` string is a comma list and misses
-- rows whose spoken-language list doesn't contain "Telugu" — live 3,777
-- shown vs ~4,140 imported). Composite (tier, original_language) serves
-- the main rail query; the rest serve analytics slices.
CREATE INDEX IF NOT EXISTS idx_movie_visibility_tier ON movie (visibility_tier);
CREATE INDEX IF NOT EXISTS idx_movie_original_language ON movie (original_language);
CREATE INDEX IF NOT EXISTS idx_movie_tier_original_language
    ON movie (visibility_tier, original_language);
CREATE INDEX IF NOT EXISTS idx_movie_catalog_source ON movie (catalog_source);
CREATE INDEX IF NOT EXISTS idx_movie_quality_score ON movie (quality_score);
CREATE INDEX IF NOT EXISTS idx_movie_release_year ON movie (release_year);
CREATE INDEX IF NOT EXISTS idx_movie_tier_release_year
    ON movie (visibility_tier, release_year);
CREATE INDEX IF NOT EXISTS idx_movie_search_vector
    ON movie USING GIN (search_vector);

-- Backfill: everything that exists today is a display-tier record, and
-- rows carrying a TMDB id came from TMDB. (created_at/updated_at default
-- to NOW() for existing rows via the column default above.)
UPDATE movie SET visibility_tier = 'display' WHERE visibility_tier IS NULL;
UPDATE movie SET catalog_source = 'tmdb'
 WHERE tmdb_id IS NOT NULL AND catalog_source IS NULL;

-- ---------------------------------------------------------------------
-- 2. External ID mapping (stable identity across sources)
--    movie.tmdb_id / imdb_id / wikidata_qid stay as fast-path columns;
--    this table is the general mapping (future sources need no DDL) and
--    the dedupe key for imports: unique(source, external_id).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS movie_external_id (
    id          BIGSERIAL PRIMARY KEY,
    movie_id    BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    source      VARCHAR(50) NOT NULL,   -- 'tmdb', 'imdb', 'wikidata', ...
    external_id VARCHAR(255) NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_movie_external_id UNIQUE (source, external_id)
);
CREATE INDEX IF NOT EXISTS idx_movie_external_id_movie
    ON movie_external_id (movie_id);

INSERT INTO movie_external_id (movie_id, source, external_id)
SELECT id, 'tmdb', tmdb_id::TEXT FROM movie WHERE tmdb_id IS NOT NULL
ON CONFLICT (source, external_id) DO NOTHING;

INSERT INTO movie_external_id (movie_id, source, external_id)
SELECT id, 'imdb', imdb_id FROM movie
 WHERE imdb_id IS NOT NULL AND imdb_id <> ''
ON CONFLICT (source, external_id) DO NOTHING;

INSERT INTO movie_external_id (movie_id, source, external_id)
SELECT id, 'wikidata', wikidata_qid FROM movie WHERE wikidata_qid IS NOT NULL
ON CONFLICT (source, external_id) DO NOTHING;

-- ---------------------------------------------------------------------
-- 3. Per-field provenance: which source/license each field of a (possibly
--    merged) record came from, e.g. (movie 42, 'director', 'wikidata',
--    'CC0', 'Q12345').
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS movie_field_source (
    id         BIGSERIAL PRIMARY KEY,
    movie_id   BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    field_name VARCHAR(100) NOT NULL,
    source     VARCHAR(50) NOT NULL,
    license    VARCHAR(100),
    source_id  VARCHAR(255),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_movie_field_source UNIQUE (movie_id, field_name, source)
);
CREATE INDEX IF NOT EXISTS idx_movie_field_source_movie
    ON movie_field_source (movie_id);

-- ---------------------------------------------------------------------
-- 4. Embeddings (pgvector column + HNSW index are added in V46, guarded).
--    embedding TEXT (JSON array) is the portable source of truth so the
--    pipeline works with or without the extension. content_hash lets the
--    embed job skip unchanged text; source/license record what text was
--    embedded (must be CC0/user-generated, never a TMDB overview).
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS movie_embedding (
    id                BIGSERIAL PRIMARY KEY,
    movie_id          BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    model             VARCHAR(100) NOT NULL,
    dimension         INTEGER NOT NULL,
    embedding_version INTEGER NOT NULL DEFAULT 1,
    embedding         TEXT,
    source            VARCHAR(50),
    license           VARCHAR(100),
    content_hash      VARCHAR(64),
    created_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_movie_embedding UNIQUE (movie_id, model, embedding_version)
);
CREATE INDEX IF NOT EXISTS idx_movie_embedding_movie
    ON movie_embedding (movie_id);
CREATE INDEX IF NOT EXISTS idx_movie_embedding_content_hash
    ON movie_embedding (content_hash);

-- ---------------------------------------------------------------------
-- 5. Normalized people / companies / genres / languages
--    normalized_name is the join key for string backfills only; identity
--    resolution (same name, different person) is the import job's job,
--    via wikidata_qid/tmdb_id. Hence no UNIQUE on normalized_name.
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS person (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(255) NOT NULL,
    normalized_name VARCHAR(255) NOT NULL,
    wikidata_qid    VARCHAR(32),
    tmdb_id         INTEGER,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_person_normalized_name ON person (normalized_name);
CREATE UNIQUE INDEX IF NOT EXISTS uk_person_wikidata_qid
    ON person (wikidata_qid) WHERE wikidata_qid IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_person_tmdb_id
    ON person (tmdb_id) WHERE tmdb_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS movie_person (
    movie_id       BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    person_id      BIGINT NOT NULL REFERENCES person(id) ON DELETE CASCADE,
    role           VARCHAR(30) NOT NULL,  -- director/actor/producer/writer/music/...
    billing_order  INTEGER,
    character_name VARCHAR(255),
    source         VARCHAR(50),
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    PRIMARY KEY (movie_id, person_id, role)
);
CREATE INDEX IF NOT EXISTS idx_movie_person_person ON movie_person (person_id);
CREATE INDEX IF NOT EXISTS idx_movie_person_role ON movie_person (role);

CREATE TABLE IF NOT EXISTS company (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(255) NOT NULL,
    normalized_name VARCHAR(255) NOT NULL,
    wikidata_qid    VARCHAR(32),
    tmdb_id         INTEGER,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_company_normalized_name ON company (normalized_name);
CREATE UNIQUE INDEX IF NOT EXISTS uk_company_wikidata_qid
    ON company (wikidata_qid) WHERE wikidata_qid IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_company_tmdb_id
    ON company (tmdb_id) WHERE tmdb_id IS NOT NULL;

-- No backfill: movie.producer mixes person and company names, so mapping
-- it here would corrupt both tables. Import job populates this.
CREATE TABLE IF NOT EXISTS movie_company (
    movie_id   BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    company_id BIGINT NOT NULL REFERENCES company(id) ON DELETE CASCADE,
    role       VARCHAR(30) NOT NULL DEFAULT 'production', -- production/distribution
    source     VARCHAR(50),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    PRIMARY KEY (movie_id, company_id, role)
);
CREATE INDEX IF NOT EXISTS idx_movie_company_company ON movie_company (company_id);

CREATE TABLE IF NOT EXISTS genre (
    id         BIGSERIAL PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_genre_name UNIQUE (name)
);

CREATE TABLE IF NOT EXISTS movie_genre (
    movie_id   BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    genre_id   BIGINT NOT NULL REFERENCES genre(id) ON DELETE CASCADE,
    source     VARCHAR(50),
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    PRIMARY KEY (movie_id, genre_id)
);
CREATE INDEX IF NOT EXISTS idx_movie_genre_genre ON movie_genre (genre_id);

CREATE TABLE IF NOT EXISTS language (
    code       VARCHAR(10) PRIMARY KEY,  -- ISO 639-1 where available ('te')
    name       VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

-- role: original / spoken / dubbed / subtitle. Backfilled for 'original'
-- from movie.original_language only; spoken-language display names
-- ("English, Telugu") need a name->code mapping the import job owns.
CREATE TABLE IF NOT EXISTS movie_language (
    movie_id      BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    language_code VARCHAR(10) NOT NULL REFERENCES language(code),
    role          VARCHAR(20) NOT NULL DEFAULT 'original',
    is_primary    BOOLEAN NOT NULL DEFAULT FALSE,
    source        VARCHAR(50),
    created_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    PRIMARY KEY (movie_id, language_code, role)
);
CREATE INDEX IF NOT EXISTS idx_movie_language_language
    ON movie_language (language_code);

-- Versions of a film: the original release, dubbed releases, bilingual
-- (simultaneously shot/released in two languages). One 'original' row is
-- backfilled per movie with a known original language; dubbed/bilingual
-- rows are import-job responsibility (not derivable from current data).
CREATE TABLE IF NOT EXISTS movie_version (
    id             BIGSERIAL PRIMARY KEY,
    movie_id       BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    version_type   VARCHAR(30) NOT NULL,  -- original/dubbed/bilingual
    language_code  VARCHAR(10),
    release_status VARCHAR(30),
    release_date   DATE,
    title          VARCHAR(500),
    source         VARCHAR(50),
    created_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_movie_version_type
        CHECK (version_type IN ('original', 'dubbed', 'bilingual')),
    CONSTRAINT uk_movie_version UNIQUE (movie_id, version_type, language_code)
);
CREATE INDEX IF NOT EXISTS idx_movie_version_movie ON movie_version (movie_id);
CREATE INDEX IF NOT EXISTS idx_movie_version_language
    ON movie_version (language_code, version_type);

-- ---------------------------------------------------------------------
-- 6. Backfills from denormalized strings (safe, idempotent)
--    genre/movie_cast are comma-separated name lists; director is a
--    single name. Junk tokens ('None', '') from the TMDB import are
--    dropped. Same-name-different-person merges are possible here and
--    accepted for v1 — imports refine via external IDs.
-- ---------------------------------------------------------------------

-- Genres
INSERT INTO genre (name)
SELECT DISTINCT TRIM(g)
  FROM movie m, LATERAL UNNEST(STRING_TO_ARRAY(m.genre, ',')) AS g
 WHERE m.genre IS NOT NULL AND TRIM(g) <> '' AND LOWER(TRIM(g)) <> 'none'
ON CONFLICT (name) DO NOTHING;

INSERT INTO movie_genre (movie_id, genre_id, source)
SELECT m.id, gr.id, 'backfill_v45'
  FROM movie m
  CROSS JOIN LATERAL UNNEST(STRING_TO_ARRAY(m.genre, ',')) AS g
  JOIN genre gr ON gr.name = TRIM(g)
 WHERE m.genre IS NOT NULL AND TRIM(g) <> '' AND LOWER(TRIM(g)) <> 'none'
ON CONFLICT (movie_id, genre_id) DO NOTHING;

-- People: directors + cast
INSERT INTO person (name, normalized_name)
SELECT MIN(TRIM(n)), LOWER(TRIM(n))
  FROM (
        SELECT director AS n FROM movie
         WHERE director IS NOT NULL AND TRIM(director) <> ''
           AND LOWER(TRIM(director)) <> 'none'
        UNION ALL
        SELECT TRIM(c)
          FROM movie m, LATERAL UNNEST(STRING_TO_ARRAY(m.movie_cast, ',')) AS c
         WHERE m.movie_cast IS NOT NULL AND TRIM(c) <> ''
           AND LOWER(TRIM(c)) <> 'none'
       ) names
 WHERE NOT EXISTS (SELECT 1 FROM person p
                    WHERE p.normalized_name = LOWER(TRIM(names.n)))
 GROUP BY LOWER(TRIM(n));

INSERT INTO movie_person (movie_id, person_id, role, source)
SELECT m.id, p.id, 'director', 'backfill_v45'
  FROM movie m
  JOIN person p ON p.normalized_name = LOWER(TRIM(m.director))
 WHERE m.director IS NOT NULL AND TRIM(m.director) <> ''
   AND LOWER(TRIM(m.director)) <> 'none'
ON CONFLICT (movie_id, person_id, role) DO NOTHING;

INSERT INTO movie_person (movie_id, person_id, role, billing_order, source)
SELECT m.id, p.id, 'actor', c.ord, 'backfill_v45'
  FROM movie m
  CROSS JOIN LATERAL UNNEST(STRING_TO_ARRAY(m.movie_cast, ','))
      WITH ORDINALITY AS c(name, ord)
  JOIN person p ON p.normalized_name = LOWER(TRIM(c.name))
 WHERE m.movie_cast IS NOT NULL AND TRIM(c.name) <> ''
   AND LOWER(TRIM(c.name)) <> 'none'
ON CONFLICT (movie_id, person_id, role) DO NOTHING;

-- Languages (original) + original version rows
INSERT INTO language (code)
SELECT DISTINCT LOWER(TRIM(original_language)) FROM movie
 WHERE original_language IS NOT NULL AND TRIM(original_language) <> ''
ON CONFLICT (code) DO NOTHING;

INSERT INTO movie_language (movie_id, language_code, role, is_primary, source)
SELECT id, LOWER(TRIM(original_language)), 'original', TRUE, 'backfill_v45'
  FROM movie
 WHERE original_language IS NOT NULL AND TRIM(original_language) <> ''
ON CONFLICT (movie_id, language_code, role) DO NOTHING;

INSERT INTO movie_version (movie_id, version_type, language_code,
                           release_status, release_date, title, source)
SELECT id, 'original', LOWER(TRIM(original_language)),
       release_status, release_date, title, 'backfill_v45'
  FROM movie
 WHERE original_language IS NOT NULL AND TRIM(original_language) <> ''
ON CONFLICT (movie_id, version_type, language_code) DO NOTHING;

-- ---------------------------------------------------------------------
-- 7. Analytics views (regular views, deliberately not materialized:
--    at ~10k movies these aggregates run in milliseconds; a materialized
--    view would add refresh scheduling + staleness for no benefit.
--    Revisit at ~1M rows or if a dashboard polls them — the view
--    definitions convert 1:1 to MATERIALIZED VIEW + scheduled REFRESH.)
-- ---------------------------------------------------------------------

-- Data quality / completeness by tier and source: the import-health
-- dashboard. Percentages are 0..100, one decimal.
CREATE OR REPLACE VIEW v_movie_data_quality AS
SELECT
    visibility_tier,
    COALESCE(catalog_source, 'unknown') AS catalog_source,
    COUNT(*) AS movie_count,
    ROUND(100.0 * COUNT(poster_url)        / COUNT(*), 1) AS pct_poster,
    ROUND(100.0 * COUNT(director)          / COUNT(*), 1) AS pct_director,
    ROUND(100.0 * COUNT(movie_cast)        / COUNT(*), 1) AS pct_cast,
    ROUND(100.0 * COUNT(release_date)      / COUNT(*), 1) AS pct_release_date,
    ROUND(100.0 * COUNT(original_language) / COUNT(*), 1) AS pct_original_language,
    ROUND(100.0 * COUNT(wikidata_qid)      / COUNT(*), 1) AS pct_wikidata_qid,
    ROUND(100.0 * COUNT(title_aliases)     / COUNT(*), 1) AS pct_title_aliases,
    ROUND(100.0 * COUNT(context_text)      / COUNT(*), 1) AS pct_context_text,
    ROUND(AVG(quality_score)::NUMERIC, 3)    AS avg_quality_score,
    ROUND(AVG(confidence_score)::NUMERIC, 3) AS avg_confidence_score
FROM movie
WHERE deleted_at IS NULL
GROUP BY visibility_tier, COALESCE(catalog_source, 'unknown');

-- Catalog analytics read model: one row per (decade, original language,
-- tier, source) with volume + quality aggregates. Decade is NULL for
-- dateless films (kept visible rather than silently dropped).
CREATE OR REPLACE VIEW v_catalog_analytics AS
SELECT
    (release_year / 10 * 10) AS decade,
    COALESCE(original_language, 'unknown') AS original_language,
    visibility_tier,
    COALESCE(catalog_source, 'unknown') AS catalog_source,
    COUNT(*) AS movie_count,
    COUNT(poster_url) AS with_poster,
    ROUND(AVG(quality_score)::NUMERIC, 3) AS avg_quality_score,
    ROUND(AVG(tmdb_rating)::NUMERIC, 2)   AS avg_tmdb_rating,
    SUM(COALESCE(tmdb_vote_count, 0))     AS total_tmdb_votes
FROM movie
WHERE deleted_at IS NULL
GROUP BY (release_year / 10 * 10), COALESCE(original_language, 'unknown'),
         visibility_tier, COALESCE(catalog_source, 'unknown');
