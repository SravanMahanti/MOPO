-- V6: Add view_count to promotion for tracking real views
ALTER TABLE promotion ADD COLUMN view_count BIGINT NOT NULL DEFAULT 0;
