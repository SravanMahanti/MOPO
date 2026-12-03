-- V31: Persisted cursor for the TMDB /movie/changes delta sync (Phase 2)
-- Single-row table (id is always 1). last_change_date is the start date of
-- the change window currently being synced; last_page is the last page of
-- that window fully processed. The cursor is written only after a page
-- succeeds, so a crash resumes mid-stream instead of skipping changes.

CREATE TABLE IF NOT EXISTS tmdb_sync_cursor (
    id BIGINT PRIMARY KEY,
    last_change_date DATE,
    last_page INTEGER NOT NULL DEFAULT 0,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
