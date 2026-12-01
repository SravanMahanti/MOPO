-- V29: Email verification (Phase 1) + Instagram token encryption at rest (Phase 1)
-- (Numbered V29 because V27 was the auth workstream's refresh_tokens table
-- — since restored as V30 after the concurrent-V27 collision — and V28 is
-- the Stripe workstream's processed_webhook_events table.)
--
-- users.email_verified records whether the address was confirmed via the
-- verification link. Tokens are stored as SHA-256 hashes only.
-- instagram_token.access_token grows from VARCHAR(255) to TEXT because an
-- AES-GCM-encrypted token (IV + ciphertext + tag, Base64) is longer than the
-- plaintext token.

ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE instagram_token ALTER COLUMN access_token TYPE TEXT;

CREATE TABLE email_verification_token (
    id             BIGSERIAL PRIMARY KEY,
    user_id        BIGINT NOT NULL REFERENCES users(id),
    token_hash     VARCHAR(64) NOT NULL,
    expires_at     TIMESTAMP,
    used_at        TIMESTAMP,
    created_at     TIMESTAMP
);

CREATE INDEX idx_email_verification_token_hash ON email_verification_token(token_hash);
CREATE INDEX idx_email_verification_token_user ON email_verification_token(user_id);
