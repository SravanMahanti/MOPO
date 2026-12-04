-- V40: P3 promotion import tied to a movie (movie + type + publish flag)
-- A promotion links to its movie (nullable) and appears on that movie's
-- page and in the homepage feed only once published. Existing rows stay
-- drafts (published=false) — nothing already public changes meaning,
-- and the public feed now filters on published=true.

ALTER TABLE promotion ADD COLUMN IF NOT EXISTS movie_id BIGINT REFERENCES movie(id);
ALTER TABLE promotion ADD COLUMN IF NOT EXISTS type VARCHAR(30);
ALTER TABLE promotion ADD COLUMN IF NOT EXISTS published BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS idx_promotion_movie ON promotion(movie_id);
CREATE INDEX IF NOT EXISTS idx_promotion_published ON promotion(published);
