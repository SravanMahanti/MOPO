-- V30: Server-side refresh-token records (Phase 1 auth refresh + revocation)
-- A refresh JWT is only usable while its jti has a live row here
-- (not revoked, not expired). Logout revokes; refresh rotates (old row revoked).
--
-- MERGE NOTE (Workstream C, 2026-11-30): this is the auth workstream's
-- V27__create_refresh_tokens.sql restored verbatim as V30. Both workstreams
-- created a V27 migration concurrently; the auth workstream's commit b0f270c
-- deleted theirs intending a rename to V29, but no V29 replacement landed,
-- and V29 was already taken by Workstream C's email-verification migration.
-- Without this file the refresh_tokens table has no migration and a prod
-- boot fails Hibernate validate (RefreshToken entity, no table). Content is
-- idempotent (IF NOT EXISTS), so a later duplicate would be harmless.

CREATE TABLE IF NOT EXISTS refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    jti VARCHAR(255) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    expires_at TIMESTAMP NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_refresh_tokens_jti ON refresh_tokens(jti);
CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON refresh_tokens(user_id);
