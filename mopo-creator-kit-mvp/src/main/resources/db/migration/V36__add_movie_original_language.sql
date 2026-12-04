-- V36: Track TMDB original language on movies (Telugu catalogue import)
-- The startup runner uses original_language to tell whether the Telugu
-- catalogue has been imported yet. Flyway owns the schema (Hibernate only
-- validates), so the column must be added here.
ALTER TABLE movie ADD COLUMN IF NOT EXISTS original_language VARCHAR(10);
