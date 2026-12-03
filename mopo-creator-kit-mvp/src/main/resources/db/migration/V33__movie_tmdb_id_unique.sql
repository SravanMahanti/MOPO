-- V33: Unique constraint on movie.tmdb_id (Phase 2)
-- Dedupe guard for TMDB imports: a second import of the same tmdbId must
-- not create a second row. First remove any pre-existing duplicates
-- (keeping the lowest id) so the constraint can be created on a seeded DB.

DELETE FROM movie m1 USING movie m2
WHERE m1.tmdb_id IS NOT NULL
  AND m1.tmdb_id = m2.tmdb_id
  AND m1.id > m2.id;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_movie_tmdb_id') THEN
        ALTER TABLE movie ADD CONSTRAINT uk_movie_tmdb_id UNIQUE (tmdb_id);
    END IF;
END $$;
