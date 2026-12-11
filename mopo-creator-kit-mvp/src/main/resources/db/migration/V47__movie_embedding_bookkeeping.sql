-- V47: embedding-job bookkeeping columns on movie_embedding.
--
-- V45 created the table, V46 added the guarded pgvector column/index.
-- The embedding generation job (CatalogContextService.generateEmbeddingsBatch,
-- disabled by default) additionally records, per row: the SHA-256 hash of the
-- exact context_text that was embedded (unchanged rows are skipped without an
-- API call), the model version, and when the row was last written. Plain
-- Postgres columns only — safe whether or not pgvector is available.
--
-- LICENSING: embeddings are generated ONLY from context_text (CC0 Wikidata /
-- user-generated / MOPO-owned), never from TMDB text (TMDB free API terms
-- ban AI/ML use).

ALTER TABLE movie_embedding ADD COLUMN IF NOT EXISTS content_hash VARCHAR(64);
ALTER TABLE movie_embedding ADD COLUMN IF NOT EXISTS model_version VARCHAR(50);
ALTER TABLE movie_embedding ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP DEFAULT NOW();
