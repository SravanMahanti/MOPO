-- V46: pgvector for movie_embedding — GUARDED / best-effort.
--
-- SAFETY CONTRACT: this migration must NEVER fail the deploy. If the
-- vector extension is unavailable (not installed on the server, or the
-- DB role lacks CREATE EXTENSION privilege — both possible on managed
-- Postgres free tiers), every step below catches the error, logs a
-- NOTICE, and the app boots exactly as before: embeddings stay in
-- movie_embedding.embedding (TEXT/JSON) and retrieval falls back to
-- SQL + the full-text search_vector from V45. When pgvector later
-- becomes available, re-running these statements manually (or a V47
-- copy) enables it; the embedding_vector column is then backfilled
-- from the TEXT column by the embed job.
--
-- DIMENSION: embedding_vector is vector(768), the output size of the
-- Gemini text-embedding family MOPO's AI stack already uses. Rows from
-- a different-dimension model keep embedding_vector NULL and live in
-- the TEXT column only (dimension column records their size); if the
-- primary model changes dimension, add embedding_vector_<dim> the same
-- guarded way rather than altering this column.
--
-- INDEX CHOICE — HNSW over IVFFlat:
--   At ~10k rows IVFFlat is the wrong tool: it needs a training pass,
--   a lists parameter tuned to row count, and periodic rebuilds as data
--   grows; on small/uneven data it returns poor recall. HNSW needs no
--   training, supports incremental inserts (the catalog import writes
--   continuously), and gives better recall/latency at this scale; its
--   cost is memory (~3 KB/vector raw at 768 dims + graph overhead —
--   ~30-50 MB at 10k, fine). Path to 1M: HNSW still works (~3 GB raw +
--   overhead); beyond that, halfvec quantization, partitioning
--   movie_embedding by catalog_source/tier, or a dedicated vector store.
--   Cosine ops because text embeddings are compared by cosine similarity.
--
-- ROLLBACK: additive only. Dropping embedding_vector + its index fully
-- reverts; leaving the extension installed is harmless.

-- 1. Enable the extension if possible.
DO $$
BEGIN
    CREATE EXTENSION IF NOT EXISTS vector;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'pgvector unavailable (%); continuing without it — '
                 'embeddings remain in movie_embedding.embedding TEXT '
                 'and retrieval falls back to SQL/full-text.', SQLERRM;
END $$;

-- 2. Typed vector column, only if the extension actually exists.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector')
       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_name = 'movie_embedding'
                         AND column_name = 'embedding_vector') THEN
        EXECUTE 'ALTER TABLE movie_embedding '
             || 'ADD COLUMN embedding_vector vector(768)';
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'Could not add embedding_vector column (%); '
                 'continuing without pgvector column.', SQLERRM;
END $$;

-- 3. HNSW cosine index, only if the column exists. Non-concurrent build
--    is fine at catalog scale (and CREATE INDEX CONCURRENTLY cannot run
--    inside Flyway's migration transaction anyway).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'movie_embedding'
                 AND column_name = 'embedding_vector') THEN
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_movie_embedding_hnsw '
             || 'ON movie_embedding USING hnsw (embedding_vector vector_cosine_ops)';
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'Could not create HNSW index (%); vector column '
                 'exists but similarity search will seq-scan until '
                 'the index is created manually.', SQLERRM;
END $$;
